package gg.fotia.cosmetic.gui;

import gg.fotia.vision.api.FotiaVisionPanelItems;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.inventory.Inventory;

final class WardrobePanelItems implements FotiaVisionPanelItems {
    private final CosmeticMenuService menus;

    WardrobePanelItems(CosmeticMenuService menus) { this.menus = menus; }

    static void install(org.bukkit.plugin.Plugin plugin, CosmeticMenuService menus) {
        var services=plugin.getServer().getServicesManager();
        services.register(FotiaVisionPanelItems.class,new WardrobePanelItems(menus),plugin,org.bukkit.plugin.ServicePriority.Normal);
        services.register(gg.fotia.vision.api.FotiaVisionMenuSwitch.class,(player,vision)->{
            if (!vision || !(player.getOpenInventory().getTopInventory().getHolder() instanceof CosmeticMenuHolder holder)) return false;
            var state=holder.state();
            if (state.view()!=MenuView.WEAPONS && (state.view()!=MenuView.MAIN || state.sets())) return false;
            player.closeInventory();
            menus.wardrobeTab(player,state.view()==MenuView.WEAPONS ? "weapons" : "apparel");
            return true;
        },plugin,org.bukkit.plugin.ServicePriority.Normal);
    }
    @Override public boolean supports(Inventory inventory) {
        return inventory.getHolder() instanceof CosmeticMenuHolder;
    }
    @Override public java.util.Map<String,String> fields(Inventory inventory, int slot) {
        var holder = (CosmeticMenuHolder) inventory.getHolder();
        var state = holder.state();
        if (slot < 0 && holder.effects != null) return holder.effects.globals;
        if (holder.trimPage != null) {
            if (slot < 0) return holder.trimPage.globals();
            var fields = holder.trimPage.fields(slot, holder.action(slot));
            if (!fields.isEmpty()) return fields;
        }
        if (slot >= 0) {
            var action = holder.action(slot);
            if (action instanceof MenuAction.SelectExternal effect) return java.util.Map.of("id", effect.id());
            String id = action instanceof MenuAction.SelectLegendary item ? item.itemId()
                    : action instanceof MenuAction.SelectExternalCategory category ? category.id() : null;
            return id == null ? java.util.Map.of() : java.util.Map.of("id", id, "selected", Boolean.toString(id.equals(state.selectedCategory())));
        }
        String section = switch (state.view()) {
            case MAIN -> state.sets() ? "sets" : "apparel";
            case WEAPONS -> "weapons";
            case LEGENDARY -> "legendary";
            case EFFECTS -> "effects";
        };
        return java.util.Map.of("wardrobe_section", section);
    }

    @Override public List<Entry> entries(Inventory inventory, int offset, int limit) {
        var effects = ((CosmeticMenuHolder) inventory.getHolder()).effects;
        if (effects == null) return null;
        if (offset < 0 || offset >= effects.size() || limit <= 0) return List.of();
        int end = offset + Math.min(limit, effects.size() - offset);
        var result = new ArrayList<Entry>(end - offset);
        for (int i = offset; i < end; i++) result.add(new Entry(effects.id(i), effects.icon(i)));
        return List.copyOf(result);
    }

    @Override public void clickEntry(org.bukkit.entity.Player player, Inventory inventory, int index, String id,
                                     org.bukkit.event.inventory.ClickType click) {
        if (!(player.getOpenInventory().getTopInventory().getHolder() instanceof CosmeticMenuHolder holder)
                || holder != inventory.getHolder() || holder.effects == null
                || index < 0 || index >= holder.effects.size() || !holder.effects.id(index).equals(id)) return;
        menus.handle(player, holder, new MenuAction.SelectExternal(id), click);
    }
    @Override public org.bukkit.inventory.ItemStack preview(Inventory inventory, int slot) {
        var page = ((CosmeticMenuHolder) inventory.getHolder()).trimPage;
        return page == null ? null : page.preview(slot);
    }
    @Override public String role(Inventory inventory, int slot) {
        var holder = (CosmeticMenuHolder) inventory.getHolder();
        var action = holder.action(slot);
        if (action instanceof MenuAction.Trim trim) return switch (trim.kind()) {
            case SETS -> "trim-sets";
            case TRIMS -> "trim-patterns";
            case SLOT -> "category";
            case APPLY -> "primary";
            case PATTERN, COLOR -> "entry";
        };
        if (action instanceof MenuAction.Back || action instanceof MenuAction.BackToMain) return "back";
        if (action instanceof MenuAction.SelectLegendary || action instanceof MenuAction.SelectExternalCategory) return "category";
        if (holder.state().trimming() && holder.state().set().trim().colors()
                && (action instanceof MenuAction.OwnedFilter || action instanceof MenuAction.QualityFilter)) return "hidden";
        if (action instanceof MenuAction.OwnedFilter) return "filter";
        if (action instanceof MenuAction.QualityFilter) return "quality";
        if (action instanceof MenuAction.PreviousPage) return "prev";
        if (action instanceof MenuAction.NextPage) return "next";
        if (action instanceof MenuAction.Unequip) return "clear";
        if (action instanceof MenuAction.PreviousWeaponTypePage) return "typePrev";
        if (action instanceof MenuAction.NextWeaponTypePage) return "typeNext";
        if (slot == holder.informationSlot) return "status";
        return "entry";
    }
    @Override public List<Integer> slots(Inventory inventory) {
        var holder = (CosmeticMenuHolder) inventory.getHolder();
        var categories = new ArrayList<Integer>();
        var items = new ArrayList<Integer>();
        var controls = new ArrayList<Integer>();
        var legendary=new java.util.HashSet<String>();
        var trims = new java.util.HashSet<MenuAction.Trim>();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (slot==holder.informationSlot) { items.add(slot);continue; }
            var action = holder.action(slot);
            if (action == null || action instanceof MenuAction.SelectSection || action instanceof MenuAction.Close
                    || action instanceof MenuAction.OpenWeapons) continue;
            if (holder.state().sets() && (action instanceof MenuAction.SelectCategory
                    || action instanceof MenuAction.PreviousWeaponTypePage || action instanceof MenuAction.NextWeaponTypePage)) continue;
            if (action instanceof MenuAction.Trim trim) {
                if (!trims.add(trim)) continue;
                switch (trim.kind()) {
                    case SLOT -> categories.add(slot);
                    case PATTERN, COLOR -> items.add(slot);
                    default -> controls.add(slot);
                }
                continue;
            }
            if (action instanceof MenuAction.SelectLegendary item && !legendary.add(item.itemId())) continue;
            if (action instanceof MenuAction.SelectExternalCategory || action instanceof MenuAction.SelectCategory
                    || action instanceof MenuAction.SelectWeapon) categories.add(slot);
            else if (action instanceof MenuAction.SelectExternal || action instanceof MenuAction.SelectLegendary
                    || action instanceof MenuAction.SelectSet || action instanceof MenuAction.SelectCosmetic) items.add(slot);
            else controls.add(slot);
        }
        if (holder.trimPage != null) categories.sort(java.util.Comparator.comparingInt(slot ->
                WardrobeTrims.partOrder(((MenuAction.Trim) holder.action(slot)).id())));
        categories.addAll(items);
        categories.addAll(controls);
        return categories;
    }
}
