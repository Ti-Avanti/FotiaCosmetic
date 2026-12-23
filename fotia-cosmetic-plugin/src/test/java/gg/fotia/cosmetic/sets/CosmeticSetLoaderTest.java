package gg.fotia.cosmetic.sets;

import gg.fotia.cosmetic.catalog.*;
import gg.fotia.cosmetic.item.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CosmeticSetLoaderTest {
    @TempDir Path directory;
    private CosmeticSetLoader loader(String... ids) {
        var sources = mock(ItemSourceRegistry.class);
        var source = mock(ItemSource.class);
        when(sources.source(ItemSourceType.VANILLA)).thenReturn(Optional.of(source));
        when(source.valid(anyString())).thenReturn(true);
        var cosmetics = Arrays.stream(ids).map(id -> {
            var item = mock(CosmeticDefinition.class);
            when(item.id()).thenReturn(id);
            when(item.target()).thenReturn(CosmeticTargets.parse("slot:head"));
            return item;
        }).toList();
        return new CosmeticSetLoader(directory, new CosmeticCatalog(cosmetics), sources);
    }

    @Test void resolvesAcrossFilesAndIsolatesBrokenPaths() throws Exception {
        String fields = "    name: Set\n    icon: {id: CHEST}\n";
        Files.writeString(directory.resolve("a.yml"), "sets:\n  root:\n" + fields + "    children: [THEME]\n"
                + "  cycle_a:\n" + fields + "    children: [cycle_b]\n"
                + "  cycle_b:\n" + fields + "    children: [cycle_a]\n"
                + "  missing:\n" + fields + "    children: [absent]\n"
                + "  duplicate:\n" + fields + "    children: [theme, THEME]\n"
                + "  mixed:\n" + fields + "    children: [theme]\n    members: [hat]\n"
                + "  fourth:\n" + fields + "    children: [root]\n");
        Files.writeString(directory.resolve("b.yml"), "sets:\n  theme:\n" + fields + "    children: [winter]\n"
                + "  winter:\n" + fields + "    members: [hat]\n");
        var result = loader("hat").load();
        assertEquals(List.of("root"), result.catalog().level("").stream().map(CosmeticSetDefinition::id).toList());
        assertEquals(List.of("hat"), result.catalog().memberIds("root"));
        assertEquals(6, result.errors().size(), result.errors().toString());
        for (String id : List.of("cycle_a", "cycle_b", "missing", "duplicate", "mixed", "fourth")) {
            assertTrue(result.errors().stream().anyMatch(error -> error.contains("a.yml#sets." + id + "：")));
            assertTrue(result.catalog().find(id).isEmpty());
        }
    }

    @Test void bundledSeriesIsOptInAndCanBeEnabledWithDefaultCosmetics() throws Exception {
        String example;
        try (var source = getClass().getResourceAsStream("/sets/series.yml")) {
            example = new String(Objects.requireNonNull(source).readAllBytes(), StandardCharsets.UTF_8);
        }
        var file = directory.resolve("series.yml");
        Files.writeString(file, example);
        var loader = loader("example_hat", "example_back", "example_sword", "example_balloon");
        assertTrue(loader.load().catalog().definitions().isEmpty());
        Files.writeString(file, example.replace("enabled: false", "enabled: true"));
        var result = loader.load();
        assertTrue(result.errors().isEmpty(), result.errors().toString());
        assertEquals(1, result.catalog().level("").size());
        assertEquals(2, result.catalog().level("example_dragons").size());
        assertEquals(4, result.catalog().memberIds("example_myth").size());
    }

    @Test void isolatesInvalidReferencesDuplicateIdsAndEmptySetsWithTheirPaths() throws Exception {
        var hat = mock(CosmeticDefinition.class); when(hat.id()).thenReturn("hat"); when(hat.category()).thenReturn("head");
        var sword = mock(CosmeticDefinition.class); when(sword.id()).thenReturn("sword"); when(sword.category()).thenReturn("weapons");
        when(hat.target()).thenReturn(CosmeticTargets.parse("slot:head"));
        when(sword.target()).thenReturn(CosmeticTargets.parse("weapon:sword"));
        var sources = mock(ItemSourceRegistry.class); var source = mock(ItemSource.class);
        when(sources.source(ItemSourceType.VANILLA)).thenReturn(Optional.of(source)); when(source.valid(anyString())).thenReturn(true);
        String good = "    name: {zh_cn: '&6骑士套装', en_us: Knight}\n    icon: {source: VANILLA, id: CHEST}\n";
        Files.writeString(directory.resolve("a.yml"), "sets:\n  knight:\n" + good + "    members: [sword, hat]\n"
                + "  missing:\n" + good + "    members: [missing_skin]\n"
                + "  empty:\n" + good + "    members: []\n"
                + "  duplicate_member:\n" + good + "    members: [hat, hat]\n"
                + "  disabled:\n    enabled: false\n", StandardCharsets.UTF_8);
        Files.writeString(directory.resolve("b.yml"), "sets:\n  knight:\n" + good + "    members: [hat]\n", StandardCharsets.UTF_8);
        var result = new CosmeticSetLoader(directory, new CosmeticCatalog(List.of(hat, sword)), sources).load();
        assertEquals(1, result.catalog().definitions().size());
        var set = result.catalog().find("knight").orElseThrow();
        assertEquals(List.of("sword", "hat"), set.members());
        assertEquals("&6骑士套装", set.text().name("zh_cn", "en_us").orElseThrow());
        assertEquals("golden_helmet", set.futureUiIcon());
        assertEquals(4, result.errors().size());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("a.yml#sets.missing") && e.contains("missing_skin")));
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("b.yml#sets.knight") && e.contains("重复")));
    }
}
