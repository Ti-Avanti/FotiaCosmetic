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

public final class CosmeticMenuService implements AutoCloseable {
    private final Plugin plugin;
    private final Supplier<ContentSnapshot> content;
    private final ProfileManager profiles;
    private final ProfileMutationService mutations;
    private final CosmeticMenuRenderer renderer;
    private final MenuReturnHandler returns;
    private final ExternalMenuSupport external;
    private final org.bukkit.scheduler.BukkitTask refreshTask;
    private int refreshTicks;
    private FutureUiCosmeticMenus futureUi;
    private final LegendaryWeaponIntegration legendary = new LegendaryWeaponIntegration();
    private final Map<java.util.UUID, java.util.EnumMap<MenuView, MenuState>> history = new java.util.HashMap<>();

    public CosmeticMenuService(
            Plugin plugin,
            Supplier<ContentSnapshot> content,
            ProfileManager profiles,
            ProfileMutationService mutations
    ) {
        this.plugin = plugin;
        gg.fotia.translator.bridge.PaperTranslatorBridge.onChange(plugin, event -> {
            Player viewer = event.getPlayer();
            refresh(viewer.getUniqueId());
        });
        this.content = content;
        this.profiles = profiles;
        this.mutations = mutations;
        this.external = new ExternalMenuSupport(plugin, content, this::refresh);
        this.renderer = new CosmeticMenuRenderer(content, legendary, external);
        this.returns = new MenuReturnHandler(plugin, content);
        this.refreshTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            refreshTicks += 5;
            if (refreshTicks < content.get().menu().external().refreshTicks()) return;
            refreshTicks = 0;
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getOpenInventory().getTopInventory().getHolder() instanceof CosmeticMenuHolder holder
                        && holder.state().view() == MenuView.EFFECTS) refresh(player.getUniqueId());
            }
        }, 5, 5);
    }

    public LegendaryWeaponIntegration legendary() { return legendary; }
    public ExternalMenuSupport external() { return external; }

    public boolean openExternal(Player player, String provider, String category) {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("菜单必须在主线程打开");
        if (!external.matches(provider)) return false;
        MenuState initial = MenuState.main(content.get().menu().categories().keySet().iterator().next()).withSection(MenuView.EFFECTS);
        var previous = history.getOrDefault(player.getUniqueId(), new java.util.EnumMap<>(MenuView.class)).getOrDefault(MenuView.EFFECTS, initial);
        openFocused(player, category == null || category.isBlank() ? previous : external.select(player, previous, category));
        return true;
    }

    public void openLegendary(Player player, String itemId) {
        MenuState state = MenuState.main(content.get().menu().categories().keySet().iterator().next()).withLegendary(itemId);
        if (itemId != null && !itemId.isBlank() && !content.get().legendaryMenu().weapons().containsKey(itemId)) {
            content.get().locales().send(player, "general.invalid-target", Map.of("target", itemId));
            return;
        }
        openFocused(player, state);
    }

    void openSection(Player player, MenuState current, MenuView view) {
        external.remember(player, current);
        if (view == MenuView.EFFECTS && !external.available()) return;
        var remembered = history.computeIfAbsent(player.getUniqueId(), ignored -> new java.util.EnumMap<>(MenuView.class));
        remembered.put(current.view(), current);
        open(player, view == MenuView.LEGENDARY ? current.legendaryOverviewState()
                : remembered.getOrDefault(view, current.withSection(view)));
    }

    public void open(Player player) {
        MenuConfig menu = content.get().menu();
        open(player, MenuState.main(menu.categories().keySet().iterator().next()));
    }

    public boolean changeLayout(Player player,boolean compact) {
        if(!content.get().menu().ui().engine().equals("futureui")||!Bukkit.getPluginManager().isPluginEnabled("FutureUI"))return false;
        MenuLayoutPreference.set(player,compact);open(player);return true;
    }

    public void open(Player player, MenuState requestedState) {
        open(player, requestedState, false);
    }

    void openFocused(Player player, MenuState state) {
        open(player, state, true);
    }

    private void open(Player player, MenuState requestedState, boolean focusCategory) {
        if (!player.hasPermission("fotiacosmetic.use")) {
            content.get().locales().send(player, "general.no-permission");
            return;
        }
        boolean externalView = requestedState != null && requestedState.view() == MenuView.EFFECTS;
        if (externalView && !external.available()) {
            content.get().locales().send(player, "external-menu.unavailable");
            return;
        }
        if (!externalView && !profiles.ready()) {
            content.get().locales().send(player, "general.not-ready");
            return;
        }
        Optional<PlayerCosmeticSnapshot> profile = profiles.onlineSnapshot(player.getUniqueId());
        if (!externalView && profile.isEmpty()) {
            content.get().locales().send(player, "gui.loading");
            return;
        }

        ContentSnapshot snapshot = content.get();
        MenuState state = externalView ? external.model(player, requestedState).state() : CosmeticMenuData.normalize(snapshot, requestedState);
        if (focusCategory) {
            var categories = externalView ? external.model(player, state).categories() : CosmeticMenuData.categories(snapshot, state.view());
            int index = 0;
            for (int i = 0; i < categories.size(); i++) {
                if (categories.get(i).id().equals(state.selectedCategory())) { index = i; break; }
            }
            int categoryPageSize = externalView ? snapshot.menu().external().categorySlots().size()
                    : snapshot.menu().navigation().categorySlots().size();
            state = state.withCategoryPage(index / categoryPageSize);
        }
        history.computeIfAbsent(player.getUniqueId(), ignored -> new java.util.EnumMap<>(MenuView.class)).put(state.view(), state);
        external.remember(player, state);
        if (openFutureUi(player, snapshot, state, focusCategory)) return;
        if (futureUi != null) futureUi.close(player);
        Inventory inventory = renderer.render(player, snapshot, state, profile.orElse(null));
        player.openInventory(inventory);
    }

    private boolean openFutureUi(Player player, ContentSnapshot snapshot, MenuState state, boolean focusCategory) {
        if (state.view() == MenuView.EFFECTS) return false;
        var options=snapshot.menu().ui();
        if (!options.engine().equals("futureui") || !Bukkit.getPluginManager().isPluginEnabled("FutureUI")) return false;
        try {
            if (futureUi==null || !futureUi.ready()) {
                if (futureUi!=null) futureUi.close();
                futureUi=new FutureUiCosmeticMenus(plugin,this,content,profiles);
            }
            return futureUi.open(player,state,focusCategory);
        } catch (LinkageError | RuntimeException unavailable) {
            plugin.getLogger().warning("FutureUI 菜单接口不可用，使用原菜单: "+unavailable.getMessage());
            if(futureUi!=null)futureUi.close();futureUi=null;return false;
        }
    }

    public void quit(java.util.UUID player) { history.remove(player); external.quit(player); if(futureUi!=null)futureUi.quit(player); }
    public void resetViews() {
        if(futureUi!=null)futureUi.close();futureUi=null; history.clear(); external.clearHistory();
        for (Player player : Bukkit.getOnlinePlayers())
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof CosmeticMenuHolder) player.closeInventory();
    }
    @Override public void close() { resetViews(); refreshTask.cancel(); external.close(); }

    void refresh(java.util.UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) return;
        if (!(player.getOpenInventory().getTopInventory().getHolder() instanceof CosmeticMenuHolder holder)) return;
        if (!player.hasPermission("fotiacosmetic.use")) { player.closeInventory(); return; }
        if (holder.state().view() != MenuView.EFFECTS) { open(player, holder.state()); return; }
        if (!external.available()) { player.closeInventory(); open(player); return; }
        Inventory next = renderer.render(player, content.get(), holder.state(), null);
        var rendered = (CosmeticMenuHolder) next.getHolder();
        if (!holder.state().equals(rendered.state()) || !java.util.Objects.equals(holder.renderedTitle(), rendered.renderedTitle())) player.openInventory(next);
        else holder.refreshFrom(rendered);
    }

    void back(Player player, MenuState state) {
        if (!player.hasPermission("fotiacosmetic.use")) {
            content.get().locales().send(player, "general.no-permission");
            return;
        }
        if (state.view() == MenuView.LEGENDARY && !state.legendaryOverview()) {
            open(player, state.legendaryOverviewState());
            return;
        }
        var action = content.get().menu().navigation().backAction();
        if (futureUi != null) futureUi.close(player);
        player.closeInventory();
        returns.execute(player, action);
    }

    /** 原菜单与扩展菜单共用的持久化入口；再次检查目录、归属、目标和显示策略。 */
    java.util.concurrent.CompletableFuture<CosmeticOperationResult> futureApply(Player player,MenuState state,String id,boolean remove) {
        ContentSnapshot snapshot=content.get();CosmeticTarget target=state.target(snapshot);
        if (!player.hasPermission("fotiacosmetic.use") || target == null)
            return java.util.concurrent.CompletableFuture.completedFuture(new CosmeticOperationResult(OperationStatus.INVALID_REQUEST,id));
        if (state.view() == MenuView.LEGENDARY && !legendary.canSelect(player)) {
            snapshot.locales().send(player,"gui.legendary-locked");
            return java.util.concurrent.CompletableFuture.completedFuture(new CosmeticOperationResult(OperationStatus.CANCELLED,id));
        }
        var profile=profiles.onlineSnapshot(player.getUniqueId());
        if(profile.isEmpty())return java.util.concurrent.CompletableFuture.completedFuture(new CosmeticOperationResult(OperationStatus.NOT_READY,id));
        if(mode(player,target)==RenderMode.HIDDEN)return java.util.concurrent.CompletableFuture.completedFuture(new CosmeticOperationResult(OperationStatus.CANCELLED,id));
        if(remove)return target instanceof SlotTarget slot?mutations.unequip(player.getUniqueId(),slot.slot()):mutations.clearWeaponSelection(player.getUniqueId(),(WeaponTarget)target);
        var definition=snapshot.catalog().find(id);
        if(definition.isEmpty())return java.util.concurrent.CompletableFuture.completedFuture(new CosmeticOperationResult(OperationStatus.COSMETIC_NOT_FOUND,id));
        if(!definition.get().target().equals(target))return java.util.concurrent.CompletableFuture.completedFuture(new CosmeticOperationResult(OperationStatus.TARGET_MISMATCH,id));
        if(!profile.get().ownedCosmetics().contains(id))return java.util.concurrent.CompletableFuture.completedFuture(new CosmeticOperationResult(OperationStatus.NOT_OWNED,id));
        return mutations.equip(player.getUniqueId(),id);
    }

    public void handle(Player player, CosmeticMenuHolder holder, MenuAction action) {
        handle(player, holder, action, org.bukkit.event.inventory.ClickType.LEFT);
    }

    public void handle(Player player, CosmeticMenuHolder holder, MenuAction action, org.bukkit.event.inventory.ClickType click) {
        if (!holder.playerId().equals(player.getUniqueId())) {
            return;
        }
        MenuState state = holder.state();
        if (!player.hasPermission("fotiacosmetic.use")) { content.get().locales().send(player, "general.no-permission"); return; }
        if (action instanceof MenuAction.SelectExternalCategory category) {
            if (external.model(player, state).categories().stream().anyMatch(value -> value.id().equals(category.id())))
                open(player, external.select(player, state, category.id()));
        } else if (action instanceof MenuAction.SelectExternal selected) {
            var operation = content.get().menu().external().clickActions().get(click);
            if (operation != null) externalAction(player, holder, selected.id(), operation);
        } else if (action instanceof MenuAction.OwnedFilter || action instanceof MenuAction.QualityFilter) {
            if (state.view() == MenuView.EFFECTS) open(player, external.filter(player, state, action instanceof MenuAction.QualityFilter));
        } else if (action instanceof MenuAction.SelectSection section) {
            openSection(player, state, section.view());
        } else if (action instanceof MenuAction.SelectLegendary category) {
            openFocused(player, state.withLegendary(category.itemId()));
        } else if (action instanceof MenuAction.SelectCategory selectCategory) {
            open(player, state.withCategory(selectCategory.categoryId()));
        } else if (action instanceof MenuAction.SelectWeapon selectWeapon) {
            open(player, state.withWeapon(selectWeapon.weaponType()));
        } else if (action instanceof MenuAction.OpenWeapons) {
            open(player, state.openWeapons());
        } else if (action instanceof MenuAction.BackToMain) {
            open(player, state.backToMain());
        } else if (action instanceof MenuAction.PreviousWeaponTypePage) {
            open(player, state.withCategoryPage(state.weaponTypePage() - 1));
        } else if (action instanceof MenuAction.NextWeaponTypePage) {
            open(player, state.withCategoryPage(state.weaponTypePage() + 1));
        } else if (action instanceof MenuAction.PreviousPage) {
            open(player, state.withPage(state.page() - 1));
        } else if (action instanceof MenuAction.NextPage) {
            open(player, state.withPage(state.page() + 1));
        } else if (action instanceof MenuAction.SelectCosmetic selectCosmetic) {
            select(player, state, selectCosmetic.cosmeticId());
        } else if (action instanceof MenuAction.Unequip) {
            if (state.view() == MenuView.EFFECTS) externalAction(player, holder, "", gg.fotia.cosmetic.api.menu.ExternalMenuAction.UNEQUIP);
            else unequip(player, state);
        } else if (action instanceof MenuAction.Back) {
            back(player, state);
        } else if (action instanceof MenuAction.Close) {
            player.closeInventory();
        }
    }

    private void externalAction(Player player, CosmeticMenuHolder holder, String id, gg.fotia.cosmetic.api.menu.ExternalMenuAction action) {
        external.perform(player, holder.state(), id, action).whenComplete((result, error) -> {
            if (!plugin.isEnabled()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline()
                        || player.getOpenInventory().getTopInventory().getHolder() != holder) return;
                if (error != null) content.get().locales().send(player, "general.operation-failed", Map.of("reason", rootMessage(error)));
                else if (result.successful() && result.closeMenu()) player.closeInventory();
                else refresh(player.getUniqueId());
            });
        });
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
        complete(player, state, futureApply(player, state, cosmeticId, false), true);
    }

    private void unequip(Player player, MenuState state) {
        complete(player, state, futureApply(player, state, "", true), false);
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
                    if (player.getOpenInventory().getTopInventory().getHolder() instanceof CosmeticMenuHolder current
                            && current.state().equals(state)) open(player, state);
                }
            });
        });
    }

    void sendResult(Player player, CosmeticOperationResult result, boolean equipping, MenuState state) {
        CosmeticTarget target = state.target(content.get());
        String targetKey = target == null ? state.selectedCategory() : target.key();
        switch (result.status()) {
            case SUCCESS, ALREADY_SELECTED -> content.get().locales().send(
                    player,
                    state.view() == MenuView.LEGENDARY ? (equipping ? "gui.legendary-selected" : "gui.legendary-reset")
                            : equipping ? "feedback.equipped" : "feedback.unequipped",
                    Map.of(
                            equipping ? "cosmetic" : "target",
                            equipping ? result.cosmeticId() : targetKey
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
        if (target instanceof WeaponTarget weapon && weapon.itemScoped()) return RenderMode.VIRTUAL;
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

    private String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }
}
