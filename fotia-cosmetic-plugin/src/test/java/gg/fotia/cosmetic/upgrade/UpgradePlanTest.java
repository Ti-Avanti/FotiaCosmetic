package gg.fotia.cosmetic.upgrade;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.catalog.*;
import gg.fotia.cosmetic.item.ItemSource;
import gg.fotia.cosmetic.item.ItemSourceRegistry;
import gg.fotia.cosmetic.storage.ProfileData;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static gg.fotia.cosmetic.upgrade.UpgradePlan.Kind.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UpgradePlanTest {
    @TempDir Path folder;
    private final UUID id = UUID.randomUUID();

    private CosmeticCatalog catalog(boolean fallback) {
        var group = new UpgradeGroup("龙", List.of("a", "a", "b", "disabled", "missing", "plain"), fallback, "7d");
        List<CosmeticDefinition> items = new ArrayList<>();
        for (String name : List.of("a", "b", "disabled", "plain")) {
            var base = mock(CosmeticDefinition.class);
            when(base.id()).thenReturn(name);
            when(base.target()).thenReturn(new SlotTarget(CosmeticSlot.HEAD));
            when(base.obtainable()).thenReturn(!name.equals("disabled"));
            if (!name.equals("plain")) when(base.advanced()).thenReturn(mock(CosmeticDefinition.class));
            items.add(base);
        }
        return new CosmeticCatalog(items, Map.of("dragon", group));
    }

    @Test void ownershipWinsThenOneFallbackThenComplete() {
        var catalog = catalog(true);
        var profile = new ProfileData(id, Map.of("a", 0L), Map.of(), Map.of());
        var normal = profile.snapshot();
        var now = System.currentTimeMillis();
        var pool = UpgradePlan.pool(catalog, normal, catalog.upgradeGroups().get("dragon"), now);
        assertEquals(List.of("a"), pool.owned());
        assertEquals(List.of("b"), pool.missing());
        assertEquals(new UpgradePlan(UPGRADED, "a"), UpgradePlan.random(catalog, normal, "dragon", now));
        var partial = new ProfileData(id, Map.of("a", 0L), Map.of(), Map.of(), Map.of(), Map.of(), 1,
                profile.armorTrims(), Map.of("a", now)).snapshot();
        assertEquals(new UpgradePlan(GRANTED, "b", now + 604800000L), UpgradePlan.random(catalog, partial, "dragon", now));
        assertEquals(NONE, UpgradePlan.random(catalog(false), partial, "dragon", now).kind());
        assertEquals(ALREADY, UpgradePlan.specific(catalog, partial, "a", now).kind());
        assertEquals(NOT_OWNED, UpgradePlan.specific(catalog, partial, "b", now).kind());
        assertEquals(UNAVAILABLE, UpgradePlan.specific(catalog, partial, "plain", now).kind());
        assertEquals(UNKNOWN_GROUP, UpgradePlan.random(catalog, partial, "unknown", now).kind());
        var complete = new ProfileData(id, Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), 2,
                profile.armorTrims(), Map.of("a", now, "b", now)).snapshot();
        assertEquals(COMPLETE, UpgradePlan.random(catalog, complete, "dragon", now).kind());
    }

    @Test void checksTimedAndExternalOwnershipAtSelection() {
        var now = System.currentTimeMillis();
        var snapshot = new ProfileData(id, Map.of("a", now + 50000), Map.of(), Map.of(), Map.of(), Map.of("b", 0L)).snapshot();
        var catalog = catalog(false);
        assertEquals(UPGRADED, UpgradePlan.specific(catalog, snapshot, "a", now).kind());
        assertEquals(NOT_OWNED, UpgradePlan.specific(catalog, snapshot, "a", now + 50000).kind());
        assertEquals("b", UpgradePlan.random(catalog, snapshot, "dragon", now + 50000).id());
    }

    @Test void parsesOneEntryAndKeepsItsTargetAndSeparateModels() throws Exception {
        var directory = Files.createDirectories(folder.resolve("cosmetics"));
        Files.writeString(directory.resolve("hats.yml"), """
                cosmetics:
                  hat:
                    target: slot:head
                    category: head
                    icon: {id: PAPER}
                    visual-item: {id: GOLDEN_HELMET}
                    actual-item: {id: GOLDEN_HELMET}
                    advanced:
                      enabled: true
                      icon: {id: FEATHER}
                      visual-item: {id: DIAMOND_HELMET}
                      actual-item: {id: IRON_HELMET}
                """);
        var plugin = mock(Plugin.class);
        when(plugin.getDataFolder()).thenReturn(folder.toFile());
        var sources = mock(ItemSourceRegistry.class);
        var source = mock(ItemSource.class);
        when(source.valid(anyString())).thenReturn(true);
        when(sources.source(ItemSourceType.VANILLA)).thenReturn(Optional.of(source));
        var result = new CatalogLoader(plugin, sources).load();
        assertEquals(List.of(), result.errors());
        assertEquals(1, result.catalog().definitions().size());
        var base = result.catalog().find("hat").orElseThrow();
        var advanced = base.advanced();
        assertEquals(base.id(), advanced.id());
        assertEquals(base.target(), advanced.target());
        assertEquals("FEATHER", advanced.icon().id());
        assertEquals("DIAMOND_HELMET", advanced.visualItem().id());
        assertEquals("IRON_HELMET", advanced.actualItem().id());
        assertSame(base, CosmeticDefinition.appearance(base, ProfileData.empty(id).snapshot()));
        var upgraded = new ProfileData(id, Map.of("hat", 0L), Map.of(), Map.of(), Map.of(), Map.of(), 1,
                ProfileData.empty(id).armorTrims(), Map.of("hat", 123L));
        assertSame(advanced, CosmeticDefinition.appearance(base, upgraded.snapshot()));
        assertEquals(Set.of("hat"), upgraded.snapshot().ownedCosmetics());
    }

    @Test void groupDefaultsOffAndRejectsInvalidDuration() throws Exception {
        var file = folder.resolve("upgrade-groups.yml");
        Files.writeString(file, "groups:\n  dragon:\n    cosmetics: [a, A, b]\n");
        var group = UpgradeGroup.load(file.toFile()).get("dragon");
        assertEquals(List.of("a", "b"), group.cosmetics());
        assertFalse(group.fallback());
        Files.writeString(file, "groups:\n  dragon:\n    cosmetics: [a]\n    fallback: {enabled: true, duration: bogus}\n");
        assertThrows(IllegalArgumentException.class, () -> UpgradeGroup.load(file.toFile()));
    }
}
