package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.WeaponType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MenuStateTest {
    @Test
    void opensWeaponsAsADedicatedViewAndResetsItsPage() {
        MenuState state = MenuState.main("head").withPage(3).openWeapons();

        assertEquals(MenuView.WEAPONS, state.view());
        assertEquals(WeaponType.SWORD, state.weaponType());
        assertEquals(0, state.page());
        assertEquals(0, state.weaponTypePage());
    }

    @Test
    void returnsFromWeaponsToThePreviousMainCategory() {
        MenuState state = MenuState.main("balloon")
                .openWeapons()
                .withWeapon(WeaponType.TRIDENT)
                .backToMain();

        assertEquals(MenuView.MAIN, state.view());
        assertEquals("balloon", state.categoryId());
        assertEquals(0, state.page());
    }

    @Test
    void weaponTypeAndCosmeticPagesRemainIndependent() {
        MenuState state = MenuState.main("head")
                .openWeapons()
                .withWeaponTypePage(1, WeaponType.TRIDENT)
                .withPage(2);

        assertEquals(1, state.weaponTypePage());
        assertEquals(2, state.page());

        MenuState selected = state.withWeapon(WeaponType.SHIELD);
        assertEquals(1, selected.weaponTypePage());
        assertEquals(0, selected.page());
        assertEquals(WeaponType.SHIELD, selected.weaponType());
    }
}
