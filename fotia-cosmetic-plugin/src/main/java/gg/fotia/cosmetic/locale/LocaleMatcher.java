package gg.fotia.cosmetic.locale;

import gg.fotia.cosmetic.config.PluginSettings;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public final class LocaleMatcher {
    private static final Map<String, String> LANGUAGE_DEFAULTS = Map.ofEntries(
            Map.entry("zh", "zh_cn"),
            Map.entry("ja", "ja_jp"),
            Map.entry("ko", "ko_kr"),
            Map.entry("en", "en_us"),
            Map.entry("de", "de_de"),
            Map.entry("fr", "fr_fr"),
            Map.entry("pt", "pt_br"),
            Map.entry("es", "es_es")
    );

    private LocaleMatcher() {
    }

    public static List<String> candidates(String requested, String configuredDefault) {
        String locale = PluginSettings.normalizeLocale(requested == null ? configuredDefault : requested);
        LinkedHashSet<String> candidates = new LinkedHashSet<>();
        candidates.add(alias(locale));
        int separator = locale.indexOf('_');
        String language = separator < 0 ? locale : locale.substring(0, separator);
        candidates.add(LANGUAGE_DEFAULTS.getOrDefault(language, language));
        candidates.add(PluginSettings.normalizeLocale(configuredDefault));
        candidates.add("en_us");
        return List.copyOf(candidates);
    }

    private static String alias(String locale) {
        return switch (locale) {
            case "zh_hk", "zh_mo", "zh_hant" -> "zh_tw";
            case "zh_sg", "zh_hans" -> "zh_cn";
            case "pt_pt" -> "pt_br";
            case "es_mx", "es_ar", "es_cl" -> "es_es";
            default -> locale;
        };
    }
}
