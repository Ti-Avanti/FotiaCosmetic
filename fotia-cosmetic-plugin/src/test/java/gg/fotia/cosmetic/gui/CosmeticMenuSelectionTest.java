package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.*;
import gg.fotia.cosmetic.catalog.CosmeticCatalog;
import gg.fotia.cosmetic.profile.*;
import gg.fotia.cosmetic.locale.LocaleManager;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CosmeticMenuSelectionTest {
    @Test void setCannotEquipAnOwnedNonMember() {
        var member = SetMenuDataTest.definition("member", new SlotTarget(CosmeticSlot.HEAD));
        var outside = SetMenuDataTest.definition("outside", new SlotTarget(CosmeticSlot.BACK));
        var c = SetMenuDataTest.content(member); var catalog = new CosmeticCatalog(List.of(member, outside)); when(c.catalog()).thenReturn(catalog);
        var p = mock(Player.class); when(p.hasPermission("fotiacosmetic.use")).thenReturn(true);
        UUID id = UUID.randomUUID(); when(p.getUniqueId()).thenReturn(id);
        var profiles = mock(ProfileManager.class); var mutations = mock(ProfileMutationService.class);
        when(profiles.onlineSnapshot(id)).thenReturn(Optional.of(SetMenuDataTest.profile(Set.of("outside"), Map.of())));
        var result = CosmeticMenuSelection.apply(c, profiles, mutations, mock(LegendaryWeaponIntegration.class),
                p, MenuState.main("sets").withSet("mixed"), "outside", false).join();
        assertEquals(OperationStatus.INVALID_REQUEST, result.status()); verifyNoInteractions(mutations);
    }
    @Test void scopedSkinStillChecksLegendaryProviderFromTheMainSetCategory() {
        var member = SetMenuDataTest.definition("skin", WeaponTarget.fromKey("weapon:sword:lava_sword"));
        var c = SetMenuDataTest.content(member); when(c.locales()).thenReturn(mock(LocaleManager.class));
        var p = mock(Player.class); when(p.hasPermission("fotiacosmetic.use")).thenReturn(true);
        UUID id = UUID.randomUUID(); when(p.getUniqueId()).thenReturn(id);
        var profiles = mock(ProfileManager.class); var mutations = mock(ProfileMutationService.class);
        var legendary = mock(LegendaryWeaponIntegration.class);
        when(profiles.onlineSnapshot(id)).thenReturn(Optional.of(SetMenuDataTest.profile(Set.of("skin"), Map.of())));
        var state = MenuState.main("sets").withSet("mixed");
        assertEquals(OperationStatus.CANCELLED, CosmeticMenuSelection.apply(c, profiles, mutations, legendary, p, state, "skin", false).join().status());
        verifyNoInteractions(mutations);
        when(legendary.canSelect(p)).thenReturn(true);
        when(mutations.equip(id, "skin")).thenReturn(CompletableFuture.completedFuture(new CosmeticOperationResult(OperationStatus.SUCCESS, "skin")));
        assertEquals(OperationStatus.SUCCESS, CosmeticMenuSelection.apply(c, profiles, mutations, legendary, p, state, "skin", false).join().status());
        verify(mutations).equip(id, "skin");
        clearInvocations(mutations);
        when(profiles.onlineSnapshot(id)).thenReturn(Optional.of(SetMenuDataTest.profile(Set.of("skin"), Map.of("skin", Instant.now().minusSeconds(1)))));
        assertEquals(OperationStatus.NOT_OWNED, CosmeticMenuSelection.apply(c, profiles, mutations, legendary, p, state, "skin", false).join().status());
        verifyNoInteractions(mutations);
    }
}
