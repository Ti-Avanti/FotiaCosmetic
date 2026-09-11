package gg.fotia.cosmetic.command;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.api.model.WeaponType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandCosmeticTargetTest {
    @Test
    void parsesSlotCategoryBeforeTheCosmeticId() {
        CommandCosmeticTarget target = CommandCosmeticTarget.parse("slot", "back");

        assertEquals(new SlotTarget(CosmeticSlot.BACK), target.target());
        assertEquals("slot:back", target.externalForm());
    }

    @Test
    void parsesWeaponCategoryBeforeTheSkinId() {
        CommandCosmeticTarget target = CommandCosmeticTarget.parse("weapon", "trident");

        assertEquals(new WeaponTarget(WeaponType.TRIDENT), target.target());
        assertEquals("weapon:trident", target.externalForm());
    }

    @Test
    void rejectsCosmeticsWhoseRealTargetDoesNotMatchTheDeclaredCategory() {
        CommandCosmeticTarget target = CommandCosmeticTarget.parse("weapon", "shield");

        assertTrue(target.matches(new WeaponTarget(WeaponType.SHIELD)));
        assertFalse(target.matches(new SlotTarget(CosmeticSlot.OFF_HAND)));
    }

    @Test
    void rejectsUnknownTopLevelCategories() {
        assertThrows(
                IllegalArgumentException.class,
                () -> CommandCosmeticTarget.parse("cosmetic", "back")
        );
    }
}
