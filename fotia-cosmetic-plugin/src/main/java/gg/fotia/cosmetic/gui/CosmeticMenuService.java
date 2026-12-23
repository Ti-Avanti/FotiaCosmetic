package gg.fotia.cosmetic.gui;

import gg.fotia.vision.api.FotiaVisionMenus;
import gg.fotia.cosmetic.gui.config.ExternalMenuConfig;
import gg.fotia.cosmetic.api.model.CosmeticOperationResult;
import gg.fotia.cosmetic.api.model.CosmeticTarget;
import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.OperationStatus;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.locale.CosmeticFeedback;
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
    private final MenuTitlePackets titlePackets = new MenuTitlePackets();
    private final InventoryMenuPresenter inventoryPresenter = new InventoryMenuPresenter(titlePackets);
    private final MenuReturnHandler returns;
    private final ExternalMenuSupport external;
    private final org.bukkit.scheduler.BukkitTask refreshTask;
    private int refreshTicks;
    private FutureUiCosmeticMenus futureUi;
    private WardrobeVision wardrobe;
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
        if (plugin.getServer().getPluginManager().isPluginEnabled("FotiaVision")) WardrobePanelItems.install(plugin,this);
        this.returns = new MenuReturnHandler(plugin, content);
        this.refreshTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            refreshTicks += 5;
            if (refreshTicks < content.get().menu().external().refreshTicks()) return;
            refreshTicks = 0;
            if (futureUi != null) futureUi.refreshSets();
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getOpenInventory().getTopInventory().getHolder() instanceof CosmeticMenuHolder holder
                        && !holder.state().filtering() && (holder.state().view() == MenuView.EFFECTS
                        || holder.needsRefresh(profiles.onlineSnapshot(player.getUniqueId()).orElse(null)))) refresh(player.getUniqueId());
            }
        }, 5, 5);
        titlePackets.start();
    }

    public LegendaryWeaponIntegration legendary() { return legendary; }
    public ExternalMenuSupport external() { return external; }

    public boolean openExternal(Player player, String provider, String category) {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("菜单必须在主线程打开");
        if (!external.matches(provider)) return false;
        MenuState initial = CosmeticMenuData.initial(content.get(), MenuView.EFFECTS);
        var previous = history.getOrDefault(player.getUniqueId(), new java.util.EnumMap<>(MenuView.class)).getOrDefault(MenuView.EFFECTS, initial);
        String requestedCategory = category == null ? "" : category;
        MenuState state = requestedCategory.isBlank()
                ? (content.get().menu().external().usesSpawnTab(previous.external().category()) ? initial : previous)
                : external.select(player, previous, requestedCategory);
        open(player, state, true, requestedCategory);
        return true;
    }

    void openSpawn(Player player){
        var initial=CosmeticMenuData.initial(content.get(),MenuView.EFFECTS);
        openFocused(player, external.select(player, initial, "spawn_skin"));
    }
    public void openLegendary(Player player, String itemId) {
        var snapshot = content.get();
        if ((itemId == null || itemId.isBlank()) && plugin.getServer().getPluginManager().isPluginEnabled("FotiaVision")) {
            var vision = plugin.getServer().getServicesManager().load(FotiaVisionMenus.class);
            if (vision != null && vision.usesVision(player))
                itemId = CosmeticMenuData.categories(snapshot, MenuView.LEGENDARY).stream().findFirst().map(category -> category.id()).orElse("");
        }
        MenuState state = CosmeticMenuData.initial(snapshot, MenuView.LEGENDARY).withLegendary(itemId);
        if (itemId != null && !itemId.isBlank() && !content.get().legendaryMenu().weapons().containsKey(itemId)) {
            content.get().locales().send(player, "general.invalid-target", Map.of("target", itemId));
            return;
        }
        openFocused(player, state);
    }

    void openSection(Player player, MenuState current, MenuView view) {
        current = current.closeFilters().discardTrimDraft();
        external.remember(player, current);
        if (view == MenuView.EFFECTS && !external.available()) return;
        var remembered = history.computeIfAbsent(player.getUniqueId(), ignored -> new java.util.EnumMap<>(MenuView.class));
        remembered.put(current.view(), current);
        MenuState next = remembered.getOrDefault(view, current.withSection(view)
                .withOwnership(CosmeticMenuData.defaultOwnership(content.get(), view)).withFilters(MenuFilterState.empty()));
        if (view == MenuView.EFFECTS && content.get().menu().external().usesSpawnTab(next.external().category()))
            next=CosmeticMenuData.initial(content.get(),MenuView.EFFECTS);
        open(player, view == MenuView.LEGENDARY ? next.legendaryOverviewState() : next);
    }

    public void open(Player player) { wardrobeTab(player,"apparel"); }
    public void wardrobeTab(Player player, String tab) {
        if (!java.util.Set.of("apparel","sets","weapons","legendary","effects").contains(tab)) return;
        if (player.hasPermission("fotiacosmetic.use") && profiles.ready()
                && profiles.onlineSnapshot(player.getUniqueId()).isPresent()
                && plugin.getServer().getPluginManager().isPluginEnabled("FotiaVision")) {
            var vision = plugin.getServer().getServicesManager().load(FotiaVisionMenus.class);
            if (vision != null && vision.hasBinding(plugin.getName(), WardrobeVision.SCREEN)) {
                if (wardrobe == null) wardrobe = new WardrobeVision(plugin, content, profiles, this);
                if (vision.usesVision(player) && wardrobe.open(player,tab)) return;
            }
        }
        switch (tab) {
            case "sets" -> openFocused(player,CosmeticMenuData.initial(content.get(),MenuView.MAIN).setOverviewState());
            case "weapons" -> open(player,CosmeticMenuData.initial(content.get(),MenuView.WEAPONS));
            case "legendary" -> openLegendary(player,"");
            case "spawn" -> openSpawn(player);
            case "effects" -> open(player,CosmeticMenuData.initial(content.get(),MenuView.EFFECTS));
            default -> open(player,CosmeticMenuData.initial(content.get(),MenuView.MAIN));
        }
    }

    public void wardrobeAction(Player player, String token, String action) {
        if (wardrobe != null) wardrobe.act(player, token, action);
    }

    public boolean changeLayout(Player player,boolean compact) {
        if(!content.get().menu().ui().engine().equals("futureui")||!Bukkit.getPluginManager().isPluginEnabled("FutureUI"))return false;
        MenuLayoutPreference.set(player,compact);open(player);return true;
    }

    public void open(Player player, MenuState requestedState) {
        open(player, requestedState, false, null);
    }

    void openFocused(Player player, MenuState state) {
        open(player, state, true, null);
    }

    private void open(Player player, MenuState requestedState, boolean focusCategory, String externalRequest) {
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
        var externalModel = externalView ? external.model(player, requestedState) : null;
        MenuState state = externalView ? externalModel.state() : CosmeticMenuData.normalize(snapshot, requestedState);
        if (focusCategory) {
            var categories = externalView ? externalModel.categories() : CosmeticMenuData.categories(snapshot, state.view());
            int index = 0;
            for (int i = 0; i < categories.size(); i++) {
                if (categories.get(i).id().equals(state.selectedCategory())) { index = i; break; }
            }
            int categoryPageSize = externalView ? snapshot.menu().external().categorySlots().size()
                    : snapshot.menu().navigation().categorySlots().size();
            state = state.withCategoryPage(index / categoryPageSize);
        }
        boolean spawnCategory = externalView && ExternalMenuConfig.spawnCategory(state.external().category());
        if (!spawnCategory && externalRequest != null && external.presentMenu(player, externalRequest)) return;
        if (!spawnCategory && player.getServer().getPluginManager().isPluginEnabled("FotiaVision")
                && FotiaVisionMenus.tryOpen(plugin, player, state.view().name().toLowerCase(java.util.Locale.ROOT), Integer.toString(state.page()), java.util.Objects.toString(state.selectedCategory(), ""), java.util.Objects.toString(state.legendaryId(), ""))) return;
        history.computeIfAbsent(player.getUniqueId(), ignored -> new java.util.EnumMap<>(MenuView.class)).put(state.view(), state.closeFilters().discardTrimDraft());
        external.remember(player, state);
        if (!plugin.getServer().getPluginManager().isPluginEnabled("FotiaVision") && openFutureUi(player, snapshot, state, focusCategory)) return;
        if (futureUi != null) futureUi.close(player);
        Inventory inventory = externalView ? renderer.renderEffects(player, snapshot, state, externalModel)
                : renderer.render(player, snapshot, state, profile.orElse(null));
        showInventory(player, inventory);
    }

    private void showInventory(Player player, Inventory inventory) {
        inventoryPresenter.show(player, inventory);
    }

    private boolean openFutureUi(Player player, ContentSnapshot snapshot, MenuState state, boolean focusCategory) {
        if (state.view() == MenuView.EFFECTS || state.trimming()) return false;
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

    public void quit(java.util.UUID player) { if (wardrobe != null) wardrobe.forget(player); history.remove(player); titlePackets.forget(player); external.quit(player); if(futureUi!=null)futureUi.quit(player); }
    public void resetViews() {
        if (wardrobe != null) wardrobe.clear();
        if(futureUi!=null)futureUi.close();futureUi=null; history.clear(); external.clearHistory();
        for (Player player : Bukkit.getOnlinePlayers())
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof CosmeticMenuHolder) player.closeInventory();
    }
    @Override public void close() { resetViews(); refreshTask.cancel(); external.close(); titlePackets.close(); }

    public void refresh(java.util.UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) return;
        if (wardrobe != null && wardrobe.refresh(player)) return;
        if (!(player.getOpenInventory().getTopInventory().getHolder() instanceof CosmeticMenuHolder holder)) return;
        if (!player.hasPermission("fotiacosmetic.use")) { player.closeInventory(); return; }
        if (holder.state().filtering()) return;
        if (holder.state().view() == MenuView.EFFECTS && !external.available()) { player.closeInventory(); open(player); return; }
        Inventory next = renderer.render(player, content.get(), holder.state(), profiles.onlineSnapshot(id).orElse(null));
        showInventory(player, next);
    }

    void back(Player player, MenuState state) {
        if (state.filtering()) { open(player, state.closeFilters()); return; }
        if (!player.hasPermission("fotiacosmetic.use")) {
            content.get().locales().send(player, "general.no-permission");
            return;
        }
        if (state.trimming()) {
            var trim = state.set().trim();
            open(player, trim.colors() ? state.withTrim(TrimMenuState.patterns(trim.slot()), trim.patternPage()) : state.parentSetState());
            return;
        }
        if (state.insideSet()) { open(player, state.parentSetState()); return; }
        if (state.setOverview()) {
            openFocused(player, state.withCategory(content.get().menu().categories().keySet().iterator().next()));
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
        return CosmeticMenuSelection.apply(content.get(), profiles, mutations, legendary, player, state, id, remove);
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
        if (state.filtering()) return;
        if(action instanceof MenuAction.OpenSpawn){openSpawn(player);return;}
        if (action instanceof MenuAction.Trim trim) {
            handleTrim(player, state, trim);
        } else if (action instanceof MenuAction.SelectExternalCategory category) {
            if (external.supports(state, category.id()))
                openFocused(player, external.select(player, state, category.id()));
        } else if (action instanceof MenuAction.SelectExternal selected) {
            var operation = content.get().menu().external().clickActions().get(click);
            if (operation != null) externalAction(player, holder, selected.id(), operation);
        } else if (action instanceof MenuAction.OwnedFilter || action instanceof MenuAction.QualityFilter) {
            if (state.view() == MenuView.EFFECTS) open(player, external.filter(player, state, action instanceof MenuAction.QualityFilter));
            else if (action instanceof MenuAction.OwnedFilter && !state.legendaryOverview()) {
                // 先取消库存点击，再于下一 tick 更新同一窗口，避免 Shift 点击触发原版搬运。
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.getOpenInventory().getTopInventory().getHolder() == holder && holder.state().equals(state))
                        InventoryMenuFilters.click(content.get(), state, click, profiles.onlineSnapshot(player.getUniqueId()).orElse(null))
                                .ifPresent(next -> open(player, next));
                });
            }
        } else if (action instanceof MenuAction.SelectSection section) {
            openSection(player, state, section.view());
        } else if (action instanceof MenuAction.SelectSet selectedSet) {
            profiles.onlineSnapshot(player.getUniqueId())
                    .flatMap(profile -> SetMenuData.open(content.get(), profile, state, selectedSet.id()))
                    .ifPresent(next -> open(player, next));
        } else if (action instanceof MenuAction.SelectLegendary category) {
            openFocused(player, state.withLegendary(category.itemId()));
        } else if (action instanceof MenuAction.SelectCategory selectCategory) {
            open(player, state.withCategory(selectCategory.categoryId()));
        } else if (action instanceof MenuAction.SelectWeapon selectWeapon) {
            open(player, state.withWeapon(selectWeapon.weaponType()));
        } else if (action instanceof MenuAction.OpenWeapons) {
            openSection(player, state, MenuView.WEAPONS);
        } else if (action instanceof MenuAction.BackToMain) {
            openSection(player, state, MenuView.MAIN);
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
            else if (state.trimming()) complete(player, state, mutations.trims().select(player.getUniqueId(), state.set().trim().slot(), null), false);
            else unequip(player, state);
        } else if (action instanceof MenuAction.Back) {
            back(player, state);
        } else if (action instanceof MenuAction.Close) {
            player.closeInventory();
        }
    }

    private void handleTrim(Player player, MenuState state, MenuAction.Trim action) {
        var c = content.get();
        if (!state.sets() || !c.armorTrims().enabled()) return;
        var trim = state.set().trim();
        if (action.kind() == MenuAction.Trim.Kind.SETS) {
            if (state.trimming()) open(player, state.parentSetState());
            else if (state.insideSet()) open(player, state.setOverviewState());
            return;
        }
        if (action.kind() == MenuAction.Trim.Kind.TRIMS) {
            if (!state.trimming()) open(player, state.withTrim(TrimMenuState.patterns(gg.fotia.cosmetic.api.model.CosmeticSlot.HEAD), 0)
                    .withOwnership(CosmeticMenuData.defaultOwnership(c, MenuView.MAIN)).withRarity(""));
            else if (trim.colors()) open(player, state.withTrim(TrimMenuState.patterns(trim.slot()), trim.patternPage()));
            return;
        }
        if (!state.trimming()) return;
        switch (action.kind()) {
            case SLOT -> open(player, state.withTrim(TrimMenuState.patterns(gg.fotia.cosmetic.api.model.CosmeticSlot.valueOf(
                    action.id().toUpperCase(java.util.Locale.ROOT))), 0));
            case PATTERN -> {
                if (!trim.colors() && c.armorTrims().pattern(action.id()) != null)
                    open(player, state.withTrim(trim.open(action.id(), state.page()), 0));
            }
            case COLOR -> {
                if (trim.colors() && c.armorTrims().color(action.id()) != null)
                    open(player, state.withTrim(trim.choose(action.id()), state.page()));
            }
            case APPLY -> {
                if (trim.colors() && !trim.color().isEmpty()) complete(player, state,
                        mutations.trims().select(player.getUniqueId(), trim.slot(),
                                new gg.fotia.cosmetic.api.model.ArmorTrimProfile.Selection(trim.pattern(), trim.color())),
                        true, state.withTrim(trim.choose(""), state.page()));
            }
            default -> { }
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
        Optional<CosmeticDefinition> definition = snapshot.catalog().find(cosmeticId)
                .map(d -> CosmeticDefinition.appearance(d, profile.orElse(null)));
        if (profile.isEmpty() || definition.isEmpty()) {
            snapshot.locales().send(player, "general.not-ready");
            return;
        }
        if (!definition.get().obtainable()) { snapshot.locales().send(player, "command.cosmetic-unavailable"); return; }
        if (!profile.get().ownedCosmetics().contains(cosmeticId)) {
            snapshot.locales().send(player, "feedback.locked");
            return;
        }
        if (mode(player, definition.get().target()) == RenderMode.HIDDEN) {
            snapshot.locales().send(player, "feedback.hidden");
            return;
        }
        MenuState after = state.setDetail() ? state.withSetFocus(cosmeticId) : state;
        complete(player, state, futureApply(player, after, cosmeticId, false), true, after);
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
        complete(player, state, future, equipping, state);
    }

    private void complete(Player player, MenuState state,
            java.util.concurrent.CompletableFuture<CosmeticOperationResult> future, boolean equipping, MenuState after) {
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
                if (state.trimming() && (result.successful() || result.status() == OperationStatus.ALREADY_SELECTED))
                    TrimMenuContents.feedback(content.get(), player, state.set().trim(), equipping);
                else sendResult(player, result, equipping, after);
                if (result.successful() || result.status() == OperationStatus.ALREADY_SELECTED) {
                    if (player.getOpenInventory().getTopInventory().getHolder() instanceof CosmeticMenuHolder current
                            && current.state().equals(state)) open(player, after);
                }
            });
        });
    }

    void sendResult(Player player, CosmeticOperationResult result, boolean equipping, MenuState state) {
        CosmeticTarget target = state.target(content.get());
        if (target instanceof SlotTarget slot && slot.slot() == CosmeticSlot.PARACHUTE
                && (result.successful() || result.status() == OperationStatus.ALREADY_SELECTED)) {
            if (equipping) CosmeticFeedback.named(content.get(), player, "feedback.equipped", result.cosmeticId(),
                    profiles.onlineSnapshot(player.getUniqueId()).orElse(null));
            else CosmeticFeedback.clearParachute(content.get(), player);
            return;
        }
        if (state.view() == MenuView.LEGENDARY && equipping
                && (result.successful() || result.status() == OperationStatus.ALREADY_SELECTED)) {
            CosmeticFeedback.named(content.get(), player, "gui.legendary-selected", result.cosmeticId(),
                    profiles.onlineSnapshot(player.getUniqueId()).orElse(null));
            return;
        }
        String targetKey = state.trimming() ? state.set().trim().slot().name().toLowerCase(java.util.Locale.ROOT)
                : target == null ? state.selectedCategory() : target.key();
        switch (result.status()) {
            case SUCCESS, ALREADY_SELECTED -> content.get().locales().send(
                    player,
                    state.view() == MenuView.LEGENDARY ? "gui.legendary-reset"
                            : equipping ? "feedback.equipped" : "feedback.unequipped",
                    Map.of(
                            equipping ? "cosmetic" : "target",
                            equipping ? result.cosmeticId() : targetKey
                    )
            );
            case NOT_OWNED -> content.get().locales().send(player, "feedback.locked");
            case NOT_READY -> content.get().locales().send(player, "general.not-ready");
            case CONCURRENT_UPDATE -> content.get().locales().send(player, "feedback.concurrent-update");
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
