package gg.fotia.cosmetic.command;

import gg.fotia.cosmetic.FotiaCosmeticPlugin;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.upgrade.UpgradeDraw;
import gg.fotia.cosmetic.upgrade.UpgradePlan;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

final class UpgradeCommand {
    static final String PERMISSION = "fotiacosmetic.command.upgrade";
    private static final List<String> ACTIONS = List.of("give", "random", "list", "preview", "info", "groups");

    private final FotiaCosmeticPlugin plugin;
    private final CommandPlayerResolver targets;
    private boolean dispatchingCompensation;

    UpgradeCommand(FotiaCosmeticPlugin plugin, CommandPlayerResolver targets) {
        this.plugin = plugin;
        this.targets = targets;
    }

    boolean run(CommandSender sender, String[] args) {
        var content = plugin.content();
        var locales = content.locales();
        if (!sender.hasPermission(PERMISSION)) {
            locales.send(sender, "general.no-permission");
            return true;
        }
        if (dispatchingCompensation) {
            locales.send(sender, "upgrade.failed");
            return true;
        }
        String action = args.length < 2 ? "" : args[1].toLowerCase(Locale.ROOT);
        if (action.equals("groups") && args.length == 2) {
            UpgradeReport.groups(sender, content);
            return true;
        }
        if (args.length != 4 || !ACTIONS.contains(action) || action.equals("groups")) {
            locales.send(sender, "upgrade.usage");
            return true;
        }
        var target = targets.resolve(args[2]).orElse(null);
        if (target == null) {
            locales.send(sender, "general.player-not-found", Map.of("player", args[2]));
            return true;
        }
        String key = args[3].toLowerCase(Locale.ROOT);
        if (action.equals("list") || action.equals("preview") || action.equals("info")) {
            plugin.profiles().loadOwnershipSnapshot(target.playerId()).whenComplete((profile, error) ->
                    report(sender, error, () -> inspect(sender, target.displayName(), profile, key, action)));
        } else {
            plugin.mutations().upgrade(target.playerId(), key, action.equals("random")).whenComplete((plan, error) ->
                    report(sender, error, () -> {
                        if (plan.kind() == UpgradePlan.Kind.COMPENSATION
                                && (content != plugin.content() || !compensate(target, plan))) {
                            plugin.content().locales().send(sender, "upgrade.compensation-failed",
                                    Map.of("player", target.displayName(), "id", key));
                            return;
                        }
                        result(sender, target, plan);
                    }));
        }
        return true;
    }

    private void report(CommandSender sender, Throwable error, Runnable work) {
        if (!plugin.isEnabled()) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (error == null) work.run();
            else {
                plugin.getLogger().log(Level.WARNING, "处理时装进阶命令失败", error);
                plugin.content().locales().send(sender, "upgrade.failed");
            }
        });
    }

    private boolean compensate(CommandPlayerResolver.PlayerTarget target, UpgradePlan plan) {
        dispatchingCompensation = true;
        try {
            String uuid = target.playerId().toString();
            String name = target.displayName();
            if (plan.commands().stream().anyMatch(command -> command.contains("{player}"))) {
                var online = Bukkit.getPlayer(target.playerId());
                if (online != null) name = online.getName();
                else if (uuid.equalsIgnoreCase(name)) {
                    var profile = Bukkit.createProfile(target.playerId());
                    profile.completeFromCache();
                    name = profile.getName();
                }
                if (name == null || !name.matches("[\\p{L}\\p{N}_.-]{1,36}")) {
                    plugin.getLogger().warning("无法解析补偿玩家名 " + uuid + "，可改用 {uuid} 占位符");
                    return false;
                }
            }
            for (String template : plan.commands()) {
                String command = template.replace("{player}", name).replace("{uuid}", uuid);
                if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)) {
                    plugin.getLogger().warning("进阶补偿命令未执行：" + command);
                    return false;
                }
            }
            return true;
        } catch (RuntimeException error) {
            plugin.getLogger().log(Level.WARNING, "进阶补偿命令执行异常：" + plan.id(), error);
            return false;
        } finally {
            dispatchingCompensation = false;
        }
    }

    private void result(CommandSender sender, CommandPlayerResolver.PlayerTarget target, UpgradePlan plan) {
        var content = plugin.content();
        var key = plan.kind() == UpgradePlan.Kind.CANCELLED ? "command.cancelled"
                : "upgrade." + plan.kind().name().toLowerCase(Locale.ROOT).replace('_', '-');
        boolean upgraded = plan.kind() == UpgradePlan.Kind.UPGRADED || plan.kind() == UpgradePlan.Kind.ALREADY;
        switch (plan.kind()) {
            case UPGRADED, ALREADY, GRANTED, NOT_OWNED, UNAVAILABLE ->
                    UpgradeReport.cosmetic(sender, content, key, target.displayName(), plan.id(), upgraded);
            default -> content.locales().send(sender, key, Map.of("player", target.displayName(), "id", plan.id()));
        }
        if (plan.kind() != UpgradePlan.Kind.UPGRADED && plan.kind() != UpgradePlan.Kind.GRANTED) return;
        Player player = Bukkit.getPlayer(target.playerId());
        if (player != null && player != sender) {
            String feedback = plan.kind() == UpgradePlan.Kind.UPGRADED ? "upgrade.received" : "upgrade.unlocked";
            UpgradeReport.cosmetic(player, content, feedback, target.displayName(), plan.id(), upgraded);
        }
    }

    private void inspect(CommandSender sender, String name, PlayerCosmeticSnapshot profile, String id, String action) {
        var catalog = plugin.content().catalog();
        var locales = plugin.content().locales();
        if (!action.equals("info")) {
            var group = catalog.upgradeGroups().get(id);
            if (group == null) {
                locales.send(sender, "upgrade.unknown-group", Map.of("id", id));
                return;
            }
            long now = System.currentTimeMillis();
            if (action.equals("preview")) {
                UpgradeReport.preview(sender, plugin.content(), name, id, UpgradeDraw.prepare(catalog, profile, group, now));
                return;
            }
            var pool = UpgradePlan.pool(catalog, profile, group, now);
            UpgradeReport.progress(sender, locales, name, id, pool);
            UpgradeReport.list(sender, plugin.content(), name, id, pool);
            return;
        }
        boolean advanced = profile.upgradedCosmetics().contains(id);
        boolean owned = profile.ownedCosmetics().contains(id);
        String state = advanced ? (owned ? "already" : "inactive")
                : catalog.find(id).filter(UpgradePlan::eligible).isEmpty() ? "unavailable"
                : owned ? "normal" : "not-owned";
        UpgradeReport.cosmetic(sender, plugin.content(), "upgrade." + state, name, id, advanced);
    }

    List<String> suggestions(CommandSender sender, String[] args) {
        if (!sender.hasPermission(PERMISSION)) return List.of();
        if (args.length == 2) return ACTIONS;
        if (args[1].equalsIgnoreCase("groups")) return List.of();
        if (args.length == 3) return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        if (args.length != 4) return List.of();
        var catalog = plugin.content().catalog();
        return switch (args[1].toLowerCase(Locale.ROOT)) {
            case "list", "preview", "random" -> catalog.upgradeGroups().keySet().stream().sorted().toList();
            case "give", "info" -> catalog.definitions().stream().filter(UpgradePlan::eligible).map(CosmeticDefinition::id).toList();
            default -> List.of();
        };
    }
}
