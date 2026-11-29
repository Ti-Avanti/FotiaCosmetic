package gg.fotia.cosmetic.gui.config;

import java.util.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public record TrimMenuConfig(Map<String, Button> buttons) {
    public record Button(List<Integer> slots, MenuItemTemplate normal, MenuItemTemplate selected) {}
    /** 旧服只追加新增控件配置，已有布局、按钮和中文注释按原文保留。 */
    public static void install(org.bukkit.plugin.java.JavaPlugin plugin) {
        var path = plugin.getDataFolder().toPath().resolve("menus/sets.yml");
        try (var stream = plugin.getResource("menus/sets.yml")) {
            var installed = new YamlConfiguration();
            installed.load(path.toFile());
            if (installed.contains("trim-controls")) return;
            if (stream == null) throw new IllegalStateException("缺少内置套装菜单");
            String defaults = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            int start = defaults.indexOf("\ntrim-controls:");
            if (start < 0) throw new IllegalStateException("内置套装菜单缺少 trim-controls");
            String original = java.nio.file.Files.readString(path, StandardCharsets.UTF_8);
            String block = defaults.substring(start).replace("\r\n", "\n");
            if (original.contains("\r\n")) block = block.replace("\n", "\r\n");
            var temporary = java.nio.file.Files.createTempFile(path.getParent(), "sets-trims-", ".tmp");
            try {
                java.nio.file.Files.writeString(temporary, original + block, StandardCharsets.UTF_8);
                try { java.nio.file.Files.move(temporary, path, java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
                catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                    java.nio.file.Files.move(temporary, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            } finally { java.nio.file.Files.deleteIfExists(temporary); }
        } catch (Exception error) { throw new IllegalStateException("补充套装菜单纹饰控件配置失败", error); }
    }

    static TrimMenuConfig load(ConfigurationSection yaml, MenuTemplateParser parser) {
        var result = new LinkedHashMap<String,Button>();
        try (var stream = TrimMenuConfig.class.getResourceAsStream("/menus/sets.yml")) {
            if (stream == null) throw new IllegalStateException("缺少套装菜单资源");
            var defaults = YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8));
            for (var key : List.of("sets", "trims", "apply", "head", "chest", "legs", "feet")) {
                String path = "trim-controls." + key;
                var button = defaults.getConfigurationSection(path);
                var custom = yaml.getConfigurationSection(path);
                if (custom != null) SetMenuConfigLoader.merge(button, custom);
                var slots = List.copyOf(button.getIntegerList("slots"));
                if (slots.isEmpty() || slots.stream().anyMatch(slot -> slot < 0 || slot >= 54))
                    throw new IllegalArgumentException(path + ".slots 缺少有效槽位");
                result.put(key, new Button(slots, parser.parse(button.getConfigurationSection("normal"), true),
                        parser.parse(button.getConfigurationSection("selected"), true)));
            }
        } catch (java.io.IOException e) { throw new IllegalStateException(e); }
        return new TrimMenuConfig(Collections.unmodifiableMap(result));
    }
}
