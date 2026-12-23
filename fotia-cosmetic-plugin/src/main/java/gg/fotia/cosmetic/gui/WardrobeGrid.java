package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.vision.api.FotiaVisionLabels;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 每页 24 个实际穿戴外观。点击按页版本和槽位校验，不接收客户端提供的物品 ID。 */
final class WardrobeGrid {
    static final int SIZE = 24;
    final String token = UUID.randomUUID().toString();
    final WardrobeCatalog catalog = new WardrobeCatalog();
    MenuView section = MenuView.MAIN;
    WardrobeCatalog.Filter filter = WardrobeCatalog.Filter.ALL;
    final WardrobeNavigation navigation = new WardrobeNavigation();
    String query = "";
    String equipped;
    int page, revision;
    boolean busy;
    private List<WardrobeCatalog.Entry> matches = List.of(), window = List.of();
    private final ItemStack[] appearances = new ItemStack[SIZE];
    private List<String> previous = List.of();

    String[] project(ContentSnapshot c, PlayerCosmeticSnapshot profile, Player p) {
        navigation.sync(c, p, section);
        String category = navigation.id();
        var results = category.isEmpty() ? List.<WardrobeCatalog.Entry>of() : catalog.find(c, profile, p, section, filter, category, query);
        page = Math.clamp(page, 0, Math.max(0, (results.size() - 1) / SIZE));
        int start = page * SIZE;
        var nextWindow = results.subList(start, Math.min(results.size(), start + SIZE));
        boolean rebound = results != matches || !nextWindow.equals(window);
        if (rebound) {
            window = nextWindow;
            for (int i = 0; i < SIZE; i++) {
                var entry = at(i);
                appearances[i] = entry == null ? null : c.itemFactory().build(entry.definition().visualItem(), p).orElse(null);
                if (entry != null) MenuUpgrade.append(c, p, profile, entry.definition(), appearances[i]);
            }
        }
        matches = results;
        String filterText = switch(filter) {
            case ALL -> label(c, p, "all-styles", "All styles");
            case OWNED -> local(c, p, "skin-ownership.owned");
            case UPGRADED -> local(c, p, OwnershipFilter.UPGRADED.languageKey());
            case EQUIPPED -> label(c, p, "wearing", "Equipped");
        };
        String categoryText = navigation.title(p);
        MenuState part = navigation.state();
        equipped = part == null ? null : CosmeticMenuData.selected(profile, part.target(c));
        var out = new ArrayList<String>(10 + SIZE * 5);
        java.util.Collections.addAll(out, token, (page + 1) + " / " + pages(), filterText, categoryText,
                section == MenuView.MAIN ? "◆" : "", section == MenuView.WEAPONS ? "◆" : "",
                FotiaVisionLabels.fit(query, 22), Integer.toString(results.size()), "",
                window.isEmpty() ? label(c, p, "no-matches", "No matches") : "");
        String ownedText = local(c, p, "skin-ownership.owned");
        String lockedText = local(c, p, "skin-ownership.unowned");
        String wearingText = label(c, p, "wearing", "Equipped");
        for (int i = 0; i < SIZE; i++) {
            var e = at(i);
            boolean worn = e != null && e.definition().id().equals(CosmeticMenuData.selected(profile, e.definition().target()));
            boolean owned = e != null && SetMenuData.owned(profile, e.definition().id());
            int frame = e == null ? 5 : worn ? 3 : owned ? 0 : 7;
            int hover = e == null ? 5 : worn ? 4 : owned ? 1 : 8;
            String name = e == null ? "" : e.name();
            java.util.Collections.addAll(out, glyph(frame), glyph(hover), name, name,
                    e == null ? "" : worn ? wearingText : owned ? ownedText : lockedText);
        }
        out.add(label(c, p, "remove-slot", "Remove {part}").replace("{part}", categoryText));
        out.add(glyphAt(equipped == null ? 0xE740 : 0xE741));
        out.add(glyphAt(equipped == null ? 0xE740 : 0xE742));
        out.add(label(c, p, section == MenuView.MAIN ? "body-slots" : "weapon-types", "Slots"));
        navigation.append(out, p);
        out.add(page > 0 ? "1" : "0");
        out.add(page + 1 < pages() ? "1" : "0");
        navigation.appendSelection(out);
        if (!rebound && out.equals(previous)) return null;
        previous = List.copyOf(out);
        out.set(8, Integer.toString(++revision));
        return out.toArray(String[]::new);
    }

    private static String glyphAt(int number) { return String.valueOf((char) number); }
    private static String glyph(int index) { return String.valueOf((char)(0xE700 + index)); }
    int pages() { return Math.max(1, (matches.size() + SIZE - 1) / SIZE); }
    void resetPage() { page = 0; }
    void turn(int requested) { page = Math.clamp(requested, 0, pages() - 1); }
    WardrobeCatalog.Entry at(int slot) { return slot >= 0 && slot < window.size() ? window.get(slot) : null; }

    ItemStack item(String key) {
        if (key.startsWith("nav-")) return navigation.icon(integer(key.substring(4), -1));
        if (!key.startsWith("slot-")) return null;
        int i = integer(key.substring(5), -1);
        return i >= 0 && i < SIZE ? appearances[i] : null;
    }
    static int integer(String text, int fallback) {
        try { return Integer.parseInt(text); }
        catch (NumberFormatException invalid) { return fallback; }
    }
    static String label(ContentSnapshot c, Player p, String key, String fallback) {
        return gg.fotia.translator.bridge.PaperTranslatorBridge.text("fotiavision", c.locales().localeOf(p), "playerhub." + key, fallback);
    }
    private static String local(ContentSnapshot c, Player p, String key) {
        return PlainTextComponentSerializer.plainText().serialize(c.locales().component(p, key));
    }
}
