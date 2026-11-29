package gg.fotia.cosmetic.command;

import gg.fotia.cosmetic.FotiaCosmeticPlugin;
import gg.fotia.cosmetic.api.model.ArmorTrimProfile;
import gg.fotia.cosmetic.trim.ArmorTrimCatalog;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;

import java.util.*;

final class TrimCommand {
    private static final Set<String> ACTIONS = Set.of("grant", "revoke", "equip", "unequip");
    private final FotiaCosmeticPlugin plugin;
    private final CosmeticCommand commands;
    private final CommandPlayerResolver targets;

    TrimCommand(FotiaCosmeticPlugin plugin, CosmeticCommand commands, CommandPlayerResolver targets) {
        this.plugin = plugin;
        this.commands = commands;
        this.targets = targets;
    }

    boolean matches(String[] args) {
        return args.length >= 3 && args[2].equalsIgnoreCase("trim") && ACTIONS.contains(args[0].toLowerCase(Locale.ROOT));
    }

    boolean run(CommandSender sender, String[] args) {
        String action = args[0].toLowerCase(Locale.ROOT);
        var locale = plugin.content().locales();
        if (!sender.hasPermission("fotiacosmetic.command." + action)) { locale.send(sender, "general.no-permission"); return true; }
        boolean validLength = switch (action) {
            case "grant" -> args.length == 4 || args.length == 5;
            case "equip" -> args.length == 6;
            default -> args.length == 4;
        };
        if (!validLength) { locale.send(sender, "trim-menu.usage"); return true; }
        var service = plugin.mutations().trims();
        var deadline = GrantDeadlineParser.Deadline.permanent();
        if (action.equals("grant") && args.length == 5) {
            var parsed = GrantDeadlineParser.parse(args[4], System.currentTimeMillis());
            if (parsed.isEmpty()) { locale.send(sender, "general.invalid-duration", Map.of("duration", args[4])); return true; }
            deadline = parsed.get();
        }
        String pattern = key(action.equals("equip") ? args[4] : args[3]);
        if (action.equals("grant") && args[1].equals("*")) return commands.grantAll(sender, pattern, deadline, true);
        var target = targets.resolve(args[1]);
        if (target.isEmpty()) { locale.send(sender, "general.player-not-found", Map.of("player", args[1])); return true; }
        var player = target.get();
        if (action.equals("grant") || action.equals("revoke")) {
            boolean grant = action.equals("grant");
            commands.completeMutation(sender, grant ? service.grant(player.playerId(), pattern, deadline.expiresAtEpochMillis())
                            : service.revoke(player.playerId(), pattern, false),
                    grant ? deadline.permanentGrant() ? "command.grant-success" : "command.grant-limited-success" : "command.revoke-success",
                    Map.of("player", player.displayName(), "cosmetic", pattern, "duration", deadline.input()));
        } else {
            var slot = ArmorTrimProfile.SLOTS.stream().filter(s -> s.name().equalsIgnoreCase(args[3])).findFirst();
            if (slot.isEmpty()) { locale.send(sender, "general.invalid-target", Map.of("target", args[3])); return true; }
            boolean equip = action.equals("equip");
            var selection = equip ? new ArmorTrimProfile.Selection(pattern, key(args[5])) : null;
            commands.completeMutation(sender, service.select(player.playerId(), slot.get(), selection),
                    equip ? "command.equip-success" : "command.unequip-success",
                    Map.of("player", player.displayName(), "cosmetic", equip ? pattern + " / " + selection.material() : "", "target", args[3]));
        }
        return true;
    }

    private String key(String input) {
        var key = NamespacedKey.fromString(input.toLowerCase(Locale.ROOT));
        return key == null ? input : key.toString();
    }

    List<String> suggestions(String[] args) {
        var catalog = plugin.content().armorTrims();
        var action = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 4 && (action.equals("equip") || action.equals("unequip")))
            return ArmorTrimProfile.SLOTS.stream().map(slot -> slot.name().toLowerCase(Locale.ROOT)).toList();
        if (args.length == 4 || args.length == 5 && action.equals("equip"))
            return catalog.patterns().stream().map(ArmorTrimCatalog.Pattern::id).toList();
        if (args.length == 6 && action.equals("equip")) return catalog.colors().stream().map(ArmorTrimCatalog.Color::id).toList();
        if (args.length == 5 && action.equals("grant")) return List.of("permanent", "1h", "7d", "30d");
        return List.of();
    }
}
