package gg.fotia.cosmetic.locale;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Level;

public final class LocaleManager {
    private final JavaPlugin plugin;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private volatile String defaultLocale;
    private volatile Map<String, Map<String, String>> translations = Map.of();

    public LocaleManager(JavaPlugin plugin, String defaultLocale) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.defaultLocale = Objects.requireNonNull(defaultLocale, "defaultLocale");
    }

    public void reload(String newDefaultLocale) {
        File directory = new File(plugin.getDataFolder(), "languages");
        File[] files = directory.listFiles((ignored, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null || files.length == 0) {
            throw new IllegalStateException("languages 目录中没有可用语言文件");
        }
        Arrays.sort(files, Comparator.comparing(File::getName));

        Map<String, Map<String, String>> loaded = new LinkedHashMap<>();
        for (File file : files) {
            String fileName = file.getName();
            String locale = fileName.substring(0, fileName.length() - 4).toLowerCase(Locale.ROOT);
            Map<String, String> values = new HashMap<>();
            var bundled = bundledLanguage(fileName);
            mergeStrings(bundled, values);
            mergeStrings(YamlConfiguration.loadConfiguration(file), values);
            String upgradeUsage = bundled.getString("upgrade.usage");
            if (upgradeUsage != null) {
                values.replace("upgrade.usage", upgradeUsage.replace("random|list|preview", "random|list"), upgradeUsage);
            }
            String previousSetName = bundled.getString("trim-menu.sets");
            if (previousSetName != null) {
                values.replace("set-menu.category", previousSetName, bundled.getString("set-menu.category"));
                values.replace("set-menu.list-title", previousSetName + " · <page>/<pages>", bundled.getString("set-menu.list-title"));
            }
            if (values.isEmpty()) {
                plugin.getLogger().warning("忽略空语言文件：" + file.getAbsolutePath());
                continue;
            }
            loaded.put(locale, Map.copyOf(values));
        }

        String normalizedDefault = gg.fotia.cosmetic.config.PluginSettings.normalizeLocale(newDefaultLocale);
        if (!loaded.containsKey(normalizedDefault)) {
            throw new IllegalArgumentException("default-locale 对应的语言文件不存在：" + normalizedDefault);
        }
        if (!loaded.containsKey("en_us")) {
            throw new IllegalStateException("必须保留 languages/en_us.yml 作为最终回退语言");
        }

        translations = Map.copyOf(loaded);
        defaultLocale = normalizedDefault;
        validateKeyParity();
    }

    private YamlConfiguration bundledLanguage(String fileName) {
        try (InputStream stream = plugin.getResource("languages/" + fileName)) {
            if (stream == null) {
                return new YamlConfiguration();
            }
            return YamlConfiguration.loadConfiguration(
                    new InputStreamReader(stream, StandardCharsets.UTF_8)
            );
        } catch (Exception exception) {
            throw new IllegalStateException("读取内置语言文件失败：" + fileName, exception);
        }
    }

    private void mergeStrings(YamlConfiguration yaml, Map<String, String> target) {
        for (String key : yaml.getKeys(true)) {
            if (yaml.isString(key)) {
                target.put(key, yaml.getString(key, ""));
            }
        }
    }

    public String localeOf(CommandSender sender) {
        return gg.fotia.translator.bridge.PaperTranslatorBridge.locale(sender instanceof Player p ? p : null, defaultLocale);
    }

    public String raw(String requestedLocale, String key) {
        var translated = gg.fotia.translator.bridge.PaperTranslatorBridge.find("fotiacosmetic", requestedLocale, key);
        if (translated.isPresent() && !(translated.get() instanceof java.util.List<?>)) return String.valueOf(translated.get());

        Map<String, Map<String, String>> current = translations;
        for (String candidate : LocaleMatcher.candidates(requestedLocale, defaultLocale)) {
            Map<String, String> bundle = current.get(candidate);
            if (bundle != null && bundle.containsKey(key)) {
                return bundle.get(key);
            }
        }
        plugin.getLogger().warning("缺少语言键：" + key);
        return "<red>Missing language key: " + key;
    }

    public boolean hasKey(String key) {
        Map<String, String> english = translations.get("en_us");
        return english != null && english.containsKey(key);
    }

    public Component component(CommandSender sender, String key) {
        return component(localeOf(sender), key, Map.of(), Map.of());
    }

    public Component component(CommandSender sender, String key, Map<String, String> placeholders) {
        return component(localeOf(sender), key, placeholders, Map.of());
    }

    public Component component(
            String requestedLocale,
            String key,
            Map<String, String> textPlaceholders,
            Map<String, Component> componentPlaceholders
    ) {
        return parse(
                raw(requestedLocale, key),
                textPlaceholders,
                componentPlaceholders
        );
    }

    public Component parse(String value) {
        return parse(value, Map.of(), Map.of());
    }

    public Component parse(
            String value,
            Map<String, String> textPlaceholders,
            Map<String, Component> componentPlaceholders
    ) {
        String converted = LegacyColorConverter.toMiniMessage(value);
        TagResolver.Builder resolvers = TagResolver.builder();
        for (Map.Entry<String, String> entry : textPlaceholders.entrySet()) {
            String tagName = validTagName(entry.getKey());
            converted = converted.replace("{" + entry.getKey() + "}", "<" + tagName + ">");
            resolvers.resolver(TagResolver.resolver(tagName, Tag.inserting(Component.text(entry.getValue()))));
        }
        for (Map.Entry<String, Component> entry : componentPlaceholders.entrySet()) {
            String tagName = validTagName(entry.getKey());
            converted = converted.replace("{" + entry.getKey() + "}", "<" + tagName + ">");
            resolvers.resolver(TagResolver.resolver(tagName, Tag.inserting(entry.getValue())));
        }
        return miniMessage.deserialize("<!i>" + converted, resolvers.build());
    }

    public void send(CommandSender sender, String key) {
        send(sender, key, Map.of());
    }

    public void send(CommandSender sender, String key, Map<String, String> placeholders) {
        send(sender, key, placeholders, Map.of());
    }

    public void send(CommandSender sender, String key, Map<String, String> text, Map<String, Component> components) {
        String locale = localeOf(sender);
        Component prefix = component(locale, "prefix", Map.of(), Map.of());
        sender.sendMessage(prefix.append(component(locale, key, text, components)));
    }

    private String validTagName(String input) {
        String normalized = input.toLowerCase(Locale.ROOT).replace('_', '-');
        if (!normalized.matches("[a-z0-9_-]+")) {
            throw new IllegalArgumentException("占位符名称无效：" + input);
        }
        return normalized;
    }

    private void validateKeyParity() {
        Map<String, String> english = translations.get("en_us");
        for (Map.Entry<String, Map<String, String>> entry : translations.entrySet()) {
            List<String> missing = new ArrayList<>();
            for (String key : english.keySet()) {
                if (!entry.getValue().containsKey(key)) {
                    missing.add(key);
                }
            }
            if (!missing.isEmpty()) {
                plugin.getLogger().log(
                        Level.WARNING,
                        "语言 {0} 缺少 {1} 个键，将逐键回退到英语：{2}",
                        new Object[]{entry.getKey(), missing.size(), String.join(", ", missing)}
                );
            }
        }
    }
}
