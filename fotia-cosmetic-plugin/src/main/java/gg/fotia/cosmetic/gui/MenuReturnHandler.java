package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.MenuReturnAction;
import java.util.function.Supplier;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** 当前菜单关闭后再打开目标菜单，避免关闭事件干扰其他插件的界面。 */
final class MenuReturnHandler {
    private final Plugin plugin;
    private final Supplier<ContentSnapshot> content;

    MenuReturnHandler(Plugin plugin, Supplier<ContentSnapshot> content) {
        this.plugin = plugin;
        this.content = content;
    }

    void execute(Player player, MenuReturnAction action) {
        if (action.type() == MenuReturnAction.Type.CLOSE) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            if (!player.hasPermission("fotiacosmetic.use")) {
                content.get().locales().send(player, "general.no-permission");
                return;
            }
            String command = action.command().replace("{player}", player.getName());
            try {
                var sender = action.type() == MenuReturnAction.Type.CONSOLE_COMMAND
                        ? Bukkit.getConsoleSender() : player;
                if (!Bukkit.dispatchCommand(sender, command))
                    content.get().locales().send(player, "gui.back-failed");
            } catch (RuntimeException error) {
                plugin.getLogger().log(Level.WARNING, "返回菜单命令执行失败", error);
                content.get().locales().send(player, "gui.back-failed");
            }
        });
    }
}
