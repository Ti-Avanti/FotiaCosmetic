package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.locale.CosmeticFeedback;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;

/** 可见目录的本地化索引。翻页和选择均复用索引，只为当前页构造实际物品。 */
final class WardrobeCatalog {
    enum Filter { ALL, OWNED, UPGRADED, EQUIPPED }
    record Entry(CosmeticDefinition definition, MenuState state, String name, String keywords) {}
    private ContentSnapshot content;
    private PlayerCosmeticSnapshot profile;
    private MenuView section;
    private String locale, indexedCategory;
    private long expires;
    private List<Entry> index = List.of();
    private String lastQuery, lastCategory;
    private Filter lastFilter;
    private List<Entry> matches = List.of();

    List<Entry> find(ContentSnapshot c, PlayerCosmeticSnapshot p, Player viewer, MenuView view,
                     Filter filter, String category, String query) {
        String language = c.locales().localeOf(viewer);
        long now = System.currentTimeMillis();
        if (c != content || p != profile || section != view || !category.equals(indexedCategory) || !language.equals(locale) || now >= expires) {
            var initial = CosmeticMenuData.initial(c, view).withOwnership(OwnershipFilter.ALL);
            var result = new ArrayList<Entry>();
            for (var group : CosmeticMenuData.categories(c, view)) {
                if (group.target() == null || !group.id().equals(category)) continue;
                MenuState state = CosmeticMenuData.select(initial, group.id());
                for (var d : CosmeticMenuData.entries(c, p, state)) {
                    String title = PlainTextComponentSerializer.plainText().serialize(CosmeticFeedback.name(c, language, d));
                    result.add(new Entry(d, state, title, normalize(title + " " + d.id() + " " + d.icon().id())));
                }
            }
            result.sort(Comparator.comparing(entry -> !SetMenuData.owned(p, entry.definition().id())));
            index = List.copyOf(result);
            content = c; profile = p; section = view; locale = language; indexedCategory = category;
            expires = SetMenuData.nextExpiration(p, now);
            lastFilter = null;
        }
        String needle = normalize(query);
        if (lastFilter == filter && category.equals(lastCategory) && needle.equals(lastQuery)) return matches;
        var words = needle.isEmpty() ? List.<String>of() : List.of(needle.split("\\s+"));
        matches = index.stream().filter(e -> category.isEmpty() || category.equals(e.state().selectedCategory()))
                .filter(e -> switch (filter) {
                    case ALL -> true;
                    case OWNED -> SetMenuData.owned(p, e.definition().id());
                    case UPGRADED -> OwnershipFilter.UPGRADED.matches(p, e.definition().id());
                    case EQUIPPED -> e.definition().id().equals(CosmeticMenuData.selected(p, e.definition().target()));
                }).filter(e -> words.stream().allMatch(e.keywords()::contains)).toList();
        lastFilter = filter; lastCategory = category; lastQuery = needle;
        return matches;
    }

    static String category(ContentSnapshot c, Player p, MenuView section, String id) {
        return CosmeticMenuData.categories(c, section).stream().filter(g -> g.id().equals(id)).findFirst().map(g -> {
            var style = g.unselected();
            var variables=MenuAppearance.categoryText(c,p,g);
            if (style.nameKey() != null && !style.nameKey().isBlank()) return PlainTextComponentSerializer.plainText().serialize(c.locales().component(c.locales().localeOf(p),style.nameKey(),variables,Map.of()));
            if (style.name() != null && !style.name().isBlank()) {
                String value=style.name();
                for (var entry:variables.entrySet()) value=value.replace("{"+entry.getKey()+"}",entry.getValue());
                return PlainTextComponentSerializer.plainText().serialize(c.locales().parse(value));
            }
            return g.id();
        }).orElse(id);
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).strip();
    }
}
