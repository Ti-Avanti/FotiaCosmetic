package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.*;
import gg.fotia.cosmetic.catalog.CosmeticCatalog;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.LegendaryMenuConfig;
import gg.fotia.cosmetic.gui.config.MenuConfig;
import gg.fotia.cosmetic.gui.config.WeaponMenuConfig;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CosmeticMenuDataTest {
    @Test
    void initialFilterUsesEachMenuConfigurationWithoutHidingLegendarySkins() {
        var content = mock(ContentSnapshot.class);
        var menu = mock(MenuConfig.class);
        var weapons = mock(WeaponMenuConfig.class);
        when(content.menu()).thenReturn(menu);
        when(content.weaponMenu()).thenReturn(weapons);
        when(menu.categories()).thenReturn(Map.of("head", new MenuConfig.Category("head", 0, "slot:head", null, null)));
        when(menu.defaultOwnedOnly()).thenReturn(true);
        when(weapons.defaultOwnedOnly()).thenReturn(true);

        assertEquals(OwnershipFilter.OWNED, CosmeticMenuData.initial(content, MenuView.MAIN).ownership());
        assertEquals(OwnershipFilter.OWNED, CosmeticMenuData.initial(content, MenuView.WEAPONS).ownership());
        assertEquals(OwnershipFilter.ALL, CosmeticMenuData.initial(content, MenuView.LEGENDARY).ownership());
        when(menu.defaultOwnedOnly()).thenReturn(false);
        when(weapons.defaultOwnedOnly()).thenReturn(false);
        assertEquals(OwnershipFilter.ALL, CosmeticMenuData.initial(content, MenuView.MAIN).ownership());
        assertEquals(OwnershipFilter.ALL, CosmeticMenuData.initial(content, MenuView.WEAPONS).ownership());
    }

    @Test
    void choosingUnownedOrAllIsNotResetByTheDefaultFilter() {
        var content = mock(ContentSnapshot.class);
        var menu = mock(MenuConfig.class);
        var catalog = mock(CosmeticCatalog.class);
        when(content.menu()).thenReturn(menu);
        when(content.catalog()).thenReturn(catalog);
        when(menu.categories()).thenReturn(Map.of("head", new MenuConfig.Category("head", 0, "slot:head", null, null)));
        when(menu.showUnowned()).thenReturn(true);
        when(menu.defaultOwnedOnly()).thenReturn(true);
        var target = new SlotTarget(CosmeticSlot.HEAD);
        var owned = definition("owned", target);
        var locked = definition("locked", target);
        var unavailable = definition("unavailable", target);
        when(unavailable.obtainable()).thenReturn(false);
        when(catalog.forTarget(target)).thenReturn(List.of(owned, locked, unavailable));
        var profile = new PlayerCosmeticSnapshot(UUID.randomUUID(), Set.of("owned"), Map.of(), Map.of(), Map.of());

        var initial = CosmeticMenuData.normalize(content, null);
        assertEquals(List.of(owned), CosmeticMenuData.entries(content, profile, initial));
        var unowned = CosmeticMenuData.normalize(content, initial.withOwnership(OwnershipFilter.UNOWNED).withPage(2));
        assertEquals(OwnershipFilter.UNOWNED, unowned.ownership());
        assertEquals(List.of(locked), CosmeticMenuData.entries(content, profile, unowned));
        var all = CosmeticMenuData.normalize(content, unowned.withOwnership(OwnershipFilter.ALL));
        assertEquals(0, all.page());
        assertEquals(List.of(owned, locked), CosmeticMenuData.entries(content, profile, all));
        assertEquals(Set.of("owned"), profile.ownedCosmetics());

        when(menu.showUnowned()).thenReturn(false);
        assertEquals(OwnershipFilter.OWNED, CosmeticMenuData.normalize(content, all).ownership());
    }

    @Test
    void ordinaryVisibilitySettingDoesNotHideLegendarySkinsOrGrantOwnership() {
        var content = mock(ContentSnapshot.class);
        var menu = mock(MenuConfig.class);
        var weapons = mock(WeaponMenuConfig.class);
        var catalog = mock(CosmeticCatalog.class);
        when(content.menu()).thenReturn(menu);
        when(content.weaponMenu()).thenReturn(weapons);
        when(content.catalog()).thenReturn(catalog);
        var legendaryTarget = WeaponTarget.fromKey("weapon:sword:lava_sword");
        when(content.legendaryMenu()).thenReturn(new LegendaryMenuConfig(Map.of("lava_sword",
                new LegendaryMenuConfig.Entry("lava_sword", legendaryTarget, null, false, null, null))));
        var ordinaryTarget = new WeaponTarget(WeaponType.SWORD);
        var ordinary = definition("ordinary", ordinaryTarget);
        var owned = definition("owned", legendaryTarget);
        var locked = definition("locked", legendaryTarget);
        when(catalog.forTarget(ordinaryTarget)).thenReturn(List.of(ordinary));
        when(catalog.forTarget(legendaryTarget)).thenReturn(List.of(owned, locked));
        var profile = new PlayerCosmeticSnapshot(UUID.randomUUID(), Set.of("owned"), Map.of(), Map.of(), Map.of());

        assertTrue(CosmeticMenuData.entries(content, profile, MenuState.main("head").openWeapons()).isEmpty());
        assertEquals(List.of(owned, locked), CosmeticMenuData.entries(content, profile, MenuState.main("head").withLegendary("lava_sword")));
        when(weapons.showUnowned()).thenReturn(true);
        assertEquals(List.of(ordinary), CosmeticMenuData.entries(content, profile, MenuState.main("head").openWeapons()));
        assertEquals(Set.of("owned"), profile.ownedCosmetics());
    }

    @Test
    void legendaryOverviewKeepsItsPageAndDoesNotAutoSelectTheFirstWeapon() {
        var content = mock(ContentSnapshot.class);
        var target = WeaponTarget.fromKey("weapon:sword:lava_sword");
        when(content.legendaryMenu()).thenReturn(new LegendaryMenuConfig(Map.of("lava_sword",
                new LegendaryMenuConfig.Entry("lava_sword", target, null, false, null, null))));
        var state = MenuState.main("head").legendaryOverviewState().withPage(2);

        assertEquals(state, CosmeticMenuData.normalize(content, state));
        assertNull(state.target(content));
        assertTrue(CosmeticMenuData.normalize(content, state.withLegendary("removed_weapon")).legendaryOverview());
        assertEquals(target, state.withLegendary("lava_sword").target(content));
        assertTrue(state.withLegendary("lava_sword").legendaryOverviewState().legendaryOverview());
    }

    private CosmeticDefinition definition(String id, CosmeticTarget target) {
        var definition = mock(CosmeticDefinition.class);
        when(definition.id()).thenReturn(id);
        when(definition.target()).thenReturn(target);
        when(definition.obtainable()).thenReturn(true);
        return definition;
    }
}
