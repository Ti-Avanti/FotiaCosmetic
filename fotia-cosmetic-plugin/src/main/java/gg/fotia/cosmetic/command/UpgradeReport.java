package gg.fotia.cosmetic.command;

import gg.fotia.cosmetic.locale.CosmeticFeedback;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.locale.LocaleManager;
import gg.fotia.cosmetic.upgrade.UpgradeDraw;
import gg.fotia.cosmetic.upgrade.UpgradeGroup;
import gg.fotia.cosmetic.upgrade.UpgradePlan;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import org.bukkit.command.CommandSender;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** 管理员查询视图。概率按可选目标数计算，预览不会进行试抽或发奖。 */
final class UpgradeReport {
    private UpgradeReport() {}

    static void cosmetic(CommandSender sender, ContentSnapshot content, String key, String player,
                         String id, boolean upgraded) {
        var locales = content.locales();
        var label = CosmeticFeedback.name(content, locales.localeOf(sender), id, upgraded);
        // 兼容旧语言文件中的 <id> 和 {id}，分组命令仍使用原本的分组 ID。
        locales.send(sender, key, Map.of("player", player), Map.of("cosmetic", label, "id", label));
    }

    static void list(CommandSender sender, ContentSnapshot content, String player, String group, UpgradePlan.Pool pool) {
        var locales = content.locales();
        var locale = locales.localeOf(sender);
        var items = pool.owned().stream().map(id -> CosmeticFeedback.name(content, locale, id, false)).toList();
        var names = items.isEmpty() ? Component.text("—") : Component.join(JoinConfiguration.commas(true), items);
        locales.send(sender, "upgrade.list", Map.of("player", player, "id", group), Map.of("items", names));
    }

    static void groups(CommandSender sender, ContentSnapshot content) {
        var groups = content.catalog().upgradeGroups();
        var children = new HashSet<String>();
        groups.values().forEach(group -> children.addAll(group.children()));
        var locales = content.locales();
        var tree = Component.text();
        groups.keySet().stream().filter(id -> !children.contains(id)).sorted()
                .forEach(id -> append(tree, groups, locales, id, 0));
        if (groups.isEmpty()) tree.append(Component.text("—"));
        sender.sendMessage(locales.component(sender, "prefix").append(locales.component(locales.localeOf(sender),
                "upgrade.groups", Map.of(), Map.of("groups", tree.build()))));
    }

    private static void append(net.kyori.adventure.text.TextComponent.Builder tree, Map<String, UpgradeGroup> groups,
                               LocaleManager locales, String id, int depth) {
        var group = groups.get(id);
        tree.append(Component.newline()).append(Component.text("  ".repeat(depth) + (depth == 0 ? "" : "↳ ") + id));
        if (!id.equals(group.name())) tree.append(Component.text(" (")).append(locales.parse(group.name()))
                .append(Component.text(")"));
        for (var child : group.children()) append(tree, groups, locales, child, depth + 1);
    }

    static void progress(CommandSender sender, LocaleManager locales, String player, String id, UpgradePlan.Pool pool) {
        locales.send(sender, "upgrade.progress", Map.of("player", player, "id", id,
                "done", String.valueOf(pool.upgraded()), "total", String.valueOf(pool.total()),
                "owned", String.valueOf(pool.owned().size()), "grants", String.valueOf(pool.grants().size())));
    }

    static void preview(CommandSender sender, ContentSnapshot content, String player, String id, UpgradeDraw draw) {
        var locales = content.locales();
        progress(sender, locales, player, id, draw.main());
        String stage = draw.stage().name().toLowerCase(Locale.ROOT).replace('_', '-');
        locales.send(sender, "upgrade.preview-" + stage);
        var selected = draw.choices().stream().map(UpgradeDraw.Target::id).collect(Collectors.toSet());
        String chance = selected.isEmpty() ? "0" : BigDecimal.valueOf(100)
                .divide(BigDecimal.valueOf(selected.size()), 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        for (var target : draw.targets()) {
            var group = content.catalog().upgradeGroups().get(target.id());
            var pool = target.pool();
            var fields = Map.of("id", target.id(), "chance", selected.contains(target.id()) ? chance : "0",
                    "owned", String.valueOf(pool.owned().size()), "grants", String.valueOf(pool.grants().size()),
                    "done", String.valueOf(pool.upgraded()), "total", String.valueOf(pool.total()));
            sender.sendMessage(locales.component(locales.localeOf(sender), "upgrade.preview-target",
                    fields, Map.of("name", locales.parse(group.name()))));
        }
    }
}
