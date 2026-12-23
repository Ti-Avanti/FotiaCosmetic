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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MenuConfigResourceTest {
    @Test
    void mergedAndSplitTabsRespectExistingMarkersAndConfiguredSlots() throws Exception {
        var file = resource("menus/main.yml");
        var yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
        var loader = new MenuConfigLoader(file, sources());
        var rows = new java.util.ArrayList<>(yaml.getStringList("layout"));
        rows.set(0, "MMWWZGGEE");
        yaml.set("layout", rows);
        yaml.set("roles.spawn-menu", "Z");
        yaml.set("external-menu.category-slots", List.of(10, 12, 14, 16));
        var merged = loader.load(yaml);
        assertEquals(List.of(10, 12, 14, 16), merged.external().categorySlots());
        assertEquals(6, merged.external().categories().keySet().stream()
                .filter(id -> merged.external().sameTab(id, "spawn_effect")).count());
        assertFalse(merged.external().usesSpawnTab("spawn_skin"));
        assertFalse(merged.buttons().stream().anyMatch(b -> b.action() == MenuButtonAction.SPAWN_MENU));
        assertEquals(rows, yaml.getStringList("layout"));

        yaml.set("external-menu.split-spawn-tab", true);
        var split = loader.load(yaml);
        assertEquals(4, split.external().categories().keySet().stream()
                .filter(id -> split.external().sameTab(id, "kill")).count());
        assertEquals(2, split.external().categories().keySet().stream()
                .filter(id -> split.external().sameTab(id, "spawn_effect")).count());
        assertTrue(split.external().usesSpawnTab("spawn_skin"));
        assertEquals(List.of(4), split.buttons().stream().filter(b -> b.action() == MenuButtonAction.SPAWN_MENU)
                .findFirst().orElseThrow().slots());
    }

    @Test
    void customSpawnButtonIsHiddenWhenMergedAndReusedWhenSplit() throws Exception {
        var file = resource("menus/main.yml");
        var yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
        var rows = new java.util.ArrayList<>(yaml.getStringList("layout"));
        rows.set(0, "MMWWgGGEE");
        yaml.set("layout", rows);
        yaml.set("buttons.g.action", "spawn-menu");
        var loader = new MenuConfigLoader(file, sources());
        assertFalse(loader.load(yaml).buttons().stream().anyMatch(b -> b.action() == MenuButtonAction.SPAWN_MENU));
        yaml.set("external-menu.split-spawn-tab", true);
        var split = loader.load(yaml);
        assertEquals(List.of(4), split.buttons().stream().filter(b -> b.action() == MenuButtonAction.SPAWN_MENU)
                .flatMap(b -> b.slots().stream()).toList());
        assertEquals(rows, yaml.getStringList("layout"));
        assertFalse(yaml.contains("roles.spawn-menu"));
    }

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
        assertEquals(8, menu.categories().size());
        assertEquals("slot:parachute", menu.categories().get("parachute").target());
        assertEquals(List.of(2, 3), menu.weaponMenu().slots());
        assertEquals(List.of(0, 1), menu.navigation().main().slots());
        assertEquals(List.of(5, 6), menu.navigation().legendary().slots());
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
        org.junit.jupiter.api.Assertions.assertTrue(menu.showUnowned());
        org.junit.jupiter.api.Assertions.assertTrue(menu.defaultOwnedOnly());
        org.junit.jupiter.api.Assertions.assertFalse(menu.cosmeticStates().get("locked").replaceIcon());
        org.junit.jupiter.api.Assertions.assertFalse(menu.cosmeticStates().get("locked").hasOwnIcon());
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
        org.junit.jupiter.api.Assertions.assertTrue(menu.showUnowned());
        org.junit.jupiter.api.Assertions.assertTrue(menu.defaultOwnedOnly());
        org.junit.jupiter.api.Assertions.assertFalse(menu.cosmeticStates().get("locked").replaceIcon());
        org.junit.jupiter.api.Assertions.assertFalse(menu.cosmeticStates().get("locked").hasOwnIcon());
        assertEquals(java.util.Set.of("available", "equipped", "locked", "hidden"), menu.cosmeticStates().keySet());
    }

    @Test
    void legendaryCategoriesLoadWithoutAnExternalItemProvider() throws Exception {
        var menu = new LegendaryMenuConfigLoader(resource("menus/legendary.yml"), sources()).load();
        assertEquals(16, menu.weapons().size());
        assertEquals("weapon:crossbow:mountain_cannon", menu.weapons().get("mountain_cannon").target().key());
        assertEquals("fotia:banshan", menu.weapons().get("mountain_cannon").icon().itemModel());
        assertEquals("weapon:chestplate:iron_vest", menu.weapons().get("iron_vest").target().key());
        assertEquals("weapon:lantern:soul_lantern", menu.weapons().get("soul_lantern").target().key());
        assertEquals("fotia:tuning_edge", menu.weapons().get("jiefeng").icon().itemModel());
        assertEquals("fotia:covenant", menu.weapons().get("blood_blade").icon().itemModel());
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

    @Test
    void visibilityMigrationEnablesBrowsingAndRemovesOnlyTheOldBarrier() throws Exception {
        for (String path : List.of("menus/main.yml", "menus/weapons.yml")) {
            var defaults = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(resource(path));
            var current = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(resource(path));
            current.set("default-owned-only", null);
            current.set("show-unowned", false);
            current.set("cosmetic-states.locked.replace-icon", true);
            current.set("cosmetic-states.locked.id", "BARRIER");
            current.set("cosmetic-states.locked.lore", List.of("<!i>自定义提示"));
            var layout = current.getStringList("layout");

            org.junit.jupiter.api.Assertions.assertTrue(MenuVisibilityMigration.merge(current, defaults));
            org.junit.jupiter.api.Assertions.assertTrue(current.getBoolean("show-unowned"));
            org.junit.jupiter.api.Assertions.assertTrue(current.getBoolean("default-owned-only"));
            org.junit.jupiter.api.Assertions.assertFalse(current.getBoolean("cosmetic-states.locked.replace-icon"));
            org.junit.jupiter.api.Assertions.assertFalse(current.contains("cosmetic-states.locked.id"));
            assertEquals(layout, current.getStringList("layout"));
            assertEquals(List.of("<!i>自定义提示"), current.getStringList("cosmetic-states.locked.lore"));
            org.junit.jupiter.api.Assertions.assertFalse(MenuVisibilityMigration.merge(current, defaults));

            current.set("show-unowned", false);
            current.set("default-owned-only", false);
            org.junit.jupiter.api.Assertions.assertFalse(MenuVisibilityMigration.merge(current, defaults));
            org.junit.jupiter.api.Assertions.assertFalse(current.getBoolean("show-unowned"));
            org.junit.jupiter.api.Assertions.assertFalse(current.getBoolean("default-owned-only"));

            current.set("default-owned-only", null);
            current.set("cosmetic-states.locked.id", "DIAMOND");
            current.set("cosmetic-states.locked.replace-icon", true);
            org.junit.jupiter.api.Assertions.assertTrue(MenuVisibilityMigration.merge(current, defaults));
            assertEquals("DIAMOND", current.getString("cosmetic-states.locked.id"));
            org.junit.jupiter.api.Assertions.assertTrue(current.getBoolean("cosmetic-states.locked.replace-icon"));
        }
    }

    @Test
    void configuredInitialFilterIsLoadedForBothOrdinaryMenus(@org.junit.jupiter.api.io.TempDir java.nio.file.Path temp) throws Exception {
        for (String path : List.of("menus/main.yml", "menus/weapons.yml")) {
            var yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(resource(path));
            yaml.set("default-owned-only", false);
            var file = temp.resolve(java.nio.file.Path.of(path).getFileName());
            java.nio.file.Files.writeString(file, yaml.saveToString(), java.nio.charset.StandardCharsets.UTF_8);
            boolean ownedOnly = path.endsWith("main.yml")
                    ? new MenuConfigLoader(file.toFile(), sources()).load().defaultOwnedOnly()
                    : new WeaponMenuConfigLoader(file.toFile(), sources()).load().defaultOwnedOnly();
            org.junit.jupiter.api.Assertions.assertFalse(ownedOnly);
        }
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
