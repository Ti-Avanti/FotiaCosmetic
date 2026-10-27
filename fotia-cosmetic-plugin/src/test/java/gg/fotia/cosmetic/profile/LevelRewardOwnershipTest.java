package gg.fotia.cosmetic.profile;

import gg.fotia.cosmetic.storage.ProfileData;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LevelRewardOwnershipTest {
    @Test void losingRankingDoesNotRevokePurchasedCosmetic() {
        var profile = new PlayerProfile(new ProfileData(UUID.randomUUID(), Map.of("crown", 0L), Map.of(), Map.of()));
        profile.externalOwnership(Map.of("crown", System.currentTimeMillis() + 60000)); profile.externalOwnership(Map.of());
        assertTrue(profile.owns("crown")); assertEquals(0L, profile.expirationEpochMillis("crown"));
    }
    @Test void externalOwnershipRemainsSeparateThroughSaveAndReload() {
        var profile = new PlayerProfile(ProfileData.empty(UUID.randomUUID())); profile.externalOwnership(Map.of("crown", System.currentTimeMillis() + 60000));
        assertTrue(profile.owns("crown")); assertTrue(profile.data().ownershipExpirations().isEmpty()); assertTrue(profile.snapshot().ownedCosmetics().contains("crown"));
        var loaded = new PlayerProfile(profile.data()); assertTrue(loaded.owns("crown")); loaded.externalOwnership(Map.of()); assertFalse(loaded.owns("crown"));
    }
}
