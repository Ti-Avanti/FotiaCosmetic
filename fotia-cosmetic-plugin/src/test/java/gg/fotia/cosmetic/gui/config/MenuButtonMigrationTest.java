package gg.fotia.cosmetic.gui.config;

import java.nio.file.Files;
import java.nio.file.Path;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MenuButtonMigrationTest {
    @TempDir Path directory;

    @Test
    void fillsOnlyMissingControlsAndStatesAndKeepsTheOriginalBackup() throws Exception {
        Path menus = Files.createDirectories(directory.resolve("menus"));
        var main = new YamlConfiguration();
        main.set("controls.previous.hide-when-disabled", false);
        main.set("main-menu.item.id", "PAPER");
        main.set("main-menu.item.item-model", "fotia:custom_menu");
        main.set("main-menu.selected.material", "DIAMOND");
        main.set("main-menu.selected.glow", false);
        Files.writeString(menus.resolve("main.yml"), main.saveToString());
        var legendary = new YamlConfiguration();
        legendary.set("weapons.lava_sword.icon.id", "DIAMOND_SWORD");
        legendary.set("weapons.lava_sword.icon.glow", false);
        Files.writeString(menus.resolve("legendary.yml"), legendary.saveToString());
        String original = Files.readString(menus.resolve("main.yml"));
        JavaPlugin plugin = mock(JavaPlugin.class);
        when(plugin.getDataFolder()).thenReturn(directory.toFile());

        MenuButtonMigration.migrate(plugin);
        var result = YamlConfiguration.loadConfiguration(menus.resolve("main.yml").toFile());
        assertFalse(result.getBoolean("controls.previous.hide-when-disabled"));
        assertTrue(result.getBoolean("controls.next.hide-when-disabled"));
        assertTrue(result.getBoolean("controls.category-previous.hide-when-disabled"));
        assertTrue(result.getBoolean("controls.category-next.hide-when-disabled"));
        assertEquals("fotia:custom_menu", result.getString("main-menu.item.item-model"));
        assertEquals("DIAMOND", result.getString("main-menu.selected.material"));
        assertFalse(result.getBoolean("main-menu.selected.glow"));
        assertTrue(result.contains("main-menu.unselected"));
        assertTrue(result.isConfigurationSection("buttons"));
        var legendaryResult = YamlConfiguration.loadConfiguration(menus.resolve("legendary.yml").toFile());
        assertFalse(legendaryResult.getBoolean("weapons.lava_sword.selected.glow"));
        assertFalse(legendaryResult.getBoolean("weapons.lava_sword.unselected.glow"));

        String migrated = Files.readString(menus.resolve("main.yml"));
        MenuButtonMigration.migrate(plugin);
        assertEquals(migrated, Files.readString(menus.resolve("main.yml")));
        assertEquals(original, Files.readString(menus.resolve("main.yml.before-button-states.bak")));
    }
}
