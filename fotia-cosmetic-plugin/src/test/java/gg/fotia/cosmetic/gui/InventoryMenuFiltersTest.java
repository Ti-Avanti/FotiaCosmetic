package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.*;
import gg.fotia.cosmetic.catalog.*;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.*;
import gg.fotia.cosmetic.rarity.*;
import java.util.*;
import org.bukkit.event.inventory.ClickType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InventoryMenuFiltersTest {
    private ContentSnapshot content(boolean showUnowned) {
        var c = mock(ContentSnapshot.class); var menu = mock(MenuConfig.class);
        when(c.menu()).thenReturn(menu); when(menu.showUnowned()).thenReturn(showUnowned); when(menu.defaultOwnedOnly()).thenReturn(true);
        when(menu.categories()).thenReturn(Map.of("head", new MenuConfig.Category("head", 0, "slot:head", null, null)));
        when(c.filterMenu()).thenReturn(new FilterMenuConfig(Map.of(ClickType.LEFT, FilterClickAction.OWNERSHIP,
                ClickType.RIGHT, FilterClickAction.RARITY, ClickType.SHIFT_LEFT, FilterClickAction.RESET), null, "hint", 6, true));
        var definitions = List.of("none", "epic", "rare", "custom", "legendary").stream()
                .map(id -> new RarityDefinition(id, "rarity." + id, LocalizedText.EMPTY, true)).toList();
        when(c.rarities()).thenReturn(new RarityCatalog(definitions, List.of("legendary", "epic", "rare", "none", "custom")));
        var catalog = new CosmeticCatalog(List.of(cosmetic("epic", true), cosmetic("rare", true),
                cosmetic("none", true), cosmetic("custom", true), cosmetic("legendary", false)));
        when(c.catalog()).thenReturn(catalog);
        return c;
    }

    @Test void twoConditionsCycleIndependentlyWithoutOpeningDraft() {
        var c = content(true); var s = MenuState.main("head").withOwnership(OwnershipFilter.OWNED).withPage(2);
        var rarity = InventoryMenuFilters.click(c, s, ClickType.RIGHT).orElseThrow();
        assertEquals("epic", rarity.filters().rarity()); assertEquals(OwnershipFilter.OWNED, rarity.ownership());
        assertEquals(0, rarity.page()); assertFalse(rarity.filtering());
        var owned = InventoryMenuFilters.click(c, rarity, ClickType.LEFT).orElseThrow();
        assertEquals(OwnershipFilter.UNOWNED, owned.ownership()); assertEquals("epic", owned.filters().rarity());
        assertEquals(OwnershipFilter.ALL, InventoryMenuFilters.click(c, owned, ClickType.LEFT).orElseThrow().ownership());
        assertEquals(List.of("", "epic", "rare", "none", "custom"), InventoryMenuFilters.rarityIds(c, s));
        assertEquals("", InventoryMenuFilters.click(c, s.withRarity("custom"), ClickType.RIGHT).orElseThrow().filters().rarity());
    }

    @Test void resetUsesConfiguredDefaultsAndUnmappedClicksDoNothing() {
        var c = content(true); var s = MenuState.main("head").withOwnership(OwnershipFilter.UNOWNED).withRarity("rare").withPage(2);
        var reset = InventoryMenuFilters.click(c, s, ClickType.SHIFT_LEFT).orElseThrow();
        assertEquals(OwnershipFilter.OWNED, reset.ownership()); assertEquals("", reset.filters().rarity()); assertEquals(0, reset.page());
        when(c.menu().defaultOwnedOnly()).thenReturn(false);
        assertEquals(OwnershipFilter.ALL, InventoryMenuFilters.click(c, s, ClickType.SHIFT_LEFT).orElseThrow().ownership());
        for (var click : List.of(ClickType.DROP, ClickType.CONTROL_DROP, ClickType.NUMBER_KEY, ClickType.SWAP_OFFHAND, ClickType.SHIFT_RIGHT, ClickType.DOUBLE_CLICK))
            assertTrue(InventoryMenuFilters.click(c, s, click).isEmpty());
    }

    @Test void restrictionsAndRemappedControlsAreEnforced() {
        var c = content(false); var s = MenuState.main("head").withOwnership(OwnershipFilter.OWNED);
        assertTrue(InventoryMenuFilters.click(c, s, ClickType.LEFT).isEmpty());
        assertEquals("epic", InventoryMenuFilters.click(c, s, ClickType.RIGHT).orElseThrow().filters().rarity());
        assertTrue(InventoryMenuFilters.click(c, s.legendaryOverviewState(), ClickType.RIGHT).isEmpty());
        when(c.filterMenu()).thenReturn(new FilterMenuConfig(Map.of(ClickType.LEFT, FilterClickAction.RARITY), null, "hint", 6, true));
        assertEquals("epic", InventoryMenuFilters.click(c, s, ClickType.LEFT).orElseThrow().filters().rarity());
        assertTrue(InventoryMenuFilters.click(c, s, ClickType.RIGHT).isEmpty());
    }

    private CosmeticDefinition cosmetic(String rarity, boolean obtainable) {
        var d = mock(CosmeticDefinition.class); when(d.id()).thenReturn(rarity); when(d.rarity()).thenReturn(rarity);
        when(d.target()).thenReturn(new SlotTarget(CosmeticSlot.HEAD)); when(d.obtainable()).thenReturn(obtainable);
        return d;
    }
}
