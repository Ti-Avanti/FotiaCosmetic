package gg.fotia.cosmetic.gui.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FutureUiWardrobeMigrationTest {
    @TempDir Path folder;

    @Test
    void upgradesOldDefaultCapacitiesOnceAndPreservesBackup() throws Exception {
        String original = "futureui:\n  menu: fotiacosmetic/wardrobe\n  page-size: 4\n  compact:\n    menu: fotiacosmetic/wardrobe_compact\n    page-size: 2\n    category-page-size: 2\n";
        var plugin = prepare(original, "models: {}\n");
        FutureUiWardrobeMigration.migrate(plugin);
        var yaml = YamlConfiguration.loadConfiguration(folder.resolve("menus/main.yml").toFile());
        assertEquals(12, yaml.getInt("futureui.page-size"));
        assertEquals(24, yaml.getInt("futureui.compact.page-size"));
        assertEquals(3, yaml.getInt("futureui.compact.category-page-size"));
        FutureUiWardrobeMigration.migrate(plugin);
        assertEquals(original, Files.readString(folder.resolve("menus/main.yml.before-wardrobe.bak")));
        String preview = Files.readString(folder.resolve("futureui-preview.yml"));
        assertTrue(preview.contains("wardrobe-stage.png"));
        assertTrue(preview.contains("衣橱大预览"));
        assertFalse(preview.startsWith("\ufeff"));
    }

    @Test
    void keepsCustomMenusCapacitiesAndExplicitlyDisabledStage() throws Exception {
        var plugin = prepare("futureui:\n  menu: custom/studio\n  page-size: 4\n  compact:\n    menu: fotiacosmetic/wardrobe_compact\n    page-size: 9\n    category-page-size: 6\n", "stage-background: ''\nmodels: {}\n");
        FutureUiWardrobeMigration.migrate(plugin);
        var yaml = YamlConfiguration.loadConfiguration(folder.resolve("menus/main.yml").toFile());
        assertEquals("custom/studio", yaml.getString("futureui.menu"));
        assertEquals(4, yaml.getInt("futureui.page-size"));
        assertEquals(9, yaml.getInt("futureui.compact.page-size"));
        assertEquals(6, yaml.getInt("futureui.compact.category-page-size"));
        assertEquals("", YamlConfiguration.loadConfiguration(folder.resolve("futureui-preview.yml").toFile()).getString("stage-background"));
    }

    private JavaPlugin prepare(String menu, String preview) throws Exception {
        Files.createDirectories(folder.resolve("menus"));
        Files.writeString(folder.resolve("menus/main.yml"), menu, StandardCharsets.UTF_8);
        Files.writeString(folder.resolve("futureui-preview.yml"), preview, StandardCharsets.UTF_8);
        var plugin = mock(JavaPlugin.class);
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        return plugin;
    }
}
