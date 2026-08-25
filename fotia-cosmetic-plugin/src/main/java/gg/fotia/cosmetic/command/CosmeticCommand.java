package gg.fotia.cosmetic.command;

import gg.fotia.cosmetic.FotiaCosmeticPlugin;
import gg.fotia.cosmetic.api.model.CosmeticOperationResult;
import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.OperationStatus;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.catalog.CosmeticTargets;
import gg.fotia.cosmetic.gui.CosmeticMenuService;
import gg.fotia.cosmetic.profile.BulkGrantService;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class CosmeticCommand implements TabExecutor {
    private final FotiaCosmeticPlugin plugin;
    private final CosmeticMenuService menus;
    private final BulkGrantService bulkGrants;

    public CosmeticCommand(FotiaCosmeticPlugin plugin, CosmeticMenuService menus) {
        this.plugin = plugin;
        this.menus = menus;
        this.bulkGrants = new BulkGrantService(plugin.profiles(), plugin.mutations());
    }

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        if (args.length == 0) {
            return openSelf(sender);
        }
        String subcommand = args[0].toLowerCase(Locale.ROOT);
        if (subcommand.equals("help")) {
            locales().send(sender, "command.help");
            return true;
        }
        if (subcommand.equals("reload")) {
            return reload(sender);
        }
        if (!plugin.runtimeState().ready()) {
            locales().send(sender, "general.not-ready");
            return true;
        }
        return switch (subcommand) {
            case "open" -> open(sender, args);
            case "grant" -> ownership(sender, args, true);
            case "revoke" -> ownership(sender, args, false);
            case "equip" -> equip(sender, args);
            case "unequip" -> unequip(sender, args);
            case "info" -> info(sender, args);
            default -> {
                locales().send(sender, "command.help");
                yield true;
            }
        };
    }

    private boolean openSelf(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            locales().send(sender, "general.player-only");
            return true;
        }
        if (!sender.hasPermission("fotiacosmetic.use")) {
            locales().send(sender, "general.no-permission");
            return true;
        }
        menus.open(player);
        return true;
    }

    private boolean open(CommandSender sender, String[] args) {
        if (args.length == 1) {
            return openSelf(sender);
        }
        if (!sender.hasPermission("fotiacosmetic.command.open.other")) {
            locales().send(sender, "general.no-permission");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            locales().send(sender, "general.player-not-found", Map.of("player", args[1]));
            return true;
        }
        menus.open(target);
        return true;
    }

    private boolean ownership(CommandSender sender, String[] args, boolean grant) {
        String permission = grant ? "fotiacosmetic.command.grant" : "fotiacosmetic.command.revoke";
        if (!sender.hasPermission(permission)) {
            locales().send(sender, "general.no-permission");
            return true;
        }
        if ((grant && (args.length < 3 || args.length > 4)) || (!grant && args.length != 3)) {
            locales().send(sender, "command.help");
            return true;
        }

        GrantDeadlineParser.Deadline deadline = GrantDeadlineParser.Deadline.permanent();
        if (grant && args.length == 4) {
            Optional<GrantDeadlineParser.Deadline> parsed = GrantDeadlineParser.parse(
                    args[3],
                    System.currentTimeMillis()
            );
            if (parsed.isEmpty()) {
                locales().send(sender, "general.invalid-duration", Map.of("duration", args[3]));
                return true;
            }
            deadline = parsed.get();
        }

        if (grant && args[1].equals("*")) {
            return grantAll(sender, args[2], deadline);
        }
        Optional<PlayerTarget> target = resolveTarget(args[1]);
        if (target.isEmpty()) {
            locales().send(sender, "general.player-not-found", Map.of("player", args[1]));
            return true;
        }
        CompletableFuture<CosmeticOperationResult> future = grant
                ? grant(target.get().playerId(), args[2], deadline)
                : plugin.mutations().revoke(target.get().playerId(), args[2]);
        String successKey = grant
                ? (deadline.permanentGrant() ? "command.grant-success" : "command.grant-limited-success")
                : "command.revoke-success";
        Map<String, String> placeholders = deadline.permanentGrant()
                ? Map.of("player", target.get().displayName(), "cosmetic", args[2])
                : Map.of(
                        "player", target.get().displayName(),
                        "cosmetic", args[2],
                        "duration", deadline.input()
                );
        completeMutation(
                sender,
                future,
                successKey,
                placeholders
        );
        return true;
    }

    private CompletableFuture<CosmeticOperationResult> grant(
            UUID playerId,
            String cosmeticId,
            GrantDeadlineParser.Deadline deadline
    ) {
        return deadline.permanentGrant()
                ? plugin.mutations().grant(playerId, cosmeticId)
                : plugin.mutations().grantUntil(playerId, cosmeticId, deadline.expiresAt());
    }

    private boolean grantAll(
            CommandSender sender,
            String cosmeticId,
            GrantDeadlineParser.Deadline deadline
    ) {
        if (plugin.content().catalog().find(cosmeticId).isEmpty()) {
            locales().send(sender, "general.cosmetic-not-found", Map.of("cosmetic", cosmeticId));
            return true;
        }

        Set<UUID> players = new HashSet<>();
        for (OfflinePlayer offlinePlayer : Bukkit.getOfflinePlayers()) {
            players.add(offlinePlayer.getUniqueId());
        }
        Bukkit.getOnlinePlayers().forEach(player -> players.add(player.getUniqueId()));

        bulkGrants.grant(
                players,
                cosmeticId,
                deadline.permanentGrant() ? null : deadline.expiresAt()
        ).whenComplete((result, throwable) -> runMain(() -> {
            if (throwable != null) {
                locales().send(
                        sender,
                        "general.operation-failed",
                        Map.of("reason", rootMessage(throwable))
                );
                return;
            }
            String key = deadline.permanentGrant()
                    ? "command.grant-all-success"
                    : "command.grant-all-limited-success";
            Map<String, String> placeholders = deadline.permanentGrant()
                    ? Map.of(
                            "cosmetic", cosmeticId,
                            "total", Integer.toString(result.total()),
                            "updated", Integer.toString(result.updated()),
                            "unchanged", Integer.toString(result.unchanged()),
                            "failed", Integer.toString(result.failed())
                    )
                    : Map.of(
                            "cosmetic", cosmeticId,
                            "duration", deadline.input(),
                            "total", Integer.toString(result.total()),
                            "updated", Integer.toString(result.updated()),
                            "unchanged", Integer.toString(result.unchanged()),
                            "failed", Integer.toString(result.failed())
                    );
            locales().send(sender, key, placeholders);
        }));
        return true;
    }

    private boolean equip(CommandSender sender, String[] args) {
        if (!sender.hasPermission("fotiacosmetic.command.equip")) {
            locales().send(sender, "general.no-permission");
            return true;
        }
        if (args.length != 3) {
            locales().send(sender, "command.help");
            return true;
        }
        Optional<PlayerTarget> target = resolveTarget(args[1]);
        if (target.isEmpty()) {
            locales().send(sender, "general.player-not-found", Map.of("player", args[1]));
            return true;
        }
        completeMutation(
                sender,
                plugin.mutations().equip(target.get().playerId(), args[2]),
                "command.equip-success",
                Map.of("player", target.get().displayName(), "cosmetic", args[2])
        );
        return true;
    }

    private boolean unequip(CommandSender sender, String[] args) {
        if (!sender.hasPermission("fotiacosmetic.command.unequip")) {
            locales().send(sender, "general.no-permission");
            return true;
        }
        if (args.length != 3) {
            locales().send(sender, "command.help");
            return true;
        }
        Optional<PlayerTarget> target = resolveTarget(args[1]);
        if (target.isEmpty()) {
            locales().send(sender, "general.player-not-found", Map.of("player", args[1]));
            return true;
        }

        String rawTarget = args[2];
        CompletableFuture<CosmeticOperationResult> future;
        try {
            if (rawTarget.toLowerCase(Locale.ROOT).startsWith("weapon:")) {
                WeaponType weaponType = CosmeticTargets.parseWeapon(rawTarget.substring("weapon:".length()));
                future = plugin.mutations().clearWeaponSkin(target.get().playerId(), weaponType);
            } else if (rawTarget.toLowerCase(Locale.ROOT).startsWith("slot:")) {
                CosmeticSlot slot = CosmeticTargets.parseSlot(rawTarget.substring("slot:".length()));
                future = plugin.mutations().unequip(target.get().playerId(), slot);
            } else {
                future = bareTargetMutation(target.get().playerId(), rawTarget);
            }
        } catch (IllegalArgumentException exception) {
            locales().send(sender, "general.invalid-target", Map.of("target", rawTarget));
            return true;
        }
        completeMutation(
                sender,
                future,
                "command.unequip-success",
                Map.of("player", target.get().displayName(), "target", rawTarget)
        );
        return true;
    }

    private CompletableFuture<CosmeticOperationResult> bareTargetMutation(UUID playerId, String rawTarget) {
        try {
            return plugin.mutations().unequip(playerId, CosmeticTargets.parseSlot(rawTarget));
        } catch (IllegalArgumentException ignored) {
            return plugin.mutations().clearWeaponSkin(playerId, CosmeticTargets.parseWeapon(rawTarget));
        }
    }

    private boolean info(CommandSender sender, String[] args) {
        if (!sender.hasPermission("fotiacosmetic.command.info")) {
            locales().send(sender, "general.no-permission");
            return true;
        }
        if (args.length != 2) {
            locales().send(sender, "command.help");
            return true;
        }
        Optional<PlayerTarget> target = resolveTarget(args[1]);
        if (target.isEmpty()) {
            locales().send(sender, "general.player-not-found", Map.of("player", args[1]));
            return true;
        }
        plugin.profiles().loadSnapshot(target.get().playerId()).whenComplete((snapshot, throwable) -> runMain(() -> {
            if (throwable != null) {
                locales().send(sender, "general.operation-failed", Map.of("reason", rootMessage(throwable)));
                return;
            }
            sendInfo(sender, snapshot);
        }));
        return true;
    }

    private void sendInfo(CommandSender sender, PlayerCosmeticSnapshot snapshot) {
        locales().send(sender, "command.info", Map.of(
                "owned", Integer.toString(snapshot.ownedCosmetics().size()),
                "limited", Integer.toString(snapshot.cosmeticExpirations().size()),
                "equipped", Integer.toString(snapshot.equippedCosmetics().size()),
                "weapons", Integer.toString(snapshot.selectedWeaponSkins().size())
        ));
    }

    private boolean reload(CommandSender sender) {
        if (!sender.hasPermission("fotiacosmetic.command.reload")) {
            locales().send(sender, "general.no-permission");
            return true;
        }
        try {
            plugin.reloadRuntimeContent();
            locales().send(sender, "general.reload-success");
        } catch (Exception exception) {
            plugin.getLogger().severe("重新加载配置失败：" + exception.getMessage());
            locales().send(sender, "general.reload-failed");
        }
        return true;
    }

    private void completeMutation(
            CommandSender sender,
            CompletableFuture<CosmeticOperationResult> future,
            String successKey,
            Map<String, String> placeholders
    ) {
        future.whenComplete((result, throwable) -> runMain(() -> {
            if (throwable != null) {
                locales().send(sender, "general.operation-failed", Map.of("reason", rootMessage(throwable)));
                return;
            }
            switch (result.status()) {
                case SUCCESS -> locales().send(sender, successKey, placeholders);
                case ALREADY_OWNED -> locales().send(sender, "command.already-owned");
                case NOT_OWNED -> locales().send(sender, "command.not-owned");
                case NOT_SELECTED -> locales().send(sender, "command.not-selected");
                case CANCELLED -> locales().send(sender, "command.cancelled");
                case COSMETIC_NOT_FOUND -> locales().send(
                        sender,
                        "general.cosmetic-not-found",
                        Map.of("cosmetic", String.valueOf(result.cosmeticId()))
                );
                case NOT_READY -> locales().send(sender, "general.not-ready");
                case STORAGE_ERROR -> { }
                default -> locales().send(
                        sender,
                        "general.operation-failed",
                        Map.of("reason", result.status().name())
                );
            }
        }));
    }

    private Optional<PlayerTarget> resolveTarget(String raw) {
        Player online = Bukkit.getPlayerExact(raw);
        if (online != null) {
            return Optional.of(new PlayerTarget(online.getUniqueId(), online.getName()));
        }
        for (OfflinePlayer offline : Bukkit.getOfflinePlayers()) {
            if (offline.getName() != null && offline.getName().equalsIgnoreCase(raw)) {
                return Optional.of(new PlayerTarget(offline.getUniqueId(), offline.getName()));
            }
        }
        try {
            UUID playerId = UUID.fromString(raw);
            return Optional.of(new PlayerTarget(playerId, raw));
        } catch (IllegalArgumentException ignored) {
            return Optional.empty();
        }
    }

    private gg.fotia.cosmetic.locale.LocaleManager locales() {
        return plugin.content().locales();
    }

    private void runMain(Runnable action) {
        if (!plugin.isEnabled()) {
            return;
        }
        if (Bukkit.isPrimaryThread()) {
            action.run();
        } else {
            Bukkit.getScheduler().runTask(plugin, action);
        }
    }

    private String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }

    @Override
    public @NotNull List<String> onTabComplete(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String alias,
            @NotNull String[] args
    ) {
        if (args.length == 1) {
            List<String> commands = new ArrayList<>(List.of("help", "open"));
            addIfPermitted(commands, sender, "fotiacosmetic.command.grant", "grant");
            addIfPermitted(commands, sender, "fotiacosmetic.command.revoke", "revoke");
            addIfPermitted(commands, sender, "fotiacosmetic.command.equip", "equip");
            addIfPermitted(commands, sender, "fotiacosmetic.command.unequip", "unequip");
            addIfPermitted(commands, sender, "fotiacosmetic.command.info", "info");
            addIfPermitted(commands, sender, "fotiacosmetic.command.reload", "reload");
            return filter(commands, args[0]);
        }
        if (args.length == 2 && List.of("open", "grant", "revoke", "equip", "unequip", "info")
                .contains(args[0].toLowerCase(Locale.ROOT))) {
            List<String> players = new ArrayList<>(
                    Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()
            );
            if (args[0].equalsIgnoreCase("grant")) {
                players.add("*");
            }
            return filter(players, args[1]);
        }
        if (args.length == 3 && List.of("grant", "revoke", "equip")
                .contains(args[0].toLowerCase(Locale.ROOT))) {
            return filter(plugin.content().catalog().views().stream().map(view -> view.id()).toList(), args[2]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("unequip")) {
            List<String> targets = new ArrayList<>();
            for (CosmeticSlot slot : CosmeticSlot.values()) {
                targets.add("slot:" + slot.name().toLowerCase(Locale.ROOT));
            }
            for (WeaponType type : WeaponType.values()) {
                targets.add("weapon:" + type.name().toLowerCase(Locale.ROOT));
            }
            return filter(targets, args[2]);
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("grant")) {
            return filter(List.of("permanent", "1h", "1d", "7d", "30d"), args[3]);
        }
        return List.of();
    }

    private void addIfPermitted(List<String> target, CommandSender sender, String permission, String value) {
        if (sender.hasPermission(permission)) {
            target.add(value);
        }
    }

    private List<String> filter(Collection<String> values, String prefix) {
        String normalized = prefix.toLowerCase(Locale.ROOT);
        return values.stream()
                .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(normalized))
                .sorted()
                .toList();
    }

    private record PlayerTarget(UUID playerId, String displayName) {
    }

}
