package gg.fotia.cosmetic.locale;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/** 命令和菜单共用本地化名称，保留配置的颜色与字体。 */
public final class CosmeticFeedback {
    private CosmeticFeedback() {}

    public static Component name(ContentSnapshot content, String locale, String id, boolean upgraded) {
        var base = content.catalog().find(id);
        var current = upgraded ? base.map(CosmeticDefinition::advanced).or(() -> base) : base;
        return current.map(item -> name(content, locale, item)).orElseGet(() -> unnamed(content, locale));
    }

    public static Component name(ContentSnapshot content, String locale, CosmeticDefinition item) {
        String fallback = content.settings().defaultLocale();
        return item.icon().text().name(locale, fallback).filter(s -> !s.isBlank())
                .or(() -> content.catalog().find(item.id()).filter(base -> base != item)
                        .flatMap(base -> base.icon().text().name(locale, fallback)).filter(s -> !s.isBlank()))
                .or(() -> item.visualItem().text().name(locale, fallback).filter(s -> !s.isBlank()))
                .map(content.locales()::parse).orElseGet(() -> unnamed(content, locale));
    }

    private static Component unnamed(ContentSnapshot content, String locale) {
        return content.locales().component(locale, "upgrade.unnamed", Map.of(), Map.of());
    }

    public static void named(ContentSnapshot content, Player player, String key, String id,
                             PlayerCosmeticSnapshot profile) {
        var locales = content.locales();
        var label = name(content, locales.localeOf(player), id, profile != null && profile.upgradedCosmetics().contains(id));
        locales.send(player, key, Map.of(), Map.of("cosmetic", label));
    }

    public static void clearParachute(ContentSnapshot content, Player player) {
        var locales = content.locales();
        locales.send(player, "feedback.unequipped", Map.of(), Map.of("target", locales.component(player, "category.parachute")));
    }
}
