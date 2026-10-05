package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.item.ItemSource;
import gg.fotia.cosmetic.item.ItemSourceRegistry;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MenuConfigResourceTest {
    @Test
    void weaponTabsUseConfiguredFallbackOnlyWhenTheMaterialIsUnavailable() throws Exception {
        ItemSourceRegistry registry = mock(ItemSourceRegistry.class);
        ItemSource source = mock(ItemSource.class);
        when(registry.source(any())).thenReturn(Optional.of(source));
        when(source.valid(anyString())).thenReturn(true);
        var modern = new WeaponMenuConfigLoader(resource("menus/weapons.yml"), registry).load();
        assertEquals("NETHERITE_SPEAR", modern.weaponTabs().get(gg.fotia.cosmetic.api.model.WeaponType.SPEAR).selected().id());
        when(source.valid("NETHERITE_SPEAR")).thenReturn(false);
        when(source.valid("IRON_SPEAR")).thenReturn(false);
        var legacy = new WeaponMenuConfigLoader(resource("menus/weapons.yml"), registry).load();
        assertEquals("TRIDENT", legacy.weaponTabs().get(gg.fotia.cosmetic.api.model.WeaponType.SPEAR).selected().id());
        assertEquals("TRIDENT", legacy.weaponTabs().get(gg.fotia.cosmetic.api.model.WeaponType.SPEAR).unselected().id());
    }

    @Test
    void invalidMaterialStillFailsWhenNoValidFallbackIsConfigured() {
        ItemSourceRegistry registry = mock(ItemSourceRegistry.class);
        ItemSource source = mock(ItemSource.class);
        when(registry.source(any())).thenReturn(Optional.of(source));
        var yaml = new org.bukkit.configuration.file.YamlConfiguration();
        var icon = yaml.createSection("icon");
        icon.set("id", "UNKNOWN");
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new MenuTemplateParser(registry).parse(icon, true));
        icon.set("fallback-material", "ALSO_UNKNOWN");
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new MenuTemplateParser(registry).parse(icon, true));
    }

    @Test
    void materialMigrationPreservesCustomIconsAndIsIdempotent() throws Exception {
        var defaults = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(resource("menus/weapons.yml"));
        var current = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(resource("menus/weapons.yml"));
        String selected = "weapon-types.spear.selected.fallback-material";
        String unselected = "weapon-types.spear.unselected.fallback-material";
        current.set(selected, null);
        current.set(unselected, null);
        current.set("weapon-types.spear.unselected.id", "STICK");
        org.junit.jupiter.api.Assertions.assertTrue(MenuMaterialMigration.merge(current, defaults));
        assertEquals("TRIDENT", current.getString(selected));
        org.junit.jupiter.api.Assertions.assertFalse(current.contains(unselected));
        org.junit.jupiter.api.Assertions.assertFalse(MenuMaterialMigration.merge(current, defaults));
        current.set(selected, "PAPER");
        org.junit.jupiter.api.Assertions.assertFalse(MenuMaterialMigration.merge(current, defaults));
        assertEquals("PAPER", current.getString(selected));
    }

    @Test
    void legacyReloadIsRejectedBeforeCreatingAnIncompleteNavigation(@org.junit.jupiter.api.io.TempDir java.nio.file.Path temp) throws Exception {
        String defaults = java.nio.file.Files.readString(resource("menus/main.yml").toPath());
        java.nio.file.Path legacy = temp.resolve("main.yml");
        java.nio.file.Files.writeString(legacy, defaults.replace("menu-version: 3", "menu-version: 2"));

        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new MenuConfigLoader(legacy.toFile(), sources()).load());
    }

    @Test
    void mainMenuUsesTheSharedCharacterLayoutConvention() throws Exception {
        MenuConfig menu = new MenuConfigLoader(resource("menus/main.yml"), sources()).load();

        assertEquals(54, menu.size());
        assertEquals(7, menu.categories().size());
        assertEquals(List.of(3, 4, 5), menu.weaponMenu().slots());
        assertEquals(List.of(0, 1, 2), menu.navigation().main().slots());
        assertEquals(List.of(6, 7, 8), menu.navigation().legendary().slots());
        assertEquals(List.of(10, 11, 12, 13, 14, 15, 16), menu.navigation().categorySlots());
        assertEquals(java.util.stream.IntStream.rangeClosed(18, 44).boxed().toList(), menu.contentSlots());
        assertEquals(List.of(9), menu.navigation().previous().slots());
        assertEquals(List.of(17), menu.navigation().next().slots());
        assertEquals(List.of(45), menu.controls().previous().slots());
        assertEquals(List.of(53), menu.controls().next().slots());
        assertEquals(List.of(46), menu.navigation().back().slots());
        assertEquals(List.of(49), menu.controls().unequip().slots());
        assertEquals(List.of(), menu.controls().close().slots());
        assertEquals(List.of(), menu.filler().slots());
        assertEquals(MenuReturnAction.Type.CLOSE, menu.navigation().backAction().type());
        org.junit.jupiter.api.Assertions.assertFalse(menu.showUnowned());
        org.junit.jupiter.api.Assertions.assertTrue(menu.controls().previous().hideWhenDisabled());
        org.junit.jupiter.api.Assertions.assertTrue(menu.controls().next().hideWhenDisabled());
        org.junit.jupiter.api.Assertions.assertTrue(menu.navigation().previous().hideWhenDisabled());
        org.junit.jupiter.api.Assertions.assertTrue(menu.navigation().next().hideWhenDisabled());
    }

    @Test
    void returnCommandsRequireASingleConfiguredCommand() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new MenuReturnAction(MenuReturnAction.Type.PLAYER_COMMAND, ""));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new MenuReturnAction(MenuReturnAction.Type.CONSOLE_COMMAND, "say first\nsay second"));
        assertEquals("recipe", new MenuReturnAction(MenuReturnAction.Type.PLAYER_COMMAND, "/recipe").command());
    }

    @Test
    void weaponTypesShareTheUnifiedNavigationButKeepTheirOwnStates() throws Exception {
        WeaponMenuConfig menu = new WeaponMenuConfigLoader(resource("menus/weapons.yml"), sources()).load();

        assertEquals(9, menu.weaponTabs().size());
        org.junit.jupiter.api.Assertions.assertFalse(menu.showUnowned());
        assertEquals(java.util.Set.of("available", "equipped", "locked", "hidden"), menu.cosmeticStates().keySet());
    }

    @Test
    void legendaryCategoriesLoadWithoutAnExternalItemProvider() throws Exception {
        var menu = new LegendaryMenuConfigLoader(resource("menus/legendary.yml"), sources()).load();
        assertEquals(11, menu.weapons().size());
        assertEquals("weapon:sword:lava_sword", menu.weapons().get("lava_sword").target().key());
        for (var entry : menu.weapons().values())
            assertEquals(gg.fotia.cosmetic.catalog.ItemSourceType.VANILLA, entry.icon().source());
    }

    @Test
    void selectedMaterialAndModelOverrideTheLegacyItemWithoutLosingItsName() {
        var yaml = new org.bukkit.configuration.file.YamlConfiguration();
        var tab = yaml.createSection("main-menu");
        tab.set("item.id", "PAPER");
        tab.set("item.name-key", "navigation.main");
        tab.set("selected.material", "DIAMOND");
        tab.set("selected.item-model", "minecraft:emerald");
        tab.set("selected.glow", false);
        var parser = new MenuTemplateParser(sources());

        var selected = parser.variant(tab, "selected", "item");
        var unselected = parser.variant(tab, "unselected", "item");
        assertEquals("DIAMOND", selected.id());
        assertEquals("minecraft:emerald", selected.itemModel());
        assertEquals("navigation.main", selected.nameKey());
        org.junit.jupiter.api.Assertions.assertFalse(selected.glow());
        org.junit.jupiter.api.Assertions.assertTrue(selected.replaceIcon());
        assertEquals("PAPER", unselected.id());
        org.junit.jupiter.api.Assertions.assertNull(unselected.itemModel());
        tab.set("selected.name", "<!i>Custom category");
        org.junit.jupiter.api.Assertions.assertNull(parser.variant(tab, "selected", "item").nameKey());
    }

    @Test
    void conflictingIdAndMaterialAreRejected() {
        var yaml = new org.bukkit.configuration.file.YamlConfiguration();
        var icon = yaml.createSection("icon");
        icon.set("id", "PAPER");
        icon.set("material", "DIAMOND");
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new MenuTemplateParser(sources()).parse(icon, true));
    }

    private File resource(String path) throws URISyntaxException {
        URL resource = getClass().getClassLoader().getResource(path);
        if (resource == null) {
            throw new IllegalStateException("Missing test resource: " + path);
        }
        return new File(resource.toURI());
    }

    private ItemSourceRegistry sources() {
        ItemSourceRegistry registry = mock(ItemSourceRegistry.class);
        ItemSource source = mock(ItemSource.class);
        when(source.valid(anyString())).thenReturn(true);
        when(registry.source(any())).thenReturn(Optional.of(source));
        return registry;
    }
}
