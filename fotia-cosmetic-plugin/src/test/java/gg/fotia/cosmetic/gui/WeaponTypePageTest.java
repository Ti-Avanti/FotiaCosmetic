package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.WeaponType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WeaponTypePageTest {
    private static final List<WeaponType> TYPES = List.of(WeaponType.values());

    @Test
    void secondPageShowsRemainingTypesAndSelectsItsFirstVisibleType() {
        WeaponTypePage page = WeaponTypePage.resolve(TYPES, 7, 1, WeaponType.SWORD);

        assertEquals(1, page.index());
        assertEquals(2, page.count());
        assertEquals(List.of(WeaponType.TRIDENT, WeaponType.SHIELD, WeaponType.CHESTPLATE, WeaponType.LANTERN), page.visibleTypes());
        assertEquals(WeaponType.TRIDENT, page.selectedType());
    }

    @Test
    void currentSelectionIsKeptWhenItIsVisibleOnTheRequestedPage() {
        WeaponTypePage page = WeaponTypePage.resolve(TYPES, 7, 0, WeaponType.BOW);

        assertEquals(List.of(
                WeaponType.SWORD,
                WeaponType.BOW,
                WeaponType.AXE,
                WeaponType.PICKAXE,
                WeaponType.CROSSBOW,
                WeaponType.MACE,
                WeaponType.SPEAR
        ), page.visibleTypes());
        assertEquals(WeaponType.BOW, page.selectedType());
    }
}
