package gg.fotia.cosmetic.command;

import gg.fotia.cosmetic.FotiaCosmeticPlugin;
import gg.fotia.cosmetic.api.model.CosmeticOperationResult;
import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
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
    private final TrimCommand trim;
    private final UpgradeCommand upgrades;
    private final CommandPlayerResolver playerTargets = new CommandPlayerResolver();

    public CosmeticCommand(FotiaCosmeticPlugin plugin, CosmeticMenuService menus) {
        this.plugin = plugin;
        this.menus = menus;
        this.trim = new TrimCommand(plugin, this, playerTargets);
        this.upgrades = new UpgradeCommand(plugin, playerTargets);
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
            locales().send(sender, "command.management-help");
            if (sender.hasPermission(UpgradeCommand.PERMISSION)) locales().send(sender, "upgrade.usage");
            if (sender.hasPermission("fotiacosmetic.command.grant") || sender.hasPermission("fotiacosmetic.command.equip"))
                locales().send(sender, "trim-menu.usage");
            return true;
        }
        if (subcommand.equals("reload")) {
            return reload(sender);
        }
        if (!plugin.runtimeState().ready()) {
            locales().send(sender, "general.not-ready");
            return true;
        }
        if (subcommand.equals("upgrade")) return upgrades.run(sender, args);
        if (trim.matches(args)) return trim.run(sender, args);
        return switch (subcommand) {
            case "wardrobe-tab" -> {
                if (sender instanceof Player player && player.hasPermission("fotiacosmetic.use") && args.length==2)
                    menus.wardrobeTab(player,args[1]);
                yield true;
            }
            case "wardrobe" -> {
                if (sender instanceof Player player && args.length == 3) menus.wardrobeAction(player, args[1], args[2]);
                yield true;
            }
            case "layout" -> layout(sender,args);
            case "legendary" -> legendary(sender, args);
            case "open" -> open(sender, args);
            case "grant" -> ownership(sender, args, true);
            case "revoke" -> ownership(sender, args, false);
            case "equip" -> equip(sender, args);
            case "unequip" -> unequip(sender, args);
            case "info" -> info(sender, args);
            default -> {
                locales().send(sender, "command.management-help");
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

    private boolean layout(CommandSender sender,String[] args) {
        if(!(sender instanceof Player player)){locales().send(sender,"general.player-only");return true;}
        if(!player.hasPermission("fotiacosmetic.use")){locales().send(sender,"general.no-permission");return true;}
        if(args.length!=2||!Set.of("standard","compact").contains(args[1].toLowerCase(Locale.ROOT))){locales().send(sender,"gui.layout-usage");return true;}
        if(!menus.changeLayout(player,args[1].equalsIgnoreCase("compact")))locales().send(sender,"gui.layout-unavailable");
        return true;
    }

    private boolean legendary(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { locales().send(sender, "general.player-only"); return true; }
        if (!sender.hasPermission("fotiacosmetic.use")) { locales().send(sender, "general.no-permission"); return true; }
        if (args.length > 2) { locales().send(sender, "gui.legendary-usage"); return true; }
        menus.openLegendary(player, args.length == 2 ? args[1].toLowerCase(Locale.ROOT) : "");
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

        CommandMutationArguments.CosmeticInput input;
        try {
            input = grant
                    ? CommandMutationArguments.parseGrant(args)
                    : CommandMutationArguments.parseWithCosmetic(args);
        } catch (IllegalArgumentException exception) {
            invalidMutationSyntax(sender, args);
            return true;
        }

        GrantDeadlineParser.Deadline deadline = GrantDeadlineParser.Deadline.permanent();
        if (grant && input.option() != null) {
            Optional<GrantDeadlineParser.Deadline> parsed = GrantDeadlineParser.parse(
                    input.option(),
                    System.currentTimeMillis()
            );
            if (parsed.isEmpty()) {
                locales().send(sender, "general.invalid-duration", Map.of("duration", input.option()));
                return true;
            }
            deadline = parsed.get();
        }

        if (!validTarget(sender, input.target(), input.cosmeticId())) {
            return true;
        }
        if (grant && input.player().equals("*")) {
            return grantAll(sender, input.cosmeticId(), deadline, false);
        }
        Optional<CommandPlayerResolver.PlayerTarget> target = playerTargets.resolve(input.player());
        if (target.isEmpty()) {
            locales().send(sender, "general.player-not-found", Map.of("player", input.player()));
            return true;
        }
        CompletableFuture<CosmeticOperationResult> future = grant
                ? grant(target.get().playerId(), input.cosmeticId(), deadline)
                : plugin.mutations().revoke(target.get().playerId(), input.cosmeticId());
        String successKey = grant
                ? (deadline.permanentGrant() ? "command.grant-success" : "command.grant-limited-success")
                : "command.revoke-success";
        Map<String, String> placeholders = deadline.permanentGrant()
                ? Map.of("player", target.get().displayName(), "cosmetic", input.cosmeticId())
                : Map.of(
                        "player", target.get().displayName(),
                        "cosmetic", input.cosmeticId(),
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

    boolean grantAll(
            CommandSender sender,
            String cosmeticId,
            GrantDeadlineParser.Deadline deadline, boolean trimGrant
    ) {
        if (trimGrant ? plugin.content().armorTrims().pattern(cosmeticId) == null : plugin.content().catalog().find(cosmeticId).isEmpty()) {
            locales().send(sender, "general.cosmetic-not-found", Map.of("cosmetic", cosmeticId));
            return true;
        }

        if (!trimGrant && !plugin.content().catalog().find(cosmeticId).orElseThrow().obtainable()) {
            locales().send(sender, "command.cosmetic-unavailable"); return true;
        }

        Set<UUID> players = new HashSet<>();
        for (OfflinePlayer offlinePlayer : Bukkit.getOfflinePlayers()) {
            players.add(offlinePlayer.getUniqueId());
        }
        Bukkit.getOnlinePlayers().forEach(player -> players.add(player.getUniqueId()));

        bulkGrants.grant(
                players,
                cosmeticId,
                deadline.permanentGrant() ? null : deadline.expiresAt(), trimGrant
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

        CommandMutationArguments.CosmeticInput input;
        try {
            input = CommandMutationArguments.parseWithCosmetic(args);
        } catch (IllegalArgumentException exception) {
            invalidMutationSyntax(sender, args);
            return true;
        }
        if (!validTarget(sender, input.target(), input.cosmeticId())) {
            return true;
        }
        Optional<CommandPlayerResolver.PlayerTarget> target = playerTargets.resolve(input.player());
        if (target.isEmpty()) {
            locales().send(sender, "general.player-not-found", Map.of("player", input.player()));
            return true;
        }
        completeMutation(
                sender,
                plugin.mutations().equip(target.get().playerId(), input.cosmeticId()),
                "command.equip-success",
                Map.of("player", target.get().displayName(), "cosmetic", input.cosmeticId())
        );
        return true;
    }

    private boolean unequip(CommandSender sender, String[] args) {
        if (!sender.hasPermission("fotiacosmetic.command.unequip")) {
            locales().send(sender, "general.no-permission");
            return true;
        }

        CommandMutationArguments.TargetInput input;
        try {
            input = CommandMutationArguments.parseTarget(args);
        } catch (IllegalArgumentException exception) {
            invalidMutationSyntax(sender, args);
            return true;
        }
        Optional<CommandPlayerResolver.PlayerTarget> target = playerTargets.resolve(input.player());
        if (target.isEmpty()) {
            locales().send(sender, "general.player-not-found", Map.of("player", input.player()));
            return true;
        }

        CompletableFuture<CosmeticOperationResult> future = switch (input.target().target()) {
            case SlotTarget slotTarget -> plugin.mutations().unequip(target.get().playerId(), slotTarget.slot());
            case WeaponTarget weaponTarget -> plugin.mutations().clearWeaponSelection(
                    target.get().playerId(),
                    weaponTarget
            );
        };
        completeMutation(
                sender,
                future,
                "command.unequip-success",
                Map.of("player", target.get().displayName(), "target", input.target().externalForm())
        );
        return true;
    }

    private boolean validTarget(CommandSender sender, CommandCosmeticTarget target, String cosmeticId) {
        Optional<CosmeticDefinition> definition = plugin.content().catalog().find(cosmeticId);
        if (definition.isEmpty()) {
            locales().send(sender, "general.cosmetic-not-found", Map.of("cosmetic", cosmeticId));
            return false;
        }
        if (target.matches(definition.get().target())) {
            return true;
        }
        locales().send(sender, "general.cosmetic-target-mismatch", Map.of(
                "cosmetic", cosmeticId,
                "expected", target.externalForm(),
                "actual", new CommandCosmeticTarget(definition.get().target()).externalForm()
        ));
        return false;
    }

    private void invalidMutationSyntax(CommandSender sender, String[] args) {
        if (args.length >= 4 && (args[2].equalsIgnoreCase("slot") || args[2].equalsIgnoreCase("weapon"))) {
            try {
                CommandCosmeticTarget.parse(args[2], args[3]);
            } catch (IllegalArgumentException exception) {
                locales().send(sender, "general.invalid-target", Map.of("target", args[2] + ":" + args[3]));
                return;
            }
        }
        locales().send(sender, "command.management-help");
    }

    private boolean info(CommandSender sender, String[] args) {
        if (!sender.hasPermission("fotiacosmetic.command.info")) {
            locales().send(sender, "general.no-permission");
            return true;
        }
        if (args.length != 2) {
            locales().send(sender, "command.management-help");
            return true;
        }
        Optional<CommandPlayerResolver.PlayerTarget> target = playerTargets.resolve(args[1]);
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
                "weapons", Integer.toString(snapshot.selectedWeaponSkins().size() + snapshot.selectedItemWeaponSkins().size())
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

    void completeMutation(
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
                case COSMETIC_UNAVAILABLE -> locales().send(sender, "command.cosmetic-unavailable");
                case COSMETIC_NOT_FOUND -> locales().send(
                        sender,
                        "general.cosmetic-not-found",
                        Map.of("cosmetic", String.valueOf(result.cosmeticId()))
                );
                case NOT_READY -> locales().send(sender, "general.not-ready");
                case CONCURRENT_UPDATE -> locales().send(sender, "feedback.concurrent-update");
                case STORAGE_ERROR -> { }
                default -> locales().send(
                        sender,
                        "general.operation-failed",
                        Map.of("reason", result.status().name())
                );
            }
        }));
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
            addIfPermitted(commands,sender,"fotiacosmetic.use","layout");
            addIfPermitted(commands,sender,"fotiacosmetic.use","legendary");
            addIfPermitted(commands, sender, "fotiacosmetic.command.grant", "grant");
            addIfPermitted(commands, sender, UpgradeCommand.PERMISSION, "upgrade");
            addIfPermitted(commands, sender, "fotiacosmetic.command.revoke", "revoke");
            addIfPermitted(commands, sender, "fotiacosmetic.command.equip", "equip");
            addIfPermitted(commands, sender, "fotiacosmetic.command.unequip", "unequip");
            addIfPermitted(commands, sender, "fotiacosmetic.command.info", "info");
            addIfPermitted(commands, sender, "fotiacosmetic.command.reload", "reload");
            return filter(commands, args[0]);
        }
        if (args[0].equalsIgnoreCase("upgrade"))
            return filter(upgrades.suggestions(sender, args), args[args.length - 1]);
        if(args.length==2&&args[0].equalsIgnoreCase("layout")&&sender.hasPermission("fotiacosmetic.use"))return filter(List.of("standard","compact"),args[1]);
        if(args.length==2&&args[0].equalsIgnoreCase("legendary")&&sender.hasPermission("fotiacosmetic.use"))return filter(List.copyOf(plugin.content().legendaryMenu().weapons().keySet()),args[1]);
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
        String subcommand = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 3 && List.of("grant", "revoke", "equip", "unequip").contains(subcommand)) {
            return filter(List.of("slot", "weapon", "trim"), args[2]);
        }
        if (trim.matches(args)) return filter(trim.suggestions(args), args[args.length - 1]);
        if (args.length == 4 && List.of("grant", "revoke", "equip", "unequip").contains(subcommand)) {
            return filter(targetTypes(args[2]), args[3]);
        }
        if (args.length == 5 && List.of("grant", "revoke", "equip").contains(subcommand)) {
            return filter(cosmeticIds(args[2], args[3]).stream()
                    .filter(id -> !subcommand.equals("grant") || plugin.content().catalog().find(id).map(CosmeticDefinition::obtainable).orElse(false))
                    .toList(), args[4]);
        }
        if (args.length == 6 && subcommand.equals("grant")) {
            return filter(List.of("permanent", "1h", "1d", "7d", "30d"), args[5]);
        }
        return List.of();
    }

    private List<String> targetTypes(String category) {
        if (category.equalsIgnoreCase("slot")) {
            return List.of(CosmeticSlot.values()).stream()
                    .map(slot -> slot.name().toLowerCase(Locale.ROOT))
                    .toList();
        }
        if (category.equalsIgnoreCase("weapon")) {
            return List.of(WeaponType.values()).stream()
                    .map(type -> type.name().toLowerCase(Locale.ROOT))
                    .toList();
        }
        return List.of();
    }

    private List<String> cosmeticIds(String category, String type) {
        try {
            CommandCosmeticTarget target = CommandCosmeticTarget.parse(category, type);
            return plugin.content().catalog().definitions().stream().filter(definition -> target.matches(definition.target()))
                    .map(CosmeticDefinition::id)
                    .toList();
        } catch (IllegalArgumentException exception) {
            return List.of();
        }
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

}
