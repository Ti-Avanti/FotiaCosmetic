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
