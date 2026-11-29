package gg.fotia.cosmetic.policy;

import gg.fotia.cosmetic.api.model.WeaponType;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeaponMaterialPolicyTest {
    @Test
    void resolvesEachWeaponTypeIndependentlyIncludingExplicitEmptyLists() {
        var global = new PolicyLayer(Map.of(), Map.of(), Map.of(WeaponType.AXE, Set.of(Material.IRON_AXE)));
        var arena = new PolicyLayer(Map.of(), Map.of(), Map.of(WeaponType.SWORD, Set.of(Material.DIAMOND_SWORD)));
        var duel = new PolicyLayer(Map.of(), Map.of(), Map.of(WeaponType.SWORD, Set.of()));
        var policy = new DisplayPolicy(global, Map.of("Arena", new ServerPolicy(arena, Map.of("Duel", duel))));

        assertTrue(policy.weaponMaterials("lobby", "world", WeaponType.SWORD).isEmpty());
        assertEquals(Set.of(Material.DIAMOND_SWORD), policy.weaponMaterials("ARENA", "world", WeaponType.SWORD).orElseThrow());
        assertTrue(policy.weaponMaterials("arena", "DUEL", WeaponType.SWORD).orElseThrow().isEmpty());
        assertEquals(Set.of(Material.IRON_AXE), policy.weaponMaterials("arena", "duel", WeaponType.AXE).orElseThrow());
    }
}
