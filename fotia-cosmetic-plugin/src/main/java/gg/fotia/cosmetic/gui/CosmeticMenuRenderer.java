package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.CosmeticTarget;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.MenuConfig;
import gg.fotia.cosmetic.gui.config.MenuItemTemplate;
import gg.fotia.cosmetic.gui.config.WeaponMenuConfig;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

final class CosmeticMenuRenderer {
    private final MenuItemFactory items;

    CosmeticMenuRenderer(Supplier<ContentSnapshot> content) {
        this.items = new MenuItemFactory(content);
    }

    Inventory render(
            Player player,
            ContentSnapshot snapshot,
            MenuState state,
            PlayerCosmeticSnapshot profile
    ) {
        return state.view() == MenuView.WEAPONS
                ? renderWeapons(player, snapshot, state, profile)
                : renderMain(player, snapshot, state, profile);
    }

    private Inventory renderMain(
            Player player,
            ContentSnapshot snapshot,
            MenuState requestedState,
            PlayerCosmeticSnapshot profile
    ) {
        MenuConfig menu = snapshot.menu();
        CosmeticTarget target = requestedState.target(menu);
        List<CosmeticDefinition> definitions = ownedDefinitions(snapshot, profile, target);
        Page page = Page.resolve(definitions.size(), menu.contentSlots().size(), requestedState.page());
        MenuState state = requestedState.withPage(page.index());
        CosmeticMenuHolder holder = holder(player, state);
        Inventory inventory = inventory(player, snapshot, holder, menu.size(), menu.titleKey(), page);

        fill(inventory, player, menu.filler());
        renderCategories(inventory, holder, player, menu, state);
        renderSingleControl(inventory, holder, player, menu.weaponMenu(), new MenuAction.OpenWeapons());
        renderCosmetics(
                inventory,
                holder,
                player,
                snapshot,
                definitions,
                profile,
                page,
                menu.contentSlots(),
                menu.cosmeticStates(),
                target
        );
        renderControls(inventory, holder, player, menu.controls(), target, profile, page);
        return inventory;
    }

    private Inventory renderWeapons(
            Player player,
            ContentSnapshot snapshot,
            MenuState requestedState,
            PlayerCosmeticSnapshot profile
    ) {
        WeaponMenuConfig menu = snapshot.weaponMenu();
        WeaponTypePage weaponTypePage = WeaponTypePage.resolve(
                List.copyOf(menu.weaponTabs().keySet()),
                menu.weaponTypeSlots().size(),
                requestedState.weaponTypePage(),
                requestedState.weaponType()
        );
        MenuState resolvedState = new MenuState(
                requestedState.view(),
                requestedState.categoryId(),
                weaponTypePage.selectedType(),
                requestedState.page(),
                weaponTypePage.index()
        );
        CosmeticTarget target = new WeaponTarget(resolvedState.weaponType());
        List<CosmeticDefinition> definitions = ownedDefinitions(snapshot, profile, target);
        Page page = Page.resolve(definitions.size(), menu.contentSlots().size(), resolvedState.page());
        MenuState state = resolvedState.withPage(page.index());
        CosmeticMenuHolder holder = holder(player, state);
        Inventory inventory = inventory(player, snapshot, holder, menu.size(), menu.titleKey(), page);

        fill(inventory, player, menu.filler());
        renderWeaponTabs(inventory, holder, player, snapshot, menu, state, weaponTypePage);
        renderCosmetics(
                inventory,
                holder,
                player,
                snapshot,
                definitions,
                profile,
                page,
                menu.contentSlots(),
                menu.cosmeticStates(),
                target
        );
        renderWeaponControls(inventory, holder, player, menu.controls(), target, profile, page, weaponTypePage);
        return inventory;
    }

    private List<CosmeticDefinition> ownedDefinitions(
            ContentSnapshot snapshot,
            PlayerCosmeticSnapshot profile,
            CosmeticTarget target
    ) {
        return snapshot.catalog().forTarget(target).stream()
                .filter(definition -> profile.ownedCosmetics().contains(definition.id()))
                .toList();
    }

    private CosmeticMenuHolder holder(Player player, MenuState state) {
        return new CosmeticMenuHolder(player.getUniqueId(), state);
    }

    private Inventory inventory(
            Player player,
            ContentSnapshot snapshot,
            CosmeticMenuHolder holder,
            int size,
            String titleKey,
            Page page
    ) {
        Component title = snapshot.locales().component(
                player.getLocale(),
                titleKey,
                Map.of(
                        "page", Integer.toString(page.index() + 1),
                        "pages", Integer.toString(page.count())
                ),
                Map.of()
        );
        Inventory inventory = Bukkit.createInventory(holder, size, title);
        holder.inventory(inventory);
        return inventory;
    }

    private void fill(Inventory inventory, Player player, MenuConfig.Filler fillerConfig) {
        ItemStack filler = items.build(player, fillerConfig.item(), null, Map.of(), Map.of()).orElse(null);
        if (filler == null) {
            return;
        }
        for (int slot : fillerConfig.slots()) {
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
            ContentSnapshot snapshot,
            WeaponMenuConfig menu,
            MenuState state,
            WeaponTypePage page
    ) {
        for (int index = 0; index < page.visibleTypes().size(); index++) {
            WeaponType weaponType = page.visibleTypes().get(index);
            WeaponMenuConfig.WeaponTab tab = menu.weaponTabs().get(weaponType);
            int slot = menu.weaponTypeSlots().get(index);
            MenuItemTemplate template = weaponType == state.weaponType() ? tab.selected() : tab.unselected();
            String weaponName = snapshot.locales().raw(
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
            ContentSnapshot snapshot,
            List<CosmeticDefinition> definitions,
            PlayerCosmeticSnapshot profile,
            Page page,
            List<Integer> contentSlots,
            Map<String, MenuItemTemplate> cosmeticStates,
            CosmeticTarget target
    ) {
        int from = page.index() * page.size();
        int to = Math.min(definitions.size(), from + page.size());
        if (from >= to) {
            return;
        }
        String selected = selected(profile, target);
        List<CosmeticDefinition> pageDefinitions = definitions.subList(from, to);
        for (int index = 0; index < pageDefinitions.size(); index++) {
            CosmeticDefinition definition = pageDefinitions.get(index);
            int slot = contentSlots.get(index);
            boolean equipped = definition.id().equals(selected);
            boolean hidden = mode(snapshot, player, definition.target()) == RenderMode.HIDDEN;
            String stateKey = hidden ? "hidden" : equipped ? "equipped" : "available";
            ItemStack base = snapshot.itemFactory().build(definition.icon(), player).orElse(null);
            Component name = cosmeticName(snapshot, player, definition);
            items.build(
                    player,
                    cosmeticStates.get(stateKey),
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
            MenuConfig.Controls controls,
            CosmeticTarget target,
            PlayerCosmeticSnapshot profile,
            Page page
    ) {
        renderPageControls(inventory, holder, player, controls.previous(), controls.next(), page);
        boolean hasSelection = selected(profile, target) != null;
        placeControl(inventory, holder, player, controls.unequip(), hasSelection,
                hasSelection ? new MenuAction.Unequip() : null);
        renderSingleControl(inventory, holder, player, controls.close(), new MenuAction.Close());
    }

    private void renderWeaponTypePageControls(
            Inventory inventory,
            CosmeticMenuHolder holder,
            Player player,
            WeaponMenuConfig.Controls controls,
            WeaponTypePage page
    ) {
        boolean hasPrevious = page.index() > 0;
        boolean hasNext = page.index() + 1 < page.count();
        placeControl(inventory, holder, player, controls.weaponPrevious(), hasPrevious,
                hasPrevious ? new MenuAction.PreviousWeaponTypePage() : null);
        placeControl(inventory, holder, player, controls.weaponNext(), hasNext,
                hasNext ? new MenuAction.NextWeaponTypePage() : null);
    }

    private void renderWeaponControls(
            Inventory inventory,
            CosmeticMenuHolder holder,
            Player player,
            WeaponMenuConfig.Controls controls,
            CosmeticTarget target,
            PlayerCosmeticSnapshot profile,
            Page page,
            WeaponTypePage weaponTypePage
    ) {
        renderWeaponTypePageControls(inventory, holder, player, controls, weaponTypePage);
        renderPageControls(inventory, holder, player, controls.previous(), controls.next(), page);
        boolean hasSelection = selected(profile, target) != null;
        placeControl(inventory, holder, player, controls.unequip(), hasSelection,
                hasSelection ? new MenuAction.Unequip() : null);
        renderSingleControl(inventory, holder, player, controls.back(), new MenuAction.BackToMain());
        renderSingleControl(inventory, holder, player, controls.close(), new MenuAction.Close());
    }

    private void renderPageControls(
            Inventory inventory,
            CosmeticMenuHolder holder,
            Player player,
            MenuConfig.Control previous,
            MenuConfig.Control next,
            Page page
    ) {
        boolean hasPrevious = page.index() > 0;
        boolean hasNext = page.index() + 1 < page.count();
        placeControl(inventory, holder, player, previous, hasPrevious,
                hasPrevious ? new MenuAction.PreviousPage() : null);
        placeControl(inventory, holder, player, next, hasNext,
                hasNext ? new MenuAction.NextPage() : null);
    }

    private void renderSingleControl(
            Inventory inventory,
            CosmeticMenuHolder holder,
            Player player,
            MenuConfig.SingleControl control,
            MenuAction action
    ) {
        items.build(player, control.item(), null, Map.of(), Map.of())
                .ifPresent(item -> inventory.setItem(control.slot(), item));
        holder.action(control.slot(), action);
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

    private RenderMode mode(ContentSnapshot snapshot, Player player, CosmeticTarget target) {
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

    private Component cosmeticName(
            ContentSnapshot snapshot,
            Player player,
            CosmeticDefinition definition
    ) {
        return definition.icon().text().name(player.getLocale(), snapshot.settings().defaultLocale())
                .map(snapshot.locales()::parse)
                .orElse(Component.text(definition.id()));
    }

    private record Page(int index, int count, int size) {
        private static Page resolve(int itemCount, int pageSize, int requestedPage) {
            int pages = Math.max(1, (itemCount + pageSize - 1) / pageSize);
            return new Page(Math.min(Math.max(0, requestedPage), pages - 1), pages, pageSize);
        }
    }
}
