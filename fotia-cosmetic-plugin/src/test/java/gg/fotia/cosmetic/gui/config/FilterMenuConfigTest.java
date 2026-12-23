package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.item.ItemSourceRegistry;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.inventory.ClickType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class FilterMenuConfigTest {
    @TempDir Path directory;

    @Test void oldWindowIsBackedUpAndMigratedWithoutLosingAppearance() throws Exception {
        var yaml = defaults(); yaml.set("click-actions", null); yaml.set("hint-key", null);
        yaml.set("layout", List.of("#########")); yaml.set("roles.filler", "#"); yaml.set("title-key", "old.title");
        yaml.set("entry.item-model", "minecraft:emerald");
        yaml.set("entry.lore-keys", List.of("filter-menu.ownership-line", "filter-menu.hint", "custom.hint"));
        var file = save(yaml); byte[] before = Files.readAllBytes(file);
        var config = loader(file).load();
        assertEquals(FilterClickAction.RARITY, config.clickActions().get(ClickType.RIGHT));
        assertEquals("minecraft:emerald", config.entry().itemModel());
        assertEquals(List.of("filter-menu.ownership-line", "custom.hint"), config.entry().loreKeys());
        assertArrayEquals(before, Files.readAllBytes(directory.resolve("filters.yml.before-inline-filter.bak")));
        var migrated = YamlConfiguration.loadConfiguration(file.toFile());
        assertFalse(migrated.contains("layout")); assertFalse(migrated.contains("roles"));
        byte[] once = Files.readAllBytes(file); loader(file).load(); assertArrayEquals(once, Files.readAllBytes(file));
    }

    @Test void configuredActionsAreNotReplacedByDefaults() throws Exception {
        var yaml = defaults(); yaml.set("click-actions", null); yaml.set("click-actions.right", "ownership");
        var config = loader(save(yaml)).load();
        assertEquals(1, config.clickActions().size()); assertEquals(FilterClickAction.OWNERSHIP, config.clickActions().get(ClickType.RIGHT));
    }

    @Test void upgradeOptionsInheritBundledDefaultsAndCanBeDisabledSeparately() throws Exception {
        var yaml = defaults();
        yaml.set("upgrades", null);
        var previous = loader(save(yaml)).load();
        assertTrue(previous.upgradedFilter());
        assertTrue(previous.showUpgradeHint());
        yaml.set("upgrades.filter", false);
        var hidden = loader(save(yaml)).load();
        assertFalse(hidden.upgradedFilter());
        assertTrue(hidden.showUpgradeHint());
        yaml.set("upgrades.show-hint", false);
        assertFalse(loader(save(yaml)).load().showUpgradeHint());
    }

    @Test void invalidClickReportsItsConfigurationPath() throws Exception {
        var yaml = defaults(); yaml.set("click-actions.drop", "rarity");
        var error = assertThrows(IllegalArgumentException.class, () -> loader(save(yaml)).load());
        assertTrue(error.getMessage().contains("filters.yml")); assertTrue(error.getMessage().contains("click-actions.drop"));
    }

    private YamlConfiguration defaults() throws Exception {
        try (var reader = new InputStreamReader(getClass().getResourceAsStream("/menus/filters.yml"), StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        }
    }
    private Path save(YamlConfiguration yaml) throws Exception {
        var path = directory.resolve("filters.yml"); Files.writeString(path, yaml.saveToString(), StandardCharsets.UTF_8); return path;
    }
    private FilterMenuConfigLoader loader(Path file) { return new FilterMenuConfigLoader(file.toFile(), mock(ItemSourceRegistry.class)); }
}
