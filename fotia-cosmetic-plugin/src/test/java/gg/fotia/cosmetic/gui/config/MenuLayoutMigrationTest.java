package gg.fotia.cosmetic.gui.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MenuLayoutMigrationTest {
    @TempDir Path directory;

    @Test
    void upgradesDefaultLayoutOnceAndPreservesCustomSettings() throws Exception {
        Path file = prepare(List.of("##M#W#G##", "LCCCCCCCR", "#SSSSSSS#", "#SSSSSSS#", "#SSSSSSS#", "P###U#X#N"));
        var previous = YamlConfiguration.loadConfiguration(file.toFile());
        previous.set("ui-engine", "futureui");
        previous.set("weapon-menu.item.name", "<!i>自定义武器入口");
        previous.set("controls.back.action.type", "PLAYER_COMMAND");
        previous.set("controls.back.action.command", "recipe");
        Files.writeString(file, previous.saveToString());
        String original = Files.readString(file);
        JavaPlugin plugin = plugin();

        MenuLayoutMigration.migrate(plugin);
        var migrated = YamlConfiguration.loadConfiguration(file.toFile());
        assertEquals(3, migrated.getInt("menu-version"));
        assertEquals("MMWW.GGEE", migrated.getStringList("layout").getFirst());
        assertFalse(migrated.contains("roles.spawn-menu"));
        assertFalse(migrated.getBoolean("external-menu.split-spawn-tab"));
        assertTrue(migrated.contains("external-menu.categories.spawn_skin"));
        assertTrue(migrated.contains("external-menu.categories.spawn_effect"));
        assertEquals("PBFQU...N", migrated.getStringList("layout").getLast());
        assertEquals("futureui", migrated.getString("ui-engine"));
        assertEquals("<!i>自定义武器入口", migrated.getString("weapon-menu.item.name"));
        assertEquals("recipe", migrated.getString("controls.back.action.command"));
        assertEquals(original, Files.readString(file.resolveSibling("main.yml.before-layout-v3.bak")));

        String firstUpgrade = Files.readString(file);
        MenuLayoutMigration.migrate(plugin);
        assertEquals(firstUpgrade, Files.readString(file));
        assertEquals(original, Files.readString(file.resolveSibling("main.yml.before-layout-v3.bak")));
    }

    @Test
    void keepsCustomPositionsAndMakesUnboundCellsExplicit() throws Exception {
        Path file = prepare(List.of("M?..W...G", "LCCCCCCCR", "#SSSSSSS#", "#SSSSSSS#", "#SSSSSSS#", "P##XU###N"));
        MenuLayoutMigration.migrate(plugin());
        var migrated = YamlConfiguration.loadConfiguration(file.toFile());
        assertEquals("M...W...G", migrated.getStringList("layout").getFirst());
        assertEquals("P##XU###N", migrated.getStringList("layout").getLast());
        assertEquals(".", migrated.getString("roles.empty"));
        assertEquals("CLOSE", migrated.getString("controls.back.action.type"));
        assertNotNull(migrated.getString("controls.back.item.name-key"));
    }

    @Test
    void mergedMigrationKeepsCustomLayoutAndDoesNotReinsertSpawnOnRestart() throws Exception {
        var rows = List.of("MMWW.GGEE", "LCCCCCCCR", "SSSSSSSSS", "SSSSSSSSS", "SSSSSSSSS", "PBFQU...N");
        Path file = prepare(rows);
        Files.createDirectories(directory.resolve("languages"));
        var yaml = YamlConfiguration.loadConfiguration(file.toFile());
        yaml.set("menu-version", 3);
        yaml.set("roles.empty", ".");
        yaml.set("external-menu.split-spawn-tab", null);
        yaml.set("external-menu.categories.spawn_skin.item.material", "DIAMOND");
        Files.writeString(file, yaml.saveToString());
        JavaPlugin plugin = plugin();

        ExternalMenuMigration.migrate(plugin);
        var merged = YamlConfiguration.loadConfiguration(file.toFile());
        assertTrue(merged.isBoolean("external-menu.split-spawn-tab"));
        assertFalse(merged.getBoolean("external-menu.split-spawn-tab"));
        assertEquals(rows, merged.getStringList("layout"));
        assertFalse(merged.contains("roles.spawn-menu"));
        assertEquals("DIAMOND", merged.getString("external-menu.categories.spawn_skin.item.material"));
        String once = Files.readString(file);
        ExternalMenuMigration.migrate(plugin);
        assertEquals(once, Files.readString(file));

        merged.set("external-menu.split-spawn-tab", true);
        Files.writeString(file, merged.saveToString());
        ExternalMenuMigration.migrate(plugin);
        var split = YamlConfiguration.loadConfiguration(file.toFile());
        assertEquals("Z", split.getString("roles.spawn-menu"));
        assertEquals("MMWWZGGEE", split.getStringList("layout").getFirst());
        assertFalse(ExternalMenuMigration.ensureSpawnTab(split));
    }

    private Path prepare(List<String> layout) throws Exception {
        var yaml = new YamlConfiguration();
        try (var reader = new java.io.InputStreamReader(getClass().getClassLoader().getResourceAsStream("menus/main.yml"),
                java.nio.charset.StandardCharsets.UTF_8)) { yaml.load(reader); }
        yaml.set("menu-version", 2);
        yaml.set("layout", layout);
        yaml.set("roles.back", null);
        yaml.set("roles.empty", null);
        yaml.set("controls.back", null);
        Path file = directory.resolve("menus/main.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, yaml.saveToString());
        return file;
    }

    private JavaPlugin plugin() {
        JavaPlugin plugin = mock(JavaPlugin.class);
        when(plugin.getDataFolder()).thenReturn(directory.toFile());
        when(plugin.getLogger()).thenReturn(Logger.getAnonymousLogger());
        when(plugin.getResource("menus/main.yml")).thenAnswer(ignored ->
                getClass().getClassLoader().getResourceAsStream("menus/main.yml"));
        return plugin;
    }
}
