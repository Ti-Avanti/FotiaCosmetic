package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.menu.*;
import gg.fotia.cosmetic.config.ContentSnapshot;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;

/** 管理外部提供器、子分类历史和业务操作；界面只读取已经过滤的内存快照。 */
public final class ExternalMenuSupport implements Listener, AutoCloseable {
    record Model(MenuState state, List<CosmeticMenuData.Category> categories, List<ExternalMenuEntry> entries,
                 Map<String, Component> qualities, String selected, boolean ready, boolean ownershipLocked, boolean upgrades) {}
    private record Registration(Plugin owner, ExternalMenuProvider provider, AutoCloseable subscription) {}
    private final Plugin plugin;
    private final Supplier<ContentSnapshot> content;
    private final Consumer<UUID> refresh;
    private final Map<String, Registration> providers = new HashMap<>();
    private final Map<UUID, Map<String, MenuState>> history = new HashMap<>();
    private final Map<UUID, Object> busy = new HashMap<>();
    private final Set<String> failed = new HashSet<>();
    private volatile boolean closed;

    ExternalMenuSupport(Plugin plugin, Supplier<ContentSnapshot> content, Consumer<UUID> refresh) {
        this.plugin = plugin; this.content = content; this.refresh = refresh;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public AutoCloseable register(Plugin owner, ExternalMenuProvider provider) {
        primary();
        Objects.requireNonNull(owner); Objects.requireNonNull(provider);
        String id = provider.id();
        if (closed || !owner.isEnabled() || id == null || !id.matches("[a-z0-9_.-]+"))
            throw new IllegalArgumentException("Invalid menu provider");
        if (providers.containsKey(id)) throw new IllegalStateException("Menu provider already registered: " + id);
        var subscription = provider.subscribe(uuid -> dispatch(() -> {
            var current = providers.get(id);
            Player player = Bukkit.getPlayer(uuid);
            if (current != null && current.provider() == provider && player != null
                    && player.getOpenInventory().getTopInventory().getHolder() instanceof CosmeticMenuHolder holder
                    && holder.state().view() == MenuView.EFFECTS) refresh.accept(uuid);
        }));
        var registration = new Registration(owner, provider, subscription);
        providers.put(id, registration);
        Bukkit.getOnlinePlayers().forEach(player -> refresh.accept(player.getUniqueId()));
        return () -> { primary(); remove(id, registration); };
    }

    boolean available() { return registration() != null; }
    boolean presentMenu(Player player, String category) {
        var active = registration();
        return active != null && active.provider().presentMenu(active.owner(), player, category);
    }
    boolean matches(String id) { return available() && content.get().menu().external().provider().equals(id); }
    private Registration registration() {
        var config = content.get().menu().external();
        var value = config.enabled() ? providers.get(config.provider()) : null;
        return value != null && value.owner().isEnabled() ? value : null;
    }

    boolean supports(MenuState state, String category) {
        var active = registration();
        if (active == null || !content.get().menu().external().sameTab(category, state.external().category())) return false;
        return CosmeticMenuData.categories(content.get(), MenuView.EFFECTS).stream().anyMatch(value -> value.id().equals(category))
            && active.provider().categories().contains(category);
    }

    Model model(Player player, MenuState requested) {
        var config = content.get().menu().external();
        var registration = registration();
        List<CosmeticMenuData.Category> categories = List.of();
        ExternalMenuSnapshot snapshot = ExternalMenuSnapshot.unavailable();
        Optional<Set<String>> upgraded = Optional.empty();
        MenuState state = requested;
        if (registration != null) try {
            var supported = registration.provider().categories();
            categories = CosmeticMenuData.categories(content.get(), MenuView.EFFECTS).stream()
                    .filter(category -> supported.contains(category.id()) && config.sameTab(category.id(), requested.external().category())).toList();
            String selected = state.external().category();
            if (!categories.isEmpty() && categories.stream().noneMatch(category -> category.id().equals(selected))) {
                state = state.withExternal(new ExternalMenuState(categories.getFirst().id(), config.defaultOwnedOnly(), "")).withPage(0);
            }
            if (!categories.isEmpty()) snapshot = Objects.requireNonNull(registration.provider().menuSnapshot(player, state.external().category()));
            var filters = content.get().filterMenu();
            if (snapshot.ready() && filters != null && filters.upgradedFilter())
                upgraded = registration.provider().upgradedEntries(player, state.external().category());
            failed.remove(config.provider());
        } catch (RuntimeException | LinkageError error) {
            if (failed.add(config.provider())) plugin.getLogger().log(java.util.logging.Level.WARNING, "外部菜单读取失败: " + config.provider(), error);
        }
        var qualities = new LinkedHashMap<String, Component>();
        var locales = content.get().locales();
        snapshot.entries().forEach(entry -> {
            Component name = entry.qualityName();
            if (net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(name).isBlank())
                name = locales.component(locales.localeOf(player), "external-menu.no-quality", Map.of(), Map.of());
            qualities.putIfAbsent(entry.quality(), name);
        });
        String quality = qualities.containsKey(state.external().quality()) ? state.external().quality() : "";
        boolean locked = !config.showUnowned() || snapshot.ownedOnly();
        var marked = upgraded.orElse(Set.of());
        var selected = state.external().filter();
        OwnershipFilter filter = selected == OwnershipFilter.UPGRADED && upgraded.isPresent() ? selected
                : locked || selected == OwnershipFilter.UPGRADED ? OwnershipFilter.OWNED : selected;
        state = state.withExternal(new ExternalMenuState(state.external().category(), filter, quality));
        var entries = snapshot.entries().stream().filter(entry ->
                (filter == OwnershipFilter.UPGRADED ? entry.owned() && marked.contains(entry.id()) : filter.matches(entry.owned()))
                && (quality.isEmpty() || quality.equals(entry.quality()))).toList();
        String equipped = snapshot.entries().stream().filter(ExternalMenuEntry::equipped).map(ExternalMenuEntry::id).findFirst().orElse("");
        return new Model(state, categories, entries, Collections.unmodifiableMap(qualities), equipped, snapshot.ready(), locked, upgraded.isPresent());
    }

    void remember(Player player, MenuState state) {
        if (state.view() == MenuView.EFFECTS && !state.external().category().isEmpty())
            history.computeIfAbsent(player.getUniqueId(), ignored -> new HashMap<>()).put(state.external().category(), state);
    }

    MenuState select(Player player, MenuState current, String category) {
        remember(player, current);
        return history.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault(category,
                current.withExternal(new ExternalMenuState(category, content.get().menu().external().defaultOwnedOnly(), "")).withPage(0));
    }

    MenuState filter(Player player, MenuState state, boolean quality) {
        Model model = model(player, state);
        if (!quality) return model.state().withExternal(new ExternalMenuState(model.state().selectedCategory(),
                model.state().external().filter().next(!model.ownershipLocked(), model.upgrades()), model.state().external().quality())).withPage(0);
        var ids = new ArrayList<String>(); ids.add("");
        model.qualities().keySet().stream().filter(id -> !id.isEmpty()).forEach(ids::add);
        String next = ids.get((ids.indexOf(model.state().external().quality()) + 1) % ids.size());
        return model.state().withExternal(new ExternalMenuState(model.state().selectedCategory(),
                model.state().external().filter(), next)).withPage(0);
    }

    CompletionStage<ExternalMenuResult> perform(Player player, MenuState state, String id, ExternalMenuAction action) {
        primary();
        Registration registration = registration();
        if (registration == null || !player.hasPermission("fotiacosmetic.use") || busy.containsKey(player.getUniqueId()))
            return CompletableFuture.completedFuture(ExternalMenuResult.rejected());
        Model model = model(player, state);
        if (!model.ready() || !model.state().selectedCategory().equals(state.selectedCategory())
                || (action != ExternalMenuAction.UNEQUIP && model.entries().stream().noneMatch(entry -> entry.id().equals(id))))
            return CompletableFuture.completedFuture(ExternalMenuResult.rejected());
        boolean previewModel = action == ExternalMenuAction.PREVIEW_ADVANCED
                || action == ExternalMenuAction.PREVIEW && gg.fotia.cosmetic.gui.config.ExternalMenuConfig.spawnCategory(state.selectedCategory());
        if (previewModel && registration.provider().upgradedEntries(player, state.selectedCategory()).isEmpty())
            return CompletableFuture.completedFuture(ExternalMenuResult.rejected());
        Object token = new Object(); UUID uuid = player.getUniqueId(); busy.put(uuid, token);
        var result = new CompletableFuture<ExternalMenuResult>();
        try {
            registration.provider().perform(player, state.selectedCategory(), id, action).whenComplete((value, error) -> dispatch(() -> {
                busy.remove(uuid, token);
                if (providers.get(content.get().menu().external().provider()) != registration) result.complete(ExternalMenuResult.rejected());
                else if (error != null) result.completeExceptionally(error);
                else result.complete(value == null ? ExternalMenuResult.rejected() : value);
            }, result));
        } catch (RuntimeException | LinkageError error) {
            busy.remove(uuid, token); result.completeExceptionally(error);
        }
        return result;
    }

    void quit(UUID uuid) { history.remove(uuid); busy.remove(uuid); }
    void clearHistory() { history.clear(); }
    @EventHandler public void disabled(PluginDisableEvent event) {
        new HashMap<>(providers).forEach((id, registration) -> { if (registration.owner() == event.getPlugin()) remove(id, registration); });
    }
    private void remove(String id, Registration registration) {
        if (!providers.remove(id, registration)) return;
        try { registration.subscription().close(); } catch (Exception error) { plugin.getLogger().warning("外部菜单监听清理失败: " + error.getMessage()); }
        failed.remove(id); history.clear();
        if (!closed) Bukkit.getOnlinePlayers().forEach(player -> refresh.accept(player.getUniqueId()));
    }
    private void dispatch(Runnable action) { dispatch(action, null); }
    private void dispatch(Runnable action, CompletableFuture<ExternalMenuResult> response) {
        if (closed || !plugin.isEnabled()) { if (response != null) response.complete(ExternalMenuResult.rejected()); return; }
        if (Bukkit.isPrimaryThread()) action.run(); else Bukkit.getScheduler().runTask(plugin, action);
    }
    private static void primary() { if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Menu access requires the server thread"); }
    @Override public void close() {
        primary(); closed = true;
        new HashMap<>(providers).forEach(this::remove);
        history.clear(); busy.clear(); HandlerList.unregisterAll(this);
    }
}
