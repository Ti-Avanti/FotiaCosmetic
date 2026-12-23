package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.MenuConfig;
import gg.fotia.cosmetic.gui.config.SetMenuConfig;
import gg.fotia.cosmetic.sets.CosmeticSetDefinition;
import java.time.Instant;
import java.util.*;
import java.util.function.Predicate;

/** 两种界面统一使用真实成员、有效期、筛选与进度计算。 */
final class SetMenuData {
    private SetMenuData() { }
    static boolean enabled(ContentSnapshot c) { return c.setMenu() != null && c.setMenu().enabled(); }
    static MenuConfig layout(ContentSnapshot c, MenuState state) {
        if (!state.sets() || !enabled(c)) return c.menu();
        if (state.setDetail()) return c.setMenu().detail();
        return state.insideSet() ? c.setMenu().children() : c.setMenu().list();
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
        return members(c, setId, null);
    }
    static List<CosmeticDefinition> members(ContentSnapshot c, String setId, PlayerCosmeticSnapshot profile) {
        if (!enabled(c) || c.sets() == null) return List.of();
        return c.sets().memberIds(setId).stream().map(c.catalog()::find)
                .flatMap(Optional::stream).filter(CosmeticDefinition::obtainable)
                .map(d -> CosmeticDefinition.appearance(d, profile)).filter(Objects::nonNull).toList();
    }
    static Optional<CosmeticDefinition> member(ContentSnapshot c, String setId, String memberId) {
        if (!enabled(c) || c.sets() == null) return Optional.empty();
        return c.sets().find(setId).filter(set -> set.members().contains(memberId))
                .flatMap(set -> c.catalog().find(memberId)).filter(CosmeticDefinition::obtainable);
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
        var filter = MenuFilterController.ownership(c, state, state.ownership());
        return members(c, state.set().id(), p).stream().filter(d -> filter.matches(p, d.id()))
                .filter(d -> MenuRarity.matches(state, d.rarity())).toList();
    }
    static boolean validPath(ContentSnapshot c, MenuState state) {
        if (!enabled(c) || c.sets() == null) return false;
        while (state.insideSet()) {
            var current = state.set();
            var parent = current.parent();
            if (parent == null || !parent.setOverview()) return false;
            if (c.sets().level(parent.set().id()).stream().noneMatch(d ->
                    d.id().equals(current.id()) && d.hasChildren() == current.children())) return false;
            state = parent;
        }
        return state.setOverview();
    }

    static Optional<MenuState> open(ContentSnapshot c, PlayerCosmeticSnapshot profile, MenuState state, String id) {
        if (!state.setOverview() || !validPath(c, state)) return Optional.empty();
        // 点击只重新校验当前封面，不重新计算并排序整页的收集状态。
        return c.sets().level(state.set().id()).stream().filter(d -> d.id().equals(id)).findFirst()
                .filter(coverFilter(c, profile, state))
                .map(d -> state.withSet(d.id(), d.hasChildren()));
    }

    static List<CosmeticSetDefinition> covers(ContentSnapshot c, PlayerCosmeticSnapshot p, MenuState state) {
        if (!state.setOverview() || !enabled(c) || c.sets() == null) return List.of();
        var covers = c.sets().level(state.set().id()).stream().filter(coverFilter(c, p, state));
        // 顶层沿用原有稀有度和排序，子级以对应父套装的 children 顺序为准。
        if (!state.insideSet()) covers = covers.sorted(Comparator
                .comparingInt((CosmeticSetDefinition d) -> MenuRarity.catalog(c).rank(d.rarity()))
                .thenComparingInt(CosmeticSetDefinition::sortOrder).thenComparing(CosmeticSetDefinition::id));
        return covers.toList();
    }

    private static Predicate<CosmeticSetDefinition> coverFilter(ContentSnapshot c, PlayerCosmeticSnapshot profile,
                                                               MenuState state) {
        var filter = MenuFilterController.ownership(c, state, state.ownership());
        return d -> MenuRarity.matches(state, d.rarity()) && visible(c, profile, d, filter);
    }

    private static boolean visible(ContentSnapshot c, PlayerCosmeticSnapshot profile,
                                   CosmeticSetDefinition set, OwnershipFilter filter) {
        // 已拥有与未拥有的子套装可以共用同一入口，任一子套装满足条件即可进入。
        for (var leaf : c.sets().leaves(set.id())) {
            var members = members(c, leaf.id(), profile);
            if (members.isEmpty()) continue;
            if (filter == OwnershipFilter.UNOWNED) {
                if (members.stream().noneMatch(m -> owned(profile, m.id()))) return true;
            } else if (filter == OwnershipFilter.ALL || members.stream().anyMatch(m -> filter.matches(profile, m.id()))) {
                return true;
            }
        }
        return false;
    }

    static Map<String, String> progress(ContentSnapshot c, PlayerCosmeticSnapshot p, String setId) {
        var members = members(c, setId, p);
        long owned = members.stream().filter(d -> owned(p, d.id())).count();
        long worn = members.stream().filter(d -> owned(p, d.id()) && d.id().equals(CosmeticMenuData.selected(p, d.target()))).count();
        return Map.of("owned", Long.toString(owned), "total", Integer.toString(members.size()), "wearing", Long.toString(worn));
    }
}
