package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.CosmeticOperationResult;
import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.CosmeticTarget;
import gg.fotia.cosmetic.api.model.OperationStatus;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.MenuConfig;
import gg.fotia.cosmetic.gui.config.MenuItemTemplate;
import gg.fotia.cosmetic.profile.ProfileManager;
import gg.fotia.cosmetic.profile.ProfileMutationService;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

public final class CosmeticMenuService {
    private final Plugin plugin;
    private final Supplier<ContentSnapshot> content;
    private final ProfileManager profiles;
    private final ProfileMutationService mutations;
    private final MenuItemFactory items;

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
        this.items = new MenuItemFactory(content);
    }

    public void open(Player player) {
        MenuConfig menu = content.get().menu();
        String firstCategory = menu.categories().keySet().iterator().next();
        open(player, new MenuState(firstCategory, WeaponType.SWORD, 0));
    }

    public void open(Player player, MenuState requestedState) {
        if (!profiles.ready()) {
            content.get().locales().send(player, "general.not-ready");
            return;
        }
        Optional<PlayerCosmeticSnapshot> optionalProfile = profiles.onlineSnapshot(player.getUniqueId());
        if (optionalProfile.isEmpty()) {
            content.get().locales().send(player, "gui.loading");
            return;
        }

        ContentSnapshot snapshot = content.get();
        MenuConfig menu = snapshot.menu();
        MenuState state = normalizeState(menu, requestedState);
        CosmeticTarget target = state.target(menu);
        PlayerCosmeticSnapshot profile = optionalProfile.get();
        List<CosmeticDefinition> definitions = snapshot.catalog().forTarget(target).stream()
                .filter(definition -> profile.ownedCosmetics().contains(definition.id()))
                .toList();
        int pageSize = menu.contentSlots().size();
        int pages = Math.max(1, (definitions.size() + pageSize - 1) / pageSize);
        int page = Math.min(state.page(), pages - 1);
        state = state.withPage(page);

        Component title = snapshot.locales().component(
                player.getLocale(),
                menu.titleKey(),
                Map.of("page", Integer.toString(page + 1), "pages", Integer.toString(pages)),
                Map.of()
        );
        CosmeticMenuHolder holder = new CosmeticMenuHolder(player.getUniqueId(), state);
        Inventory inventory = Bukkit.createInventory(holder, menu.size(), title);
        holder.inventory(inventory);

        fill(inventory, player, menu);
        renderCategories(inventory, holder, player, menu, state);
        if (state.weapons(menu)) {
            renderWeaponTabs(inventory, holder, player, menu, state);
        }
        renderCosmetics(
                inventory,
                holder,
                player,
                state,
                definitions,
                profile,
                page,
                pageSize
        );
        renderControls(inventory, holder, player, state, target, profile, page, pages);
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

    private void fill(Inventory inventory, Player player, MenuConfig menu) {
        if (!menu.filler().enabled()) {
            return;
        }
        ItemStack filler = items.build(player, menu.filler().item(), null, Map.of(), Map.of()).orElse(null);
        if (filler == null) {
            return;
        }
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            inventory.setItem(slot, filler);
        }
    }

    private void renderCategories(
            Inventory inventory,
            CosmeticMenuHolder holder,
            Player player,
            MenuConfig menu,
            MenuState state
    ) {
        for (MenuConfig.Category category : menu.categories().values()) {
            MenuItemTemplate template = category.id().equals(state.categoryId())
                    ? category.selected()
                    : category.unselected();
            items.build(player, template, null, Map.of(), Map.of())
                    .ifPresent(item -> inventory.setItem(category.slot(), item));
            holder.action(category.slot(), new MenuAction.SelectCategory(category.id()));
        }
    }

    private void renderWeaponTabs(
            Inventory inventory,
            CosmeticMenuHolder holder,
            Player player,
            MenuConfig menu,
            MenuState state
    ) {
        WeaponType[] weaponTypes = WeaponType.values();
        for (int index = 0; index < weaponTypes.length; index++) {
            WeaponType weaponType = weaponTypes[index];
            int slot = menu.weaponTabs().slots().get(index);
            MenuItemTemplate template = weaponType == state.weaponType()
                    ? menu.weaponTabs().selected()
                    : menu.weaponTabs().unselected();
            String weaponName = content.get().locales().raw(
                    player.getLocale(),
                    "weapon." + weaponType.name().toLowerCase(Locale.ROOT)
            );
            items.build(player, template, null, Map.of("weapon", weaponName), Map.of())
                    .ifPresent(item -> inventory.setItem(slot, item));
            holder.action(slot, new MenuAction.SelectWeapon(weaponType));
        }
    }

    private void renderCosmetics(
            Inventory inventory,
            CosmeticMenuHolder holder,
            Player player,
            MenuState state,
            List<CosmeticDefinition> definitions,
            PlayerCosmeticSnapshot profile,
            int page,
            int pageSize
    ) {
        int from = page * pageSize;
        int to = Math.min(definitions.size(), from + pageSize);
        if (from >= to) {
            return;
        }
        List<CosmeticDefinition> pageDefinitions = definitions.subList(from, to);
        MenuConfig menu = content.get().menu();
        CosmeticTarget target = state.target(menu);
        String selected = selected(profile, target);

        for (int index = 0; index < pageDefinitions.size(); index++) {
            CosmeticDefinition definition = pageDefinitions.get(index);
            int slot = menu.contentSlots().get(index);
            boolean owned = profile.ownedCosmetics().contains(definition.id());
            boolean equipped = definition.id().equals(selected);
            boolean hidden = mode(player, definition.target()) == RenderMode.HIDDEN;
            String stateKey = hidden ? "hidden" : !owned ? "locked" : equipped ? "equipped" : "available";
            MenuItemTemplate stateTemplate = menu.cosmeticStates().get(stateKey);

            ItemStack base = content.get().itemFactory().build(definition.icon(), player).orElse(null);
            Component name = cosmeticName(player, definition);
            items.build(
                    player,
                    stateTemplate,
                    base,
                    Map.of("cosmetic", definition.id()),
                    Map.of("name", name)
            ).ifPresent(item -> inventory.setItem(slot, item));
            holder.action(slot, new MenuAction.SelectCosmetic(definition.id()));
        }
    }

    private void renderControls(
            Inventory inventory,
            CosmeticMenuHolder holder,
            Player player,
            MenuState state,
            CosmeticTarget target,
            PlayerCosmeticSnapshot profile,
            int page,
            int pages
    ) {
        MenuConfig menu = content.get().menu();
        boolean hasPrevious = page > 0;
        boolean hasNext = page + 1 < pages;
        boolean hasSelection = selected(profile, target) != null;

        placeControl(inventory, holder, player, menu.controls().previous(), hasPrevious,
                hasPrevious ? new MenuAction.PreviousPage() : null);
        placeControl(inventory, holder, player, menu.controls().next(), hasNext,
                hasNext ? new MenuAction.NextPage() : null);
        placeControl(inventory, holder, player, menu.controls().unequip(), hasSelection,
                hasSelection ? new MenuAction.Unequip() : null);

        MenuConfig.SingleControl close = menu.controls().close();
        items.build(player, close.item(), null, Map.of(), Map.of())
                .ifPresent(item -> inventory.setItem(close.slot(), item));
        holder.action(close.slot(), new MenuAction.Close());
    }

    private void placeControl(
            Inventory inventory,
            CosmeticMenuHolder holder,
            Player player,
            MenuConfig.Control control,
            boolean enabled,
            MenuAction action
    ) {
        MenuItemTemplate template = enabled ? control.enabled() : control.disabled();
        items.build(player, template, null, Map.of(), Map.of())
                .ifPresent(item -> inventory.setItem(control.slot(), item));
        if (action != null) {
            holder.action(control.slot(), action);
        }
    }

    private String selected(PlayerCosmeticSnapshot profile, CosmeticTarget target) {
        if (target instanceof SlotTarget slotTarget) {
            return profile.equippedCosmetics().get(slotTarget.slot());
        }
        return profile.selectedWeaponSkins().get(((WeaponTarget) target).weaponType());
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

    private Component cosmeticName(Player player, CosmeticDefinition definition) {
        ContentSnapshot snapshot = content.get();
        return definition.icon().text().name(player.getLocale(), snapshot.settings().defaultLocale())
                .map(snapshot.locales()::parse)
                .orElse(Component.text(definition.id()));
    }

    private MenuState normalizeState(MenuConfig menu, MenuState requested) {
        if (requested == null || !menu.categories().containsKey(requested.categoryId())) {
            return new MenuState(menu.categories().keySet().iterator().next(), WeaponType.SWORD, 0);
        }
        return requested;
    }

    private String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }
}
