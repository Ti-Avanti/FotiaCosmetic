package gg.fotia.cosmetic.weapon;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.profile.ProfileManager;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TridentSkinManagerPickupTest {
    @Test
    void appliesTheWeaponManagersOwnershipDecisionBeforePickup() {
        UUID playerId = UUID.randomUUID();
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(playerId);

        ItemStack thrownVisual = mock(ItemStack.class);
        ItemStack pickupVisual = mock(ItemStack.class);
        when(pickupVisual.clone()).thenReturn(pickupVisual);

        Trident trident = mock(Trident.class);
        when(trident.getItem()).thenReturn(thrownVisual);
        when(trident.getUniqueId()).thenReturn(UUID.randomUUID());
        Item pickupItem = mock(Item.class);
        PlayerPickupArrowEvent event = mock(PlayerPickupArrowEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getArrow()).thenReturn(trident);
        when(event.getItem()).thenReturn(pickupItem);

        PlayerCosmeticSnapshot profile = mock(PlayerCosmeticSnapshot.class);
        ProfileManager profiles = mock(ProfileManager.class);
        when(profiles.onlineSnapshot(playerId)).thenReturn(Optional.of(profile));

        ContentSnapshot content = mock(ContentSnapshot.class);
        WeaponManager weapons = mock(WeaponManager.class);
        when(weapons.normalizePickup(player, Optional.of(profile), content, thrownVisual))
                .thenReturn(pickupVisual);

        VirtualProjectileCodec codec = mock(VirtualProjectileCodec.class);

        TridentSkinManager manager = new TridentSkinManager(() -> content, profiles, weapons, codec);

        manager.onArrowPickup(event);

        verify(trident).setItem(same(pickupVisual));
        verify(pickupItem).setItemStack(same(pickupVisual));
    }
}
