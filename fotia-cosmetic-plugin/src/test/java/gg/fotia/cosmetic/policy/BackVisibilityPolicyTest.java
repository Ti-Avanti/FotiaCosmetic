package gg.fotia.cosmetic.policy;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.WeaponType;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BackVisibilityPolicyTest {
    @TempDir Path directory;

    @Test
    void readsBooleanAndLegacyBackSettingsAtAllThreeLevels() throws Exception {
        var yaml = new YamlConfiguration();
        for (var slot : CosmeticSlot.values()) {
            if (slot != CosmeticSlot.PARACHUTE) yaml.set("global.slots." + slot.name(), "ACTUAL");
        }
        yaml.set("servers.arena.worlds.lobby.slots.parachute", "HIDDEN");
        for (var type : WeaponType.values()) yaml.set("global.weapons." + type.name(), "VIRTUAL");
        yaml.set("servers.arena.slots.back", false);
        yaml.set("servers.arena.worlds.lobby.slots.back", true);
        var file = directory.resolve("rules.yml").toFile();
        var loader = new DisplayPolicyLoader(file);
        yaml.set("global.slots.BACK", null);
        yaml.save(file);
        assertEquals(RenderMode.VIRTUAL, loader.load().mode("other", "world", CosmeticSlot.BACK));
        for (Object value : List.of(true, false, "ACTUAL", "VIRTUAL", "FOTIAMODEL", "HIDDEN")) {
            yaml.set("global.slots.BACK", value);
            yaml.save(file);
            var policy = loader.load();
            var expected = value.equals(false) || value.equals("HIDDEN") ? RenderMode.HIDDEN : RenderMode.VIRTUAL;
            assertEquals(expected, policy.mode("other", "world", CosmeticSlot.BACK));
            assertEquals(RenderMode.HIDDEN, policy.mode("arena", "world", CosmeticSlot.BACK));
            assertEquals(RenderMode.VIRTUAL, policy.mode("arena", "lobby", CosmeticSlot.BACK));
            assertEquals(RenderMode.VIRTUAL, policy.mode("other", "world", CosmeticSlot.PARACHUTE));
            assertEquals(RenderMode.HIDDEN, policy.mode("arena", "lobby", CosmeticSlot.PARACHUTE));
            assertFalse(policy.mayUseActual(CosmeticSlot.BACK));
            assertTrue(policy.mayUseActual(CosmeticSlot.HEAD));
        }
        yaml.set("global.slots.BACK", "typo");
        yaml.save(file);
        assertThrows(IllegalArgumentException.class, loader::load);
    }
}
