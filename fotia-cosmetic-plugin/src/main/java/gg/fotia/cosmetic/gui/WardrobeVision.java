package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.profile.ProfileManager;
import gg.fotia.vision.api.FotiaVisionMenus;
import gg.fotia.vision.api.FotiaVisionPreviewItems;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;

final class WardrobeVision implements FotiaVisionPreviewItems {
    static final String SCREEN = "wardrobe";
    private final Plugin plugin;
    private final Supplier<ContentSnapshot> content;
    private final ProfileManager profiles;
    private final CosmeticMenuService menus;
    private final Map<UUID, WardrobeGrid> views = new HashMap<>();

    WardrobeVision(Plugin plugin, Supplier<ContentSnapshot> content, ProfileManager profiles, CosmeticMenuService menus) {
        this.plugin = plugin;
        this.content = content;
        this.profiles = profiles;
        this.menus = menus;
        var services = plugin.getServer().getServicesManager();
        services.register(FotiaVisionPreviewItems.class, this, plugin, ServicePriority.Normal);
    }

    boolean open(Player p,String tab) {
        var v = new WardrobeGrid();
        if (tab.equals("weapons")) v.section=MenuView.WEAPONS;
        if (tab.equals("spawn") || tab.equals("sets") || tab.equals("effects") || tab.equals("legendary")) { detail(p,v,tab); return true; }
        initialFilter(v);
        views.put(p.getUniqueId(), v);
        if (display(p, v)) return true;
        forget(p.getUniqueId());
        return false;
    }

    private void initialFilter(WardrobeGrid v) {
        v.filter = CosmeticMenuData.defaultOwnership(content.get(), v.section) == OwnershipFilter.OWNED
                ? WardrobeCatalog.Filter.OWNED : WardrobeCatalog.Filter.ALL;
    }
    private boolean display(Player p, WardrobeGrid v) {
        var profile = profiles.onlineSnapshot(p.getUniqueId()).orElse(null);
        if (profile == null) return false;
        String[] arguments = v.project(content.get(), profile, p);
        return arguments == null || FotiaVisionMenus.tryOpen(plugin, p, SCREEN, arguments);
    }
    private FotiaVisionMenus vision() { return plugin.getServer().getServicesManager().load(FotiaVisionMenus.class); }
    private boolean showing(Player p, WardrobeGrid v) {
        if (v == null || !p.isOnline()) return false;
        var service = vision();
        if (service == null || !service.isShowing(p, plugin.getName(), SCREEN, v.token)) return false;
        if (p.hasPermission("fotiacosmetic.use")) return true;
        service.closeIfShowing(p, plugin.getName(), SCREEN, v.token);
        forget(p.getUniqueId());
        return false;
    }
    @Override public ItemStack preview(Player p, String key) {
        var v = views.get(p.getUniqueId());
        if (v == null || !p.hasPermission("fotiacosmetic.use") || !key.startsWith(v.token + "/")) return null;
        return v.item(key.substring(v.token.length() + 1));
    }
    void forget(UUID id) { views.remove(id); }
    void clear() { views.clear(); }
    boolean refresh(Player p) {
        var v = views.get(p.getUniqueId());
        return showing(p, v) && display(p, v);
    }

    void act(Player p, String token, String command) {
        var v = views.get(p.getUniqueId());
        if (v == null || !v.token.equals(token) || !showing(p, v) || v.busy) return;
        int delimiter = command.lastIndexOf('@');
        if (delimiter < 1 || WardrobeGrid.integer(command.substring(delimiter + 1), -1) != v.revision) return;
        String action = command.substring(0, delimiter);
        if (action.startsWith("wear-") || action.startsWith("off-")) {
            int slot = WardrobeGrid.integer(action.substring(action.indexOf('-') + 1), -1);
            var entry = v.at(slot);
            if (entry != null) apply(p, v, entry, action.startsWith("off-"));
            return;
        }
        if (action.startsWith("part-")) {
            if (v.navigation.select(p, WardrobeGrid.integer(action.substring(5), -1))) {
                v.resetPage();
                display(p, v);
            }
            return;
        }
        var c = content.get();
        switch (action) {
            case "prev", "next" -> v.turn(v.page + (action.equals("prev") ? -1 : 1));
            case "search" -> {
                String input = vision().committedInput(p, plugin.getName(), SCREEN, token, "search-field");
                if (input == null) return;
                v.query = input.strip(); v.resetPage();
            }
            case "jump" -> {
                String input = vision().committedInput(p, plugin.getName(), SCREEN, token, "page-field");
                if (input == null) return;
                int page = WardrobeGrid.integer(input.strip(), 0);
                if (page < 1 || page > v.pages()) {
                    p.sendMessage(Component.text(WardrobeGrid.label(c, p, "page-range", "Page") + " 1–" + v.pages()));
                    return;
                }
                v.turn(page - 1);
            }
            case "filter" -> {
                v.filter = switch (v.filter) {
                    case ALL -> WardrobeCatalog.Filter.OWNED;
                    case OWNED -> MenuUpgrade.enabled(c) ? WardrobeCatalog.Filter.UPGRADED : WardrobeCatalog.Filter.EQUIPPED;
                    case UPGRADED -> WardrobeCatalog.Filter.EQUIPPED;
                    case EQUIPPED -> WardrobeCatalog.Filter.ALL;
                };
                v.resetPage();
            }
            case "nav-prev", "nav-next" -> {
                if (!v.navigation.advance(p, action.equals("nav-prev") ? -1 : 1)) return;
                v.resetPage();
            }
            case "remove-slot" -> { removeSlot(p, v); return; }
            case "apparel", "weapons" -> {
                v.section = action.equals("apparel") ? MenuView.MAIN : MenuView.WEAPONS;
                v.resetPage();
            }
            case "sets", "effects", "legendary", "spawn" -> { detail(p, v, action); return; }
            default -> { return; }
        }
        display(p, v);
    }

    private void detail(Player p, WardrobeGrid v, String action) {
        var c = content.get();
        if (action.equals("sets") && !SetMenuData.enabled(c)) {
            p.sendMessage(Component.text(WardrobeGrid.label(c, p, "sets-unavailable", "Sets are currently unavailable.")));
            return;
        }
        if (action.equals("effects") && !menus.external().available()) { c.locales().send(p, "external-menu.unavailable"); return; }
        switch (action) {
            case "sets" -> menus.openFocused(p, CosmeticMenuData.initial(c, MenuView.MAIN).setOverviewState());
            case "spawn" -> menus.openSpawn(p);
            case "effects" -> menus.open(p, CosmeticMenuData.initial(c, MenuView.EFFECTS));
            case "legendary" -> menus.openLegendary(p, "");
        }
    }

    private void removeSlot(Player p, WardrobeGrid v) {
        var c = content.get();
        var profile = profiles.onlineSnapshot(p.getUniqueId()).orElse(null);
        var state = v.navigation.state();
        if (profile == null || state == null) return;
        String worn = CosmeticMenuData.selected(profile, state.target(c));
        if (worn == null) {
            p.sendMessage(Component.text(WardrobeGrid.label(c, p, "slot-empty", "{part} is empty").replace("{part}", v.navigation.title(p))));
            return;
        }
        if (!worn.equals(v.equipped)) { display(p, v); return; }
        mutate(p, v, state, worn, true);
    }

    private void apply(Player p, WardrobeGrid v, WardrobeCatalog.Entry selected, boolean remove) {
        var c = content.get();
        var profile = profiles.onlineSnapshot(p.getUniqueId()).orElse(null);
        if (profile == null) return;
        var d = selected.definition();
        if (!SetMenuData.owned(profile, d.id())) { c.locales().send(p, "feedback.locked"); return; }
        if (CosmeticMenuData.hidden(c, p, d.target())) { c.locales().send(p, "cosmetic.hidden.action"); return; }
        boolean currentlyWorn = d.id().equals(CosmeticMenuData.selected(profile, d.target()));
        if (remove != currentlyWorn) return;
        mutate(p, v, selected.state(), d.id(), remove);
    }

    private void mutate(Player p, WardrobeGrid v, MenuState state, String id, boolean remove) {
        v.busy = true;
        menus.futureApply(p, state, id, remove).whenComplete((result, error) -> {
            if (!plugin.isEnabled()) return;
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                v.busy = false;
                if (!p.isOnline()) return;
                if (error != null) content.get().locales().send(p, "feedback.storage-error");
                else menus.sendResult(p, result, !remove, state);
                if (showing(p, v)) display(p, v);
            });
        });
    }
}
