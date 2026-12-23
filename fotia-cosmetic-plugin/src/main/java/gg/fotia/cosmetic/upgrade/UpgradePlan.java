package gg.fotia.cosmetic.upgrade;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.catalog.CosmeticCatalog;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.command.GrantDeadlineParser;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

/** 一次指令只产生一个结果。版本冲突后使用新资料重新挑选，写入失败不会改走保底。 */
public record UpgradePlan(Kind kind, String id, long expiresAt, List<String> commands) {
    public enum Kind {
        UPGRADED, GRANTED, ALREADY, NOT_OWNED, UNAVAILABLE, UNKNOWN_GROUP, NONE, COMPLETE, COMPENSATION, FAILED, CANCELLED
    }

    public UpgradePlan(Kind kind, String id) { this(kind, id, 0); }
    public UpgradePlan(Kind kind, String id, long expiresAt) { this(kind, id, expiresAt, List.of()); }

    public static boolean eligible(CosmeticDefinition item) {
        return item.obtainable() && item.advanced() != null;
    }

    private static boolean owns(PlayerCosmeticSnapshot profile, String id, long now) {
        Instant end = profile.cosmeticExpirations().get(id);
        return profile.ownedCosmetics().contains(id) && (end == null || end.toEpochMilli() > now);
    }

    public static UpgradePlan specific(CosmeticCatalog catalog, PlayerCosmeticSnapshot profile, String id, long now) {
        if (catalog.find(id).filter(UpgradePlan::eligible).isEmpty()) return new UpgradePlan(Kind.UNAVAILABLE, id);
        if (profile.upgradedCosmetics().contains(id)) return new UpgradePlan(Kind.ALREADY, id);
        return new UpgradePlan(owns(profile, id, now) ? Kind.UPGRADED : Kind.NOT_OWNED, id);
    }

    public record Pool(List<String> owned, List<String> missing, int upgraded, List<UpgradePlan> grants) {
        public int total() { return upgraded + owned.size() + missing.size(); }
        public boolean complete() { return upgraded > 0 && owned.isEmpty() && missing.isEmpty(); }
        boolean selectable() { return !owned.isEmpty() || !grants.isEmpty(); }
    }

    public static Pool pool(CosmeticCatalog catalog, PlayerCosmeticSnapshot profile, UpgradeGroup group, long now) {
        List<String> owned = new ArrayList<>(), missing = new ArrayList<>();
        var grants = new ArrayList<UpgradePlan>();
        var deadlines = new HashMap<String, Optional<GrantDeadlineParser.Deadline>>();
        int upgraded = 0;
        for (String id : group.cosmetics()) {
            if (catalog.find(id).filter(UpgradePlan::eligible).isEmpty()) continue;
            if (profile.upgradedCosmetics().contains(id)) upgraded++;
            else if (owns(profile, id, now)) owned.add(id);
            else {
                missing.add(id);
                String duration = group.durations().get(id);
                if (duration != null) deadlines.computeIfAbsent(duration, value -> GrantDeadlineParser.parse(value, now))
                        .ifPresent(deadline -> grants.add(new UpgradePlan(Kind.GRANTED, id, deadline.expiresAtEpochMillis())));
            }
        }
        return new Pool(List.copyOf(owned), List.copyOf(missing), upgraded, List.copyOf(grants));
    }

    public static UpgradePlan random(CosmeticCatalog catalog, PlayerCosmeticSnapshot profile, String groupId, long now) {
        var group = catalog.upgradeGroups().get(groupId);
        if (group == null) return new UpgradePlan(Kind.UNKNOWN_GROUP, groupId);
        return UpgradeDraw.prepare(catalog, profile, group, now).draw(groupId, ThreadLocalRandom.current());
    }
}
