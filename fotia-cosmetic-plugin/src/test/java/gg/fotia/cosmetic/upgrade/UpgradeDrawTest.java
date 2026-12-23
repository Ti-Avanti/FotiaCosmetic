package gg.fotia.cosmetic.upgrade;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.catalog.CosmeticCatalog;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.storage.ProfileData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static gg.fotia.cosmetic.upgrade.UpgradeDraw.Stage.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UpgradeDrawTest {
    private static final String YAML = """
            groups:
              fire:
                cosmetics: [a, B, a]
                fallback: {enabled: true, duration: 7d}
                substitute: {enabled: true, targets: [ocean]}
              ice:
                cosmetics: [b, c]
              demon:
                cosmetics: [d, e, D]
                substitute: {enabled: true, targets: [other]}
                compensation: {enabled: true, commands: ['say other']}
              summer:
                cosmetics: [f, g, h, i, j]
              ocean:
                cosmetics: [k]
                fallback: {enabled: true, duration: 2h}
              other:
                cosmetics: [x]
                fallback: {enabled: true}
            series:
              dragon: {groups: [fire, ice, fire]}
              angel: {groups: [ice]}
              summer_series: {groups: [summer]}
              myth:
                name: 神话
                subseries: [dragon, angel]
                substitute:
                  enabled: true
                  mode: ORDERED
                  targets: [ocean, demon, summer_series, DEMON]
                compensation: {enabled: true, commands: ['/say {player}', 'say {uuid}']}
            """;
    @TempDir Path dir;
    private final long now = System.currentTimeMillis();

    private Map<String, UpgradeGroup> groups(String yaml) throws IOException {
        return UpgradeGroup.load(Files.writeString(dir.resolve("upgrade-groups.yml"), yaml).toFile());
    }

    private CosmeticCatalog catalog(String yaml) throws IOException {
        var items = new ArrayList<CosmeticDefinition>();
        for (var id : "abcdefghijkx".split("")) {
            var definition = mock(CosmeticDefinition.class);
            when(definition.id()).thenReturn(id);
            when(definition.target()).thenReturn(new SlotTarget(CosmeticSlot.HEAD));
            when(definition.obtainable()).thenReturn(true);
            when(definition.advanced()).thenReturn(mock(CosmeticDefinition.class));
            items.add(definition);
        }
        return new CosmeticCatalog(items, groups(yaml));
    }

    private UpgradeDraw preview(CosmeticCatalog catalog, String id, String normal, String advanced) {
        var player = UUID.randomUUID();
        var owned = new HashMap<String, Long>();
        var upgraded = new HashMap<String, Long>();
        for (var key : normal.toCharArray()) owned.put(String.valueOf(key), 0L);
        for (var key : advanced.toCharArray()) upgraded.put(String.valueOf(key), now);
        var profile = new ProfileData(player, owned, Map.of(), Map.of(), Map.of(), Map.of(), 0L,
                ProfileData.empty(player).armorTrims(), upgraded);
        return UpgradeDraw.prepare(catalog, profile.snapshot(), catalog.upgradeGroups().get(id), now);
    }

    @Test void supportsAllLevelsAndKeepsLeafRules() throws Exception {
        var catalog = catalog(YAML);
        var myth = catalog.upgradeGroups().get("myth");
        assertEquals(List.of("dragon", "angel"), myth.children());
        assertEquals(List.of("a", "b", "c"), myth.cosmetics());
        assertEquals(Map.of("a", "7d", "b", "7d"), myth.durations());
        assertEquals(MAIN_UPGRADE, preview(catalog, "myth", "abcde", "").stage());
        assertEquals(MAIN_UPGRADE, preview(catalog, "fire", "a", "").stage());
        var draw = preview(catalog, "myth", "d", "a");
        assertEquals(MAIN_GRANT, draw.stage());
        assertEquals(new UpgradePlan(UpgradePlan.Kind.GRANTED, "b", now + 604800000L), draw.draw("myth", new Random()));
        assertEquals(NONE, preview(catalog, "myth", "d", "ab").stage());
        assertEquals(COMPLETE, preview(catalog, "dragon", "d", "abc").stage());
        assertEquals(SUBSTITUTE_GRANT, preview(catalog, "fire", "d", "ab").stage());
    }

    @Test void twoAndFiveItemsGiveEqualGroupOddsEvenInOrderedMode() throws Exception {
        var draw = preview(catalog(YAML), "myth", "defghij", "abc");
        assertEquals(SUBSTITUTE_UPGRADE, draw.stage());
        assertEquals(3, draw.targets().size());
        assertEquals(List.of("demon", "summer_series"), draw.choices().stream().map(UpgradeDraw.Target::id).toList());
        assertEquals(List.of(2, 5), draw.choices().stream().map(t -> t.pool().owned().size()).toList());
        var rng = new Random(123);
        var counts = new HashMap<String, Integer>();
        for (int i = 0; i < 10000; i++) counts.merge(draw.draw("myth", rng).id(), 1, Integer::sum);
        assertEquals(7, counts.size());
        for (var id : List.of("d", "e")) assertEquals(2500, counts.get(id), 150);
        for (var id : List.of("f", "g", "h", "i", "j")) assertEquals(1000, counts.get(id), 150);
    }

    @Test void orderedAndRandomApplyWhenPreferenceIsOff() throws Exception {
        var legacy = YAML.replace("mode: ORDERED", "mode: ORDERED\n      prefer-upgrade: false");
        var draw = preview(catalog(legacy), "myth", "def", "abc");
        assertEquals(SUBSTITUTE_GRANT, draw.stage());
        assertEquals(new UpgradePlan(UpgradePlan.Kind.GRANTED, "k", now + 7200000L), draw.draw("myth", new Random()));
        var random = catalog(legacy.replace("ORDERED", "RANDOM"));
        var mixed = preview(random, "myth", "def", "abc");
        assertEquals(SUBSTITUTE_MIXED, mixed.stage());
        assertEquals(3, mixed.choices().size());
        assertEquals(SUBSTITUTE_UPGRADE, preview(random, "myth", "ef", "abck").stage());
    }

    @Test void noChainingAndNoCompensationForBlockedOrInvalidGroups() throws Exception {
        var catalog = catalog(YAML);
        assertEquals(SUBSTITUTE_GRANT, preview(catalog, "myth", "", "abcdefghij").stage());
        assertEquals(NONE, preview(catalog, "myth", "x", "abcdek").stage());
        var draw = preview(catalog, "myth", "x", "abcdefghijk");
        assertEquals(COMPENSATION, draw.stage());
        assertEquals(List.of("say {player}", "say {uuid}"), draw.draw("myth", new Random()).commands());
        var empty = catalog(YAML.replace("cosmetics: [k]", "cosmetics: [invalid]"));
        assertEquals(NONE, preview(empty, "myth", "x", "abcdefghij").stage());
        assertEquals(NONE, preview(empty, "ocean", "", "").stage());
    }

    @Test void rejectsInvalidReferencesDuplicatesDepthAndUnsafeCommands() {
        for (var input : List.of(
                "groups: {g: {cosmetics: [a]}, g: {cosmetics: [b]}}",
                "groups: {g: {cosmetics: [a]}, G: {cosmetics: [b]}}",
                YAML.replace("myth:", "fire:"),
                YAML.replace("dragon, angel", "dragon, bad"),
                YAML.replace("groups: [ice]", "groups: [dragon]"),
                YAML.replace("groups: [ice]", "subseries: [myth]"),
                YAML + "  above: {subseries: [myth]}\n",
                YAML.replace("[ocean]", "[bad]"),
                YAML.replace("[ocean]", "[fire]"),
                YAML.replace("[ocean]", "[myth]").replace("[other]", "[fire]"),
                YAML.replace("ORDERED", "BAD"),
                YAML.replace("targets: [ocean]", "targets: []"),
                YAML.replace("say {uuid}", "execute as @a run fotiacosmetic:fc upgrade random @s fire"),
                YAML.replace("say {uuid}", "/cosmetic upgrade random {player} fire"))) {
            assertThrows(IllegalArgumentException.class, () -> groups(input), input);
        }
    }

    @Test void exampleMatchesTheLoader() throws Exception {
        try (var stream = getClass().getResourceAsStream("/upgrade-groups.yml")) {
            assertNotNull(stream);
            String config = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)
                    .replace("\r\n", "\n");
            assertTrue(groups(config).isEmpty());
            String example = config.substring(config.indexOf("# groups:\n")).replaceAll("(?m)^# ", "");
            assertEquals(5, groups(example).get("myth").cosmetics().size());
        }
    }
}
