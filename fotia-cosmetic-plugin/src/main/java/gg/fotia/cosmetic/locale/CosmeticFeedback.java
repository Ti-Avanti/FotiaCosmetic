package gg.fotia.cosmetic.locale;

import gg.fotia.cosmetic.config.ContentSnapshot;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/** 使用菜单同一语言的显示名，保留模型名称中的颜色。 */
public final class CosmeticFeedback {
    private CosmeticFeedback() {}

    public static void named(ContentSnapshot content, Player player, String key, String id) {
        var locales = content.locales();
        var locale = locales.localeOf(player);
        var label = content.catalog().find(id)
                .flatMap(item -> item.icon().text().name(locale, content.settings().defaultLocale()))
                .map(locales::parse).orElseGet(() -> Component.text(id));
        send(locales, player, key, "cosmetic", label);
    }

    public static void clearParachute(ContentSnapshot content, Player player) {
        var locales = content.locales();
        send(locales, player, "feedback.unequipped", "target", locales.component(player, "category.parachute"));
    }

    private static void send(LocaleManager locales, Player player, String key, String placeholder, Component value) {
        var message = locales.component(locales.localeOf(player), key, Map.of(), Map.of(placeholder, value));
        player.sendMessage(locales.component(player, "prefix").append(message));
    }
}
