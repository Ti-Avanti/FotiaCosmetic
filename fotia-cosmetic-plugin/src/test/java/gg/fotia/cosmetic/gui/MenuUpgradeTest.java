package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.*;
import gg.fotia.cosmetic.catalog.*;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.*;
import gg.fotia.cosmetic.sets.*;
import java.time.Instant;
import java.util.*;
import org.bukkit.event.inventory.ClickType;
import org.junit.jupiter.api.Test;
import static gg.fotia.cosmetic.gui.SetMenuDataTest.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MenuUpgradeTest {
    private final SlotTarget head = new SlotTarget(CosmeticSlot.HEAD);
    private final CosmeticDefinition normal = upgradable("normal");
    private final CosmeticDefinition upgraded = upgradable("upgraded");
    private final CosmeticDefinition expired = upgradable("expired");
    private final CosmeticDefinition locked = upgradable("locked");
    private final CosmeticDefinition basic = definition("basic", head);
    private final ContentSnapshot c = content(normal, upgraded, expired, locked, basic);
    private final PlayerCosmeticSnapshot profile = new PlayerCosmeticSnapshot(UUID.randomUUID(),
            Set.of("normal", "upgraded", "expired", "basic"), Map.of("expired", Instant.EPOCH),
            Map.of(), Map.of(), Map.of(), ArmorTrimProfile.EMPTY, Set.of("upgraded", "expired", "locked"));
    private final MenuState owned = MenuState.main("head").withOwnership(OwnershipFilter.OWNED);

    MenuUpgradeTest() {
        when(c.menu().categories()).thenReturn(Map.of("head", new MenuConfig.Category("head", 0, "slot:head", null, null)));
        when(c.filterMenu()).thenReturn(new FilterMenuConfig(Map.of(ClickType.LEFT, FilterClickAction.OWNERSHIP),
                null, "hint", 6, true));
    }

    private CosmeticDefinition upgradable(String id) {
        var base = definition(id, head);
        var plus = definition(id, head);
        when(plus.rarity()).thenReturn("legendary");
        when(base.advanced()).thenReturn(plus);
        return base;
    }

    private MenuState click(MenuState state) {
        return InventoryMenuFilters.click(c, state, ClickType.LEFT, profile).orElseThrow();
    }

    @Test void upgradedRequiresCurrentAccessAndUsesAdvancedRarity() {
        var selected = click(owned.withPage(3));
        assertEquals(OwnershipFilter.UPGRADED, selected.ownership());
        assertEquals(0, selected.page());
        assertEquals(List.of(upgraded.advanced()), CosmeticMenuData.entries(c, profile, selected.withRarity("legendary")));
        assertTrue(CosmeticMenuData.entries(c, profile, selected.withRarity("epic")).isEmpty());
        assertEquals(OwnershipFilter.UNOWNED, click(selected).ownership());
        assertEquals(OwnershipFilter.ALL, click(click(selected)).ownership());
        when(c.menu().showUnowned()).thenReturn(false);
        assertEquals(selected, click(owned));
        assertEquals(OwnershipFilter.OWNED, click(selected).ownership());
        assertEquals(List.of(upgraded.advanced()), CosmeticMenuData.entries(c, profile, selected));
    }

    @Test void hintsAreLimitedToEligibleNormalItemsWithAccess() {
        assertTrue(MenuUpgrade.hint(c, profile, normal));
        for (var item : List.of(basic, upgraded, expired, locked, upgraded.advanced()))
            assertFalse(MenuUpgrade.hint(c, profile, item));
        var timed = profile(Set.of("normal"), Map.of("normal", Instant.EPOCH));
        assertFalse(MenuUpgrade.hint(c, timed, normal));
        assertFalse(MenuUpgrade.hint(c, profile(Set.of(), Map.of()), normal));
        when(c.filterMenu()).thenReturn(new FilterMenuConfig(Map.of(), null, "hint", 6, false, false, false));
        assertFalse(MenuUpgrade.hint(c, profile, normal));
        assertEquals(OwnershipFilter.OWNED, CosmeticMenuData.normalize(c, owned.withOwnership(OwnershipFilter.UPGRADED)).ownership());
    }

    @Test void upgradedFiltersEveryNestedCoverAndMemberButDoesNotAffectTrimsOrEffects() {
        var icon = mock(ItemSpec.class);
        var sets = new CosmeticSetCatalog(List.of(
                new CosmeticSetDefinition("parent", 0, LocalizedText.EMPTY, icon, "chest",
                        List.of(), "none", List.of("first", "second")),
                new CosmeticSetDefinition("first", 0, LocalizedText.EMPTY, icon, "chest", List.of("normal", "upgraded")),
                new CosmeticSetDefinition("second", 0, LocalizedText.EMPTY, icon, "chest", List.of("expired", "locked"))));
        when(c.sets()).thenReturn(sets);
        var root = click(owned.withCategory("sets"));
        var parent = SetMenuData.open(c, profile, root, "parent").orElseThrow();
        assertTrue(SetMenuData.open(c, profile, parent, "second").isEmpty());
        var first = SetMenuData.open(c, profile, parent, "first").orElseThrow();
        assertEquals(List.of(upgraded.advanced()), CosmeticMenuData.entries(c, profile, first));
        var trim = root.withTrim(TrimMenuState.patterns(CosmeticSlot.HEAD), 0);
        assertFalse(MenuUpgrade.supportsFilter(c, trim));
        assertEquals(OwnershipFilter.UNOWNED, OwnershipFilter.OWNED.next());
        assertFalse(MenuUpgrade.supportsFilter(c, owned.withSection(MenuView.EFFECTS)));
    }
}
