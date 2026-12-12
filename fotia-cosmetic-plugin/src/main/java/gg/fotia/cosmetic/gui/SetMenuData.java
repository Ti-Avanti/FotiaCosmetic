package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.MenuConfig;
import gg.fotia.cosmetic.gui.config.SetMenuConfig;
import gg.fotia.cosmetic.sets.CosmeticSetDefinition;
import java.time.Instant;
import java.util.*;

/** 两种界面统一使用真实成员、有效期、筛选与进度计算。 */
final class SetMenuData {
    private SetMenuData() { }
    static boolean enabled(ContentSnapshot c) { return c.setMenu() != null && c.setMenu().enabled(); }
    static MenuConfig layout(ContentSnapshot c, MenuState state) {
        return state.sets() && enabled(c) ? (state.setDetail() ? c.setMenu().detail() : c.setMenu().list()) : c.menu();
    }
    static List<CosmeticMenuData.Category> categories(ContentSnapshot c) {
        var values = new ArrayList<CosmeticMenuData.Category>();
        c.menu().categories().values().forEach(v -> values.add(new CosmeticMenuData.Category(v.id(),
                gg.fotia.cosmetic.catalog.CosmeticTargets.parse(v.target()), v.selected(), v.unselected())));
        if (enabled(c)) values.add(Math.min(values.size(), c.setMenu().categoryPosition()),
                new CosmeticMenuData.Category(SetMenuConfig.CATEGORY_ID, null, c.setMenu().selected(), c.setMenu().unselected()));
        return List.copyOf(values);
    }
    static List<CosmeticDefinition> members(ContentSnapshot c, String setId) {
        if (!enabled(c) || c.sets() == null) return List.of();
        return c.sets().find(setId).stream().flatMap(d -> d.members().stream()).map(c.catalog()::find)
                .flatMap(Optional::stream).filter(CosmeticDefinition::obtainable).toList();
    }
    static Optional<CosmeticDefinition> member(ContentSnapshot c, String setId, String memberId) {
        return members(c, setId).stream().filter(d -> d.id().equals(memberId)).findFirst();
    }
    static boolean owned(PlayerCosmeticSnapshot p, String id) {
        return p.ownedCosmetics().contains(id) && p.expiresAt(id).map(t -> t.isAfter(Instant.now())).orElse(true);
    }
    static long nextExpiration(PlayerCosmeticSnapshot p, long now) {
        // 在线快照只在资料发布时更新；界面必须自行跨过期限，不能等待下一次后台清理。
        return java.util.stream.LongStream.concat(p.cosmeticExpirations().values().stream().mapToLong(Instant::toEpochMilli),
                p.armorTrims().patterns().values().stream().mapToLong(Long::longValue))
                .filter(time -> time > now).min().orElse(Long.MAX_VALUE);
    }
    static List<CosmeticDefinition> entries(ContentSnapshot c, PlayerCosmeticSnapshot p, MenuState state) {
        var filter = CosmeticMenuData.showUnowned(c, state) ? state.ownership() : OwnershipFilter.OWNED;
        return members(c, state.set().id()).stream().filter(d -> filter.matches(owned(p, d.id())))
                .filter(d -> MenuRarity.matches(state, d.rarity())).toList();
    }
    static List<CosmeticSetDefinition> covers(ContentSnapshot c, PlayerCosmeticSnapshot p, MenuState state) {
        if (!enabled(c) || c.sets() == null) return List.of();
        var filter = CosmeticMenuData.showUnowned(c, state) ? state.ownership() : OwnershipFilter.OWNED;
        return c.sets().definitions().stream()
                .filter(d -> MenuRarity.matches(state, d.rarity()))
                .filter(d -> {
                    var members = members(c, d.id());
                    return !members.isEmpty() && (filter == OwnershipFilter.ALL
                            || filter.matches(members.stream().anyMatch(m -> owned(p, m.id()))));
                })
                .sorted(Comparator.comparingInt((CosmeticSetDefinition d) -> MenuRarity.catalog(c).rank(d.rarity()))
                        .thenComparingInt(CosmeticSetDefinition::sortOrder).thenComparing(CosmeticSetDefinition::id)).toList();
    }
    static Map<String, String> progress(ContentSnapshot c, PlayerCosmeticSnapshot p, String setId) {
        var members = members(c, setId);
        long owned = members.stream().filter(d -> owned(p, d.id())).count();
        long worn = members.stream().filter(d -> owned(p, d.id()) && d.id().equals(CosmeticMenuData.selected(p, d.target()))).count();
        return Map.of("owned", Long.toString(owned), "total", Integer.toString(members.size()), "wearing", Long.toString(worn));
    }
}
