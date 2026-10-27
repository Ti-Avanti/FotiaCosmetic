package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.item.ItemSource;
import gg.fotia.cosmetic.item.ItemSourceRegistry;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class MenuButtonConfigTest {
    @TempDir Path directory;

    @Test
    void independentInstancesReplaceLegacyCharacterAndShareTheSameAction() throws Exception {
        var yaml = defaults();
        rows(yaml, "aabWWWGGG", "PB..U...N");
        yaml.set("buttons.a.action", "main-menu");
        yaml.set("buttons.a.item.material", "PAPER");
        yaml.set("buttons.a.item.name", "<!i>&aCustom");
        yaml.set("buttons.a.selected.material", "EMERALD");
        yaml.set("buttons.a.selected.glow", false);
        yaml.set("buttons.b.action", "main-menu");
        yaml.set("buttons.b.item.id", "DIAMOND");
        yaml.set("buttons.b.item.item-model", "minecraft:emerald");
        var menu = load(yaml);
        var a = button(menu, 'a');
        var b = button(menu, 'b');
        assertEquals(List.of(0, 1), a.slots());
        assertEquals(List.of(2), b.slots());
        assertEquals(a.action(), b.action());
        assertEquals("EMERALD", a.main().active().id());
        assertEquals("PAPER", a.main().inactive().id());
        assertFalse(a.main().active().glow());
        assertNull(a.main().active().nameKey());
        assertEquals("<!i>&aCustom", a.main().active().name());
        assertEquals("DIAMOND", b.main().active().id());
        assertEquals("DIAMOND", b.main().inactive().id());
        assertEquals("minecraft:emerald", b.main().inactive().itemModel());
        assertTrue(menu.navigation().main().slots().isEmpty());
    }

    @Test
    void duplicateControlsKeepIndependentDisabledAppearancesAndVisibility() throws Exception {
        var yaml = defaults();
        rows(yaml, "MMMWWWGGG", "PBccU.ddN");
        for (String id : List.of("c", "d")) yaml.set("buttons." + id + ".action", "next");
        yaml.set("buttons.c.item.material", "PAPER");
        yaml.set("buttons.c.disabled.material", "RED_DYE");
        yaml.set("buttons.c.hide-when-disabled", false);
        yaml.set("buttons.d.item.material", "DIAMOND");
        var menu = load(yaml);
        assertFalse(button(menu, 'c').main().hideWhenDisabled());
        assertEquals("RED_DYE", button(menu, 'c').main().inactive().id());
        assertTrue(button(menu, 'd').main().hideWhenDisabled());
        assertEquals(List.of(51, 52), button(menu, 'd').slots());
    }

    @Test
    void unequipRetainsContextSpecificLabelsAndResetCanReplaceIt() throws Exception {
        var yaml = defaults();
        rows(yaml, "MMMWWWGGG", "PB..a.b.N");
        yaml.set("buttons.a.action", "unequip");
        yaml.set("buttons.a.item.material", "DIAMOND");
        yaml.set("buttons.b.action", "reset");
        var menu = load(yaml);
        assertEquals("control.unequip.enabled", button(menu, 'a').main().active().nameKey());
        assertEquals("navigation.reset", button(menu, 'a').weapons().active().nameKey());
        assertEquals("DIAMOND", button(menu, 'a').weapons().inactive().id());
        rows(yaml, "MMMWWWGGG", "PB....b.N");
        assertDoesNotThrow(() -> load(yaml));
    }

    @Test
    void legacyLayoutRetainsRepeatedSlotsAndDefaultButtons() throws Exception {
        var menu = load(defaults());
        assertEquals(List.of(0, 1), button(menu, 'M').slots());
        assertEquals("CHEST", button(menu, 'M').main().active().id());
        assertTrue(button(menu, 'M').main().active().glow());
        assertFalse(button(menu, 'M').main().inactive().glow());
        assertTrue(button(menu, 'N').main().hideWhenDisabled());
        assertEquals(MenuButtonAction.BACK, button(menu, 'B').action());
    }

    @Test
    void invalidDefinitionsReportTheConfigurationPath() throws Exception {
        var yaml = defaults();
        yaml.set("buttons.M.action", "main-menu");
        assertTrue(assertThrows(IllegalArgumentException.class, () -> load(yaml)).getMessage().contains("buttons.M"));
        yaml.set("buttons", null);
        yaml.set("buttons.a.action", "unknown");
        assertTrue(assertThrows(IllegalArgumentException.class, () -> load(yaml)).getMessage().contains("buttons.a.action"));
        yaml.set("buttons.a.action", "next");
        yaml.set("buttons.a.selected.material", "PAPER");
        assertTrue(assertThrows(IllegalArgumentException.class, () -> load(yaml)).getMessage().contains("buttons.a.selected"));
        yaml.set("buttons.a.selected", null);
        yaml.set("buttons.a.hide-when-disabled", "yes");
        assertTrue(assertThrows(IllegalArgumentException.class, () -> load(yaml)).getMessage().contains("hide-when-disabled"));
        yaml.set("buttons.a.hide-when-disabled", null);
        yaml.set("buttons.a.item", "PAPER");
        assertTrue(assertThrows(IllegalArgumentException.class, () -> load(yaml)).getMessage().contains("buttons.a.item"));
    }

    private void rows(YamlConfiguration yaml, String first, String last) {
        yaml.set("layout", List.of(first, "LCCCCCCCR", "SSSSSSSSS", "SSSSSSSSS", "SSSSSSSSS", last));
    }

    private MenuButtonDefinition button(MenuConfig menu, char symbol) {
        return menu.buttons().stream().filter(button -> button.symbol() == symbol).findFirst().orElseThrow();
    }

    private YamlConfiguration defaults() throws Exception {
        try (var stream = getClass().getResourceAsStream("/menus/main.yml")) {
            return YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
    }

    private MenuConfig load(YamlConfiguration yaml) throws Exception {
        Path file = directory.resolve("main.yml");
        Files.writeString(file, yaml.saveToString(), StandardCharsets.UTF_8);
        var source = mock(ItemSource.class);
        when(source.valid(anyString())).thenReturn(true);
        var registry = mock(ItemSourceRegistry.class);
        when(registry.source(any())).thenReturn(Optional.of(source));
        return new MenuConfigLoader(file.toFile(), registry).load();
    }
}
