package gg.fotia.cosmetic.profile;

import gg.fotia.cosmetic.api.model.ArmorTrimProfile;
import gg.fotia.cosmetic.api.model.CosmeticSlot;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ArmorTrimOwnershipTest {
    private static final String SENTRY = "minecraft:sentry";
    private static final String TIDE = "minecraft:tide";
    private static final ArmorTrimProfile.Selection GOLD = new ArmorTrimProfile.Selection(SENTRY, "minecraft:gold");
    private static final ArmorTrimProfile.Selection COPPER = new ArmorTrimProfile.Selection(TIDE, "minecraft:copper");

    @Test void expiredRegrantDoesNotReviveOldSelectionsOrTouchOtherPatterns() {
        var initial = ArmorTrimProfile.EMPTY.grant(SENTRY, 200, 100).grant(TIDE, 0, 100)
                .select(CosmeticSlot.HEAD, GOLD).select(CosmeticSlot.CHEST, GOLD).select(CosmeticSlot.FEET, COPPER);
        assertFalse(initial.owns(SENTRY, 200));
        var renewed = initial.grant(SENTRY, 0, 200);
        assertTrue(renewed.owns(SENTRY, 201));
        assertEquals(java.util.Map.of(CosmeticSlot.FEET, COPPER), renewed.selections());
        assertEquals(3, initial.selections().size());
    }

    @Test void extensionPreservesEachSlotAndCannotReplacePermanentGrantWithTemporaryOne() {
        var initial = ArmorTrimProfile.EMPTY.grant(SENTRY, 200, 100).select(CosmeticSlot.HEAD, GOLD);
        var permanent = initial.grant(SENTRY, 0, 110);
        assertEquals(GOLD, permanent.selections().get(CosmeticSlot.HEAD));
        assertSame(permanent, permanent.grant(SENTRY, 300, 115));
        assertTrue(permanent.revoke(SENTRY).selections().isEmpty());
    }
}
