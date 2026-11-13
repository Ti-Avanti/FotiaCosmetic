package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.*;
import gg.fotia.cosmetic.catalog.*;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.*;
import gg.fotia.cosmetic.sets.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SetMenuDataTest {
    static CosmeticDefinition definition(String id, CosmeticTarget target) {
        var d = mock(CosmeticDefinition.class);
        when(d.id()).thenReturn(id); when(d.target()).thenReturn(target); when(d.obtainable()).thenReturn(true);
        return d;
    }
    static ContentSnapshot content(CosmeticDefinition... members) {
        var c = mock(ContentSnapshot.class); var menu = mock(MenuConfig.class);
        when(menu.showUnowned()).thenReturn(true);
        when(c.menu()).thenReturn(menu);
        when(c.setMenu()).thenReturn(new SetMenuConfig(true, 0, null, null, null, menu, menu));
        var catalog = new CosmeticCatalog(List.of(members));
        when(c.catalog()).thenReturn(catalog);
        var sets = new CosmeticSetCatalog(List.of(new CosmeticSetDefinition("mixed", 0,
                LocalizedText.EMPTY, mock(ItemSpec.class), "chest", Arrays.stream(members).map(CosmeticDefinition::id).toList())));
        when(c.sets()).thenReturn(sets);
        return c;
    }
    static PlayerCosmeticSnapshot profile(Set<String> owned, Map<String, Instant> expires) {
        return new PlayerCosmeticSnapshot(UUID.randomUUID(), owned, expires, Map.of(), Map.of());
    }
    @Test void mixedTargetsKeepConfigurationOrderAndFilterEachMember() {
        var sword = definition("sword", new WeaponTarget(WeaponType.SWORD));
        var hat = definition("hat", new SlotTarget(CosmeticSlot.HEAD));
        var hidden = definition("unlisted", new SlotTarget(CosmeticSlot.BACK)); when(hidden.obtainable()).thenReturn(false);
        var c = content(sword, hat, hidden);
        var p = profile(Set.of("hat"), Map.of());
        var state = MenuState.main("sets").withOwnership(OwnershipFilter.OWNED);
        assertEquals(1, SetMenuData.covers(c, p, state).size());
        assertEquals(List.of(hat), CosmeticMenuData.entries(c, p, state.withSet("mixed")));
        assertEquals(List.of(sword, hat), CosmeticMenuData.entries(c, p, state.withSet("mixed").withOwnership(OwnershipFilter.ALL)));
        assertEquals(List.of(sword), CosmeticMenuData.entries(c, p, state.withSet("mixed").withOwnership(OwnershipFilter.UNOWNED)));
        assertEquals("2", SetMenuData.progress(c, p, "mixed").get("total"));
    }
    @Test void staleSnapshotCannotTreatExpiredMemberAsOwned() {
        var c = content(definition("hat", new SlotTarget(CosmeticSlot.HEAD)));
        var p = profile(Set.of("hat"), Map.of("hat", Instant.now().minusSeconds(1)));
        var state = MenuState.main("sets").withOwnership(OwnershipFilter.OWNED);
        assertFalse(SetMenuData.owned(p, "hat"));
        assertTrue(SetMenuData.covers(c, p, state).isEmpty());
        assertEquals(1, SetMenuData.covers(c, p, state.withOwnership(OwnershipFilter.UNOWNED)).size());
    }
    @Test void expiryRefreshAdvancesEvenIfPublishedSnapshotHasNotChanged() {
        long now = 1_000_000;
        var p = profile(Set.of("expired", "soon", "later"), Map.of("expired", Instant.ofEpochMilli(now - 1),
                "soon", Instant.ofEpochMilli(now + 1000), "later", Instant.ofEpochMilli(now + 5000)));
        assertEquals(now + 1000, SetMenuData.nextExpiration(p, now));
        assertEquals(now + 5000, SetMenuData.nextExpiration(p, now + 1000));
        assertEquals(Long.MAX_VALUE, SetMenuData.nextExpiration(p, now + 5000));
    }
    @Test void returningFromFilteredDetailRestoresCoverPageAndFilter() {
        var list = MenuState.main("sets").withOwnership(OwnershipFilter.OWNED).withPage(3).withCategoryPage(1);
        var detail = list.withSet("mixed").withPage(2).withOwnership(OwnershipFilter.UNOWNED).withPage(1).withSetFocus("hat");
        var back = detail.setOverviewState();
        assertTrue(back.setOverview()); assertEquals(3, back.page()); assertEquals(1, back.weaponTypePage());
        assertEquals(OwnershipFilter.OWNED, back.ownership());
        assertTrue(detail.withCategory("head").set().id().isEmpty());
    }
    @Test void focusedTargetComesFromMembershipAndSupportsScopedWeapons() {
        var target = WeaponTarget.fromKey("weapon:sword:lava_sword");
        var c = content(definition("skin", target));
        var state = MenuState.main("sets").withSet("mixed");
        assertNull(state.target(c));
        assertEquals(target, state.withSetFocus("skin").target(c));
        assertNull(state.withSetFocus("forged").target(c));
    }
}
