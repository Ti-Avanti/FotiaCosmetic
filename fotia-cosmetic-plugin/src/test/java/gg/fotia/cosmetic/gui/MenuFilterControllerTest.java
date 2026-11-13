package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.*;
import gg.fotia.cosmetic.catalog.*;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.MenuConfig;
import gg.fotia.cosmetic.rarity.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MenuFilterControllerTest {
    private ContentSnapshot content(boolean showUnowned) {
        var content = mock(ContentSnapshot.class); var menu = mock(MenuConfig.class);
        when(content.menu()).thenReturn(menu); when(menu.showUnowned()).thenReturn(showUnowned); when(menu.defaultOwnedOnly()).thenReturn(true);
        when(menu.categories()).thenReturn(Map.of("head", new MenuConfig.Category("head", 0, "slot:head", null, null)));
        var rarities = new RarityCatalog(List.of(
                new RarityDefinition("none", "rarity.none", LocalizedText.EMPTY, false),
                new RarityDefinition("epic", "rarity.epic", LocalizedText.EMPTY, true)), List.of("epic", "none"));
        when(content.rarities()).thenReturn(rarities);
        return content;
    }
    private MenuState change(ContentSnapshot c, MenuState s, String op, String id) {
        return MenuFilterController.change(c, s, op, id, 6).orElseThrow();
    }
    @Test void draftDoesNotAffectResultsUntilAppliedAndCancelRestoresPage() {
        var c = content(true); var original = MenuState.main("head").withOwnership(OwnershipFilter.OWNED).withPage(3);
        var draft = change(c, original, "open", "");
        draft = change(c, draft, "ownership", "UNOWNED"); draft = change(c, draft, "rarity", "epic");
        assertEquals(OwnershipFilter.OWNED, draft.ownership()); assertEquals("", draft.filters().rarity());
        assertEquals(original, change(c, draft, "cancel", ""));
        var applied = change(c, draft, "apply", "");
        assertFalse(applied.filtering()); assertEquals(0, applied.page());
        assertEquals(OwnershipFilter.UNOWNED, applied.ownership()); assertEquals("epic", applied.filters().rarity());
    }
    @Test void configRestrictionIsRecheckedAndInvalidValuesAreRejected() {
        var c = content(true); var draft = change(c, MenuState.main("head"), "open", "");
        assertTrue(MenuFilterController.change(c, draft, "rarity", "missing", 6).isEmpty());
        assertTrue(MenuFilterController.change(c, draft, "ownership", "admin", 6).isEmpty());
        when(c.menu().showUnowned()).thenReturn(false);
        assertTrue(MenuFilterController.change(c, draft, "ownership", "ALL", 6).isEmpty());
        assertEquals(OwnershipFilter.OWNED, change(c, draft, "apply", "").ownership());
        assertTrue(MenuFilterController.change(c, MenuState.main("head").legendaryOverviewState(), "open", "", 6).isEmpty());
    }
    @Test void resetIsAlsoADraftAndSetReturnRestoresCoverRarity() {
        var c = content(true); var s = MenuState.main("head").withOwnership(OwnershipFilter.UNOWNED).withRarity("epic").withPage(2);
        var reset = change(c, change(c, s, "open", ""), "reset", "");
        assertEquals(s, change(c, reset, "cancel", ""));
        var applied = change(c, reset, "apply", "");
        assertEquals(OwnershipFilter.OWNED, applied.ownership()); assertEquals("", applied.filters().rarity());
        var overview = s.withCategory("sets").withPage(2);
        var detail = overview.withSet("mixed");
        assertEquals("", detail.filters().rarity());
        assertEquals(overview, detail.withRarity("none").setOverviewState());
    }
    @Test void rarityAndOwnershipIntersectAndExpiredOwnershipCannotPass() {
        var c = content(true); var owned = cosmetic("owned", "epic"); var locked = cosmetic("locked", "epic");
        var ordinary = cosmetic("ordinary", "none"); var expired = cosmetic("expired", "epic");
        var catalog = new CosmeticCatalog(List.of(owned, locked, ordinary, expired)); when(c.catalog()).thenReturn(catalog);
        var profile = new PlayerCosmeticSnapshot(UUID.randomUUID(), Set.of("owned", "ordinary", "expired"),
                Map.of("expired", Instant.now().minusSeconds(1)), Map.of(), Map.of());
        var s = MenuState.main("head").withOwnership(OwnershipFilter.OWNED).withRarity("epic");
        assertEquals(List.of(owned), CosmeticMenuData.entries(c, profile, s));
        assertEquals(List.of(expired, locked), CosmeticMenuData.entries(c, profile, s.withOwnership(OwnershipFilter.UNOWNED)));
        assertEquals(List.of(expired, locked, owned, ordinary), CosmeticMenuData.entries(c, profile, s.withOwnership(OwnershipFilter.ALL).withRarity("")));
    }
    @Test void allCopyOperationsRetainRarityAndRemovedRarityRecovers() {
        var c = content(true); var s = MenuState.main("head").withRarity("epic");
        assertEquals("epic", s.withCategory("chest").withPage(3).withWeapon(WeaponType.AXE).withCategoryPage(2).filters().rarity());
        assertEquals("", MenuFilterController.normalize(c, s.withRarity("deleted"), 6).filters().rarity());
    }
    private CosmeticDefinition cosmetic(String id, String rarity) {
        var d = mock(CosmeticDefinition.class); when(d.id()).thenReturn(id); when(d.rarity()).thenReturn(rarity);
        when(d.target()).thenReturn(new SlotTarget(CosmeticSlot.HEAD)); when(d.category()).thenReturn("head"); when(d.obtainable()).thenReturn(true);
        return d;
    }
}
