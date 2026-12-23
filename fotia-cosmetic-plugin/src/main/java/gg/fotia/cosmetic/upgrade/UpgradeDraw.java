package gg.fotia.cosmetic.upgrade;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.catalog.CosmeticCatalog;
import gg.fotia.cosmetic.upgrade.UpgradePlan.Kind;
import gg.fotia.cosmetic.upgrade.UpgradePlan.Pool;

import java.util.List;
import java.util.random.RandomGenerator;

/** 预览和执行共享同一份候选列表。只有 draw 消耗随机数，替补目标不再触发自己的替补或补偿。 */
public record UpgradeDraw(Pool main, List<Target> targets, List<Target> choices, List<String> commands) {
    public record Target(String id, Pool pool) {}

    public enum Stage {
        MAIN_UPGRADE, MAIN_GRANT, SUBSTITUTE_UPGRADE, SUBSTITUTE_GRANT, SUBSTITUTE_MIXED,
        COMPENSATION, COMPLETE, NONE
    }

    public static UpgradeDraw prepare(CosmeticCatalog catalog, PlayerCosmeticSnapshot profile,
                                      UpgradeGroup group, long now) {
        Pool main = UpgradePlan.pool(catalog, profile, group, now);
        if (!main.complete()) return new UpgradeDraw(main, List.of(), List.of(), List.of());

        var rule = group.substitute();
        var targets = rule.targets().stream().map(id -> new Target(id,
                UpgradePlan.pool(catalog, profile, catalog.upgradeGroups().get(id), now))).toList();
        var upgrades = targets.stream().filter(t -> !t.pool().owned().isEmpty()).toList();
        List<Target> choices;
        if (rule.preferUpgrade() && !upgrades.isEmpty()) {
            // 多个组可进阶时先等概率选组，组内时装数量不影响组权重，ORDERED 也不抢占。
            choices = upgrades;
        } else {
            var available = targets.stream().filter(t -> t.pool().selectable());
            choices = (rule.mode() == UpgradeGroup.Mode.ORDERED ? available.limit(1) : available).toList();
        }
        return new UpgradeDraw(main, targets, choices, group.compensation());
    }

    public Stage stage() {
        if (!main.owned().isEmpty()) return Stage.MAIN_UPGRADE;
        if (!main.grants().isEmpty()) return Stage.MAIN_GRANT;
        if (!choices.isEmpty()) {
            long upgrades = choices.stream().filter(t -> !t.pool().owned().isEmpty()).count();
            if (upgrades == choices.size()) return Stage.SUBSTITUTE_UPGRADE;
            return upgrades == 0 ? Stage.SUBSTITUTE_GRANT : Stage.SUBSTITUTE_MIXED;
        }
        if (!main.complete() || targets.stream().anyMatch(t -> !t.pool().complete())) return Stage.NONE;
        return commands.isEmpty() ? Stage.COMPLETE : Stage.COMPENSATION;
    }

    public UpgradePlan draw(String groupId, RandomGenerator random) {
        return switch (stage()) {
            case MAIN_UPGRADE, MAIN_GRANT -> pick(main, random);
            case SUBSTITUTE_UPGRADE, SUBSTITUTE_GRANT, SUBSTITUTE_MIXED ->
                    pick(choices.get(random.nextInt(choices.size())).pool(), random);
            case COMPENSATION -> new UpgradePlan(Kind.COMPENSATION, groupId, 0, commands);
            case COMPLETE -> new UpgradePlan(Kind.COMPLETE, groupId);
            case NONE -> new UpgradePlan(Kind.NONE, groupId);
        };
    }

    private static UpgradePlan pick(Pool pool, RandomGenerator random) {
        if (!pool.owned().isEmpty())
            return new UpgradePlan(Kind.UPGRADED, pool.owned().get(random.nextInt(pool.owned().size())));
        return pool.grants().get(random.nextInt(pool.grants().size()));
    }
}
