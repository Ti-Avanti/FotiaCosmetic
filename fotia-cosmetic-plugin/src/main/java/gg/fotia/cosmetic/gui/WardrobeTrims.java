package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.ArmorTrimProfile;
import gg.fotia.cosmetic.trim.ArmorTrimCatalog;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;

/** 当前真实菜单的只读投影。颜色预览不改动玩家背包。 */
final class WardrobeTrims {
    private final TrimMenuState trim;
    private final Map<String, String> globals;
    private final Map<Integer, Map<String, String>> entries = new HashMap<>();
    private final Map<Integer, ItemStack> previews = new HashMap<>();

    WardrobeTrims(MenuState state, ArmorTrimProfile profile, int count, int capacity) {
        trim = state.set().trim();
        globals = Map.of(
                "wardrobe_section", "sets",
                "trim_page", trim.colors() ? "colors" : "patterns",
                "trim_slot", trim.slot().name().toLowerCase(Locale.ROOT),
                "trim_pattern", trim.pattern(),
                "trim_draft", trim.color(),
                "trim_owned", Boolean.toString(trim.colors() && profile.owns(trim.pattern(), System.currentTimeMillis())),
                "page", Integer.toString(state.page() + 1),
                "pages", Integer.toString(CosmeticMenuData.pages(count, capacity)),
                "entries", Integer.toString(count),
                "panel_capacity", Integer.toString(capacity));
    }

    void pattern(int slot, String id, boolean owned, boolean worn) {
        entries.put(slot, Map.of("id", id, "owned", Boolean.toString(owned), "worn", Boolean.toString(worn)));
    }

    void color(int slot, String id, boolean worn, ArmorTrimCatalog.Pattern pattern, ArmorTrimCatalog.Color color) {
        entries.put(slot, Map.of("id", id, "chosen", Boolean.toString(id.equals(trim.color())), "worn", Boolean.toString(worn)));
        Material armor = switch (trim.slot()) {
            case HEAD -> Material.IRON_HELMET;
            case CHEST -> Material.IRON_CHESTPLATE;
            case LEGS -> Material.IRON_LEGGINGS;
            case FEET -> Material.IRON_BOOTS;
            default -> throw new IllegalStateException("Unsupported armor slot: " + trim.slot());
        };
        var item = new ItemStack(armor);
        item.editMeta(ArmorMeta.class, meta -> meta.setTrim(new ArmorTrim(color.value(), pattern.value())));
        previews.put(slot, item);
    }

    Map<String, String> globals() { return globals; }

    Map<String, String> fields(int slot, MenuAction action) {
        if (action instanceof MenuAction.Trim button && button.kind() == MenuAction.Trim.Kind.SLOT)
            return Map.of("id", button.id(), "selected", Boolean.toString(trim.slot().name().equalsIgnoreCase(button.id())));
        return entries.getOrDefault(slot, Map.of());
    }

    ItemStack preview(int slot) { return previews.get(slot); }

    static int partOrder(String id) {
        return switch (id) { case "head" -> 0; case "chest" -> 1; case "legs" -> 2; case "feet" -> 3; default -> 4; };
    }
}
