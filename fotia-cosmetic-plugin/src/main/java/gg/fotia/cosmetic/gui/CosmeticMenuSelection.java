package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.*;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.profile.ProfileManager;
import gg.fotia.cosmetic.profile.ProfileMutationService;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import org.bukkit.entity.Player;

/** 菜单入口统一校验；套装以成员真实目标执行，持久化仍经过原有变更队列。 */
final class CosmeticMenuSelection {
    private CosmeticMenuSelection() { }
    static CompletableFuture<CosmeticOperationResult> apply(ContentSnapshot c, ProfileManager profiles,
            ProfileMutationService mutations, LegendaryWeaponIntegration legendary,
            Player player, MenuState state, String id, boolean remove) {
        if (!player.hasPermission("fotiacosmetic.use")) return fail(OperationStatus.INVALID_REQUEST, id);
        var profile = profiles.onlineSnapshot(player.getUniqueId());
        if (profile.isEmpty()) return fail(OperationStatus.NOT_READY, id);
        var definition = remove ? java.util.Optional.<gg.fotia.cosmetic.catalog.CosmeticDefinition>empty()
                : c.catalog().find(id).map(d -> gg.fotia.cosmetic.catalog.CosmeticDefinition.appearance(d, profile.get()));
        if (!remove && definition.isEmpty()) return fail(OperationStatus.COSMETIC_NOT_FOUND, id);
        if (!remove && !definition.get().obtainable()) return fail(OperationStatus.COSMETIC_UNAVAILABLE, id);
        CosmeticTarget target = state.target(c);
        if (state.sets()) {
            String memberId = remove ? state.set().focused() : id;
            var member = SetMenuData.member(c, state.set().id(), memberId);
            if (!state.setDetail() || !SetMenuData.validPath(c, state) || member.isEmpty())
                return fail(OperationStatus.INVALID_REQUEST, id);
            target = member.get().target();
            if (remove && !Objects.equals(memberId, CosmeticMenuData.selected(profile.get(), target)))
                return fail(OperationStatus.NOT_SELECTED, memberId);
        }
        if (target == null) return fail(OperationStatus.INVALID_REQUEST, id);
        if (target instanceof WeaponTarget weapon && weapon.itemScoped() && !legendary.canSelect(player)) {
            c.locales().send(player, "gui.legendary-locked");
            return fail(OperationStatus.CANCELLED, id);
        }
        if (CosmeticMenuData.hidden(c, player, target)) return fail(OperationStatus.CANCELLED, id);
        if (remove) return target instanceof SlotTarget slot ? mutations.unequip(player.getUniqueId(), slot.slot())
                : mutations.clearWeaponSelection(player.getUniqueId(), (WeaponTarget) target);
        if (!definition.get().target().equals(target)) return fail(OperationStatus.TARGET_MISMATCH, id);
        if (!SetMenuData.owned(profile.get(), id)) return fail(OperationStatus.NOT_OWNED, id);
        return mutations.equip(player.getUniqueId(), id);
    }
    private static CompletableFuture<CosmeticOperationResult> fail(OperationStatus status, String id) {
        return CompletableFuture.completedFuture(new CosmeticOperationResult(status, id));
    }
}
