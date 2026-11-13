package gg.fotia.cosmetic.rarity;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RarityLoaderTest {
    @TempDir Path directory;
    @Test void supportsCustomLocalizedNamesAndExplicitOrderWithUngradedCompatibility() throws Exception {
        var path = directory.resolve("rarities.yml");
        Files.writeString(path, "menu-sort-order: [mythic, none]\nrarities:\n  none: {name-key: rarity.none, show-label: false}\n  mythic:\n    name: {zh_cn: '&d神话', en_us: Mythic}\n", StandardCharsets.UTF_8);
        var c = RarityLoader.load(path.toFile());
        assertEquals("none", c.require(null, "cosmetics.old.rarity"));
        assertEquals("&d神话", c.find("mythic").text().name("zh_cn", "en_us").orElseThrow());
        assertFalse(c.find("none").showLabel()); assertTrue(c.rank("mythic") < c.rank("none"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> c.require("typo", "cosmetics.hat.rarity")).getMessage().contains("cosmetics.hat.rarity"));
    }
    @Test void invalidGlobalOrderReportsFileAndDoesNotSilentlyFallback() throws Exception {
        var path = directory.resolve("rarities.yml");
        Files.writeString(path, "menu-sort-order: [missing]\nrarities:\n  none: {name-key: rarity.none}\n", StandardCharsets.UTF_8);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> RarityLoader.load(path.toFile())).getMessage().contains("rarities.yml"));
    }
}
