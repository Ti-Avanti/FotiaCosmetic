package gg.fotia.cosmetic.catalog;

import gg.fotia.cosmetic.locale.LocaleMatcher;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public record LocalizedText(Map<String, String> names, Map<String, List<String>> lore) {
    public static final LocalizedText EMPTY = new LocalizedText(Map.of(), Map.of());

    public LocalizedText {
        names = Map.copyOf(new LinkedHashMap<>(names));
        LinkedHashMap<String, List<String>> loreCopy = new LinkedHashMap<>();
        lore.forEach((locale, lines) -> loreCopy.put(locale, List.copyOf(lines)));
        lore = Map.copyOf(loreCopy);
    }

    public Optional<String> name(String requestedLocale, String defaultLocale) {
        for (String candidate : LocaleMatcher.candidates(requestedLocale, defaultLocale)) {
            String value = names.get(candidate);
            if (value != null) {
                return Optional.of(value);
            }
        }
        return Optional.ofNullable(names.get("default"));
    }

    public List<String> lore(String requestedLocale, String defaultLocale) {
        for (String candidate : LocaleMatcher.candidates(requestedLocale, defaultLocale)) {
            List<String> value = lore.get(candidate);
            if (value != null) {
                return value;
            }
        }
        return lore.getOrDefault("default", List.of());
    }
}
