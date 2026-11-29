package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.config.ContentSnapshot;
import java.util.List;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 导航的顺序、名称、图标和目标均来自箱子菜单使用的分类定义。 */
final class WardrobeNavigation {
    static final int ROWS = 7;
    private ContentSnapshot source;
    private MenuView section;
    private String locale = "";
    private List<CosmeticMenuData.Category> categories = List.of();
    private int selected;
    private final ItemStack[] icons = new ItemStack[ROWS];

    void sync(ContentSnapshot c, Player p, MenuView view) {
        String language = c.locales().localeOf(p);
        if (source == c && section == view && locale.equals(language)) return;
        String old = section == view ? id() : "";
        source = c; section = view; locale = language;
        categories = CosmeticMenuData.categories(c, view).stream().filter(g -> g.target() != null).toList();
        selected = 0;
        for (int i = 0; i < categories.size(); i++) if (categories.get(i).id().equals(old)) { selected = i; break; }
        buildIcons(p);
    }

    private void buildIcons(Player p) {
        var factory = new MenuItemFactory(() -> source);
        for (int i = 0; i < ROWS; i++) {
            var group = row(i);
            icons[i] = group == null ? null :
                    factory.build(p, i == selected % ROWS ? group.selected() : group.unselected(), null, MenuAppearance.categoryText(source,p,group), Map.of()).orElse(null);
        }
    }
    ItemStack icon(int i) { return i >= 0 && i < ROWS ? icons[i] : null; }
    private CosmeticMenuData.Category row(int i) {
        int index = selected / ROWS * ROWS + i;
        return i >= 0 && i < ROWS && index < categories.size() ? categories.get(index) : null;
    }
    boolean select(Player p, int row) {
        if (row(row) == null) return false;
        selected = selected / ROWS * ROWS + row;
        buildIcons(p);
        return true;
    }
    boolean advance(Player p, int direction) {
        int page = selected / ROWS + direction;
        if (page < 0 || page * ROWS >= categories.size()) return false;
        selected = page * ROWS; buildIcons(p);
        return true;
    }
    MenuState state() {
        return categories.isEmpty() ? null : CosmeticMenuData.select(CosmeticMenuData.initial(source, section), id());
    }
    String id() { return categories.isEmpty() ? "" : categories.get(selected).id(); }
    String title(Player p) { return categories.isEmpty() ? "" : WardrobeCatalog.category(source, p, section, id()); }

    void appendSelection(List<String> args) {
        for (int i = 0; i < ROWS; i++) args.add(row(i) != null && i == selected % ROWS ? "1" : "0");
        for (int i = 0; i < ROWS; i++) args.add(row(i) == null ? "0" : "1");
    }

    void append(List<String> args, Player p) {
        args.add(selected >= ROWS ? "‹" : "");
        args.add((selected / ROWS + 1) * ROWS < categories.size() ? "›" : "");
        for (int i = 0; i < ROWS; i++) {
            var group = row(i);
            boolean active = group != null && i == selected % ROWS;
            args.add(group == null ? "" : WardrobeCatalog.category(source, p, section, group.id()));
            args.add(group == null ? "" : String.valueOf((char)(active ? 0xE732 : 0xE730)));
            args.add(group == null ? "" : String.valueOf((char)(active ? 0xE733 : 0xE731)));
        }
    }
}
