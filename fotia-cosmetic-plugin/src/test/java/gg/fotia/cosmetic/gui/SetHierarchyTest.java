package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.*;
import gg.fotia.cosmetic.catalog.*;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.sets.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static gg.fotia.cosmetic.gui.SetMenuDataTest.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SetHierarchyTest {
    private final PlayerCosmeticSnapshot player = profile(Set.of("hat"), Map.of());
    private final MenuState root = MenuState.main("sets").withOwnership(OwnershipFilter.ALL);
    private final ContentSnapshot content = content(
            definition("hat", new SlotTarget(CosmeticSlot.HEAD)),
            definition("sword", new WeaponTarget(WeaponType.SWORD)),
            definition("wings", new SlotTarget(CosmeticSlot.BACK)));

    private static CosmeticSetDefinition folder(String id, String... children) {
        return new CosmeticSetDefinition(id, 0, LocalizedText.EMPTY, mock(ItemSpec.class),
                "chest", List.of(), "rare", List.of(children));
    }

    private static CosmeticSetDefinition leaf(String id, String... members) {
        return new CosmeticSetDefinition(id, 0, LocalizedText.EMPTY, mock(ItemSpec.class), "chest", List.of(members));
    }

    SetHierarchyTest() {
        var sets = new CosmeticSetCatalog(List.of(
                folder("myth", "dragons", "cloud"), folder("dragons", "ice", "fire"),
                leaf("fire", "hat", "sword"), leaf("ice", "wings"), leaf("cloud", "hat"),
                folder("winter", "ice"), leaf("flat", "sword")));
        when(content.sets()).thenReturn(sets);
    }

    private MenuState open(MenuState state, String id) {
        return SetMenuData.open(content, player, state, id).orElseThrow();
    }

    private List<String> covers(MenuState state) {
        return SetMenuData.covers(content, player, state).stream().map(CosmeticSetDefinition::id).toList();
    }

    @Test void hidesNestedCoversAtRootAndKeepsConfiguredOrderAtEachLevel() {
        assertEquals(Set.of("myth", "winter", "flat"), Set.copyOf(covers(root)));
        assertTrue(open(root, "flat").setDetail());
        var myth = open(root, "myth");
        assertEquals(List.of("dragons", "cloud"), covers(myth));
        var dragons = open(myth, "dragons");
        assertEquals(List.of("ice", "fire"), covers(dragons));
        assertTrue(CosmeticMenuData.entries(content, player, dragons).isEmpty());
        var fire = open(dragons, "fire");
        assertTrue(fire.setDetail());
        assertEquals(List.of("hat", "sword"), CosmeticMenuData.entries(content, player, fire)
                .stream().map(CosmeticDefinition::id).toList());
        assertEquals(Map.of("owned", "1", "total", "3", "wearing", "0"), SetMenuData.progress(content, player, "myth"));
    }

    @Test void filtersEachBranchAndRestoresTheClickedParentIncludingRarityAndPagination() {
        var original = root.withRarity("rare").withPage(3).withCategoryPage(1);
        var myth = open(original, "myth").withPage(2);
        assertEquals("", myth.filters().rarity());
        var dragons = open(myth, "dragons").withOwnership(OwnershipFilter.UNOWNED).withPage(1);
        assertEquals(List.of("ice"), covers(dragons));
        assertEquals(List.of("fire"), covers(dragons.withOwnership(OwnershipFilter.OWNED)));
        assertTrue(SetMenuData.open(content, player, dragons, "fire").isEmpty());
        var ice = open(dragons, "ice").withOwnership(OwnershipFilter.ALL).withSetFocus("wings");
        assertEquals(dragons, ice.parentSetState());
        assertEquals(myth, ice.parentSetState().parentSetState());
        assertEquals(original, ice.setOverviewState());
        var winter = open(root, "winter");
        assertEquals(winter, open(winter, "ice").parentSetState());
        assertEquals(List.of("myth"), covers(root.withOwnership(OwnershipFilter.OWNED)));
        assertTrue(covers(root.withOwnership(OwnershipFilter.UNOWNED)).contains("myth"));
    }

    @Test void blocksSkippedLevelsAndRollsBackToNearestValidParentAfterReload() {
        assertTrue(SetMenuData.open(content, player, root, "fire").isEmpty());
        assertFalse(SetMenuData.validPath(content, root.withSet("dragons", true).withSet("fire")));
        var myth = open(root, "myth");
        assertTrue(SetMenuData.member(content, "myth", "hat").isEmpty());
        var fire = open(open(myth, "dragons"), "fire");
        assertTrue(SetMenuData.validPath(content, fire));
        var updated = new CosmeticSetCatalog(List.of(folder("myth", "fire"), leaf("fire", "hat")));
        when(content.sets()).thenReturn(updated);
        assertFalse(SetMenuData.validPath(content, fire));
        assertEquals(myth, CosmeticMenuData.normalize(content, fire));
        assertTrue(open(myth, "fire").setDetail());
    }
}
