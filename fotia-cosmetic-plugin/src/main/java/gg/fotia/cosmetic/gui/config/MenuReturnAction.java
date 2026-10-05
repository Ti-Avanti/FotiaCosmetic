package gg.fotia.cosmetic.gui.config;

import java.util.Locale;
import org.bukkit.configuration.ConfigurationSection;

/** 返回目标由管理员配置；命令以玩家或控制台身份执行。 */
public record MenuReturnAction(Type type, String command) {
    public enum Type { CLOSE, PLAYER_COMMAND, CONSOLE_COMMAND }

    public MenuReturnAction {
        java.util.Objects.requireNonNull(type, "type");
        command = java.util.Objects.requireNonNull(command, "command").trim();
        if (command.startsWith("/")) command = command.substring(1).trim();
        if (type != Type.CLOSE && command.isBlank())
            throw new IllegalArgumentException("controls.back.action.command 不能为空");
        if (command.length() > 1024 || command.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("controls.back.action.command 必须是单行命令，最长 1024 字符");
    }

    public static MenuReturnAction parse(ConfigurationSection section) {
        if (section == null) return new MenuReturnAction(Type.CLOSE, "");
        String configured = section.getString("type", "CLOSE");
        try {
            return new MenuReturnAction(Type.valueOf(configured.trim().toUpperCase(Locale.ROOT)),
                    section.getString("command", ""));
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("controls.back.action 无效：" + error.getMessage(), error);
        }
    }
}
