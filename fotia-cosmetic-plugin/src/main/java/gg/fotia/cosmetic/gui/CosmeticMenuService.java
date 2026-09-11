package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.CosmeticOperationResult;
import gg.fotia.cosmetic.api.model.CosmeticTarget;
import gg.fotia.cosmetic.api.model.OperationStatus;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.MenuConfig;
import gg.fotia.cosmetic.profile.ProfileManager;
import gg.fotia.cosmetic.profile.ProfileMutationService;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

public final class CosmeticMenuService {
    private final Plugin plugin;
    private final Supplier<ContentSnapshot> content;
    private final ProfileManager profiles;
    private final ProfileMutationService mutations;
    private final CosmeticMenuRenderer renderer;

    public CosmeticMenuService(
            Plugin plugin,
            Supplier<ContentSnapshot> content,
            ProfileManager profiles,
            ProfileMutationService mutations
    ) {
        this.plugin = plugin;
        this.content = content;
        this.profiles = profiles;
        this.mutations = mutations;
        this.renderer = new CosmeticMenuRenderer(content);
    }

    public void open(Player player) {
        MenuConfig menu = content.get().menu();
        open(player, MenuState.main(menu.categories().keySet().iterator().next()));
    }

    public void open(Player player, MenuState requestedState) {
        if (!profiles.ready()) {
            content.get().locales().send(player, "general.not-ready");
            return;
        }
        Optional<PlayerCosmeticSnapshot> profile = profiles.onlineSnapshot(player.getUniqueId());
        if (profile.isEmpty()) {
            content.get().locales().send(player, "gui.loading");
            return;
        }

        ContentSnapshot snapshot = content.get();
        MenuState state = normalizeState(snapshot.menu(), requestedState);
        Inventory inventory = renderer.render(player, snapshot, state, profile.get());
        player.openInventory(inventory);
    }

    public void handle(Player player, CosmeticMenuHolder holder, MenuAction action) {
        if (!holder.playerId().equals(player.getUniqueId())) {
            return;
        }
        MenuState state = holder.state();
        if (action instanceof MenuAction.SelectCategory selectCategory) {
            open(player, state.withCategory(selectCategory.categoryId()));
        } else if (action instanceof MenuAction.SelectWeapon selectWeapon) {
            open(player, state.withWeapon(selectWeapon.weaponType()));
        } else if (action instanceof MenuAction.OpenWeapons) {
            open(player, state.openWeapons());
        } else if (action instanceof MenuAction.BackToMain) {
            open(player, state.backToMain());
        } else if (action instanceof MenuAction.PreviousWeaponTypePage) {
            open(player, state.withWeaponTypePage(state.weaponTypePage() - 1, state.weaponType()));
        } else if (action instanceof MenuAction.NextWeaponTypePage) {
            open(player, state.withWeaponTypePage(state.weaponTypePage() + 1, state.weaponType()));
        } else if (action instanceof MenuAction.PreviousPage) {
            open(player, state.withPage(state.page() - 1));
        } else if (action instanceof MenuAction.NextPage) {
            open(player, state.withPage(state.page() + 1));
        } else if (action instanceof MenuAction.SelectCosmetic selectCosmetic) {
            select(player, state, selectCosmetic.cosmeticId());
        } else if (action instanceof MenuAction.Unequip) {
            unequip(player, state);
        } else if (action instanceof MenuAction.Close) {
            player.closeInventory();
        }
    }

    private void select(Player player, MenuState state, String cosmeticId) {
        ContentSnapshot snapshot = content.get();
        Optional<PlayerCosmeticSnapshot> profile = profiles.onlineSnapshot(player.getUniqueId());
        Optional<CosmeticDefinition> definition = snapshot.catalog().find(cosmeticId);
        if (profile.isEmpty() || definition.isEmpty()) {
            snapshot.locales().send(player, "general.not-ready");
            return;
        }
        if (!profile.get().ownedCosmetics().contains(cosmeticId)) {
            snapshot.locales().send(player, "feedback.locked");
            return;
        }
        if (mode(player, definition.get().target()) == RenderMode.HIDDEN) {
            snapshot.locales().send(player, "feedback.hidden");
            return;
        }
        complete(player, state, mutations.equip(player.getUniqueId(), cosmeticId), true);
    }

    private void unequip(Player player, MenuState state) {
        CosmeticTarget target = state.target(content.get().menu());
        if (target instanceof SlotTarget slotTarget) {
            complete(player, state, mutations.unequip(player.getUniqueId(), slotTarget.slot()), false);
        } else {
            complete(
                    player,
                    state,
                    mutations.clearWeaponSkin(player.getUniqueId(), ((WeaponTarget) target).weaponType()),
                    false
            );
        }
    }

    private void complete(
            Player player,
            MenuState state,
            java.util.concurrent.CompletableFuture<CosmeticOperationResult> future,
            boolean equipping
    ) {
        future.whenComplete((result, throwable) -> {
            if (!plugin.isEnabled()) {
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline()) {
                    return;
                }
                if (throwable != null) {
                    content.get().locales().send(
                            player,
                            "general.operation-failed",
                            Map.of("reason", rootMessage(throwable))
                    );
                    return;
                }
                sendResult(player, result, equipping, state);
                if (result.successful() || result.status() == OperationStatus.ALREADY_SELECTED) {
                    open(player, state);
                }
            });
        });
    }

    private void sendResult(Player player, CosmeticOperationResult result, boolean equipping, MenuState state) {
        switch (result.status()) {
            case SUCCESS, ALREADY_SELECTED -> content.get().locales().send(
                    player,
                    equipping ? "feedback.equipped" : "feedback.unequipped",
                    Map.of(
                            equipping ? "cosmetic" : "target",
                            equipping ? result.cosmeticId() : state.target(content.get().menu()).key()
                    )
            );
            case NOT_OWNED -> content.get().locales().send(player, "feedback.locked");
            case NOT_READY -> content.get().locales().send(player, "general.not-ready");
            case STORAGE_ERROR -> { }
            default -> content.get().locales().send(
                    player,
                    "general.operation-failed",
                    Map.of("reason", result.status().name())
            );
        }
    }

    private RenderMode mode(Player player, CosmeticTarget target) {
        ContentSnapshot snapshot = content.get();
        if (target instanceof SlotTarget slotTarget) {
            return snapshot.displayPolicy().mode(
                    snapshot.settings().serverId(),
                    player.getWorld().getName(),
                    slotTarget.slot()
            );
        }
        return snapshot.displayPolicy().weaponMode(
                snapshot.settings().serverId(),
                player.getWorld().getName(),
                ((WeaponTarget) target).weaponType()
        );
    }

    private MenuState normalizeState(MenuConfig menu, MenuState requested) {
        String firstCategory = menu.categories().keySet().iterator().next();
        if (requested == null) {
            return MenuState.main(firstCategory);
        }
        String category = menu.categories().containsKey(requested.categoryId())
                ? requested.categoryId()
                : firstCategory;
        return new MenuState(
                requested.view(),
                category,
                requested.weaponType(),
                requested.page(),
                requested.weaponTypePage()
        );
    }

    private String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }
}
