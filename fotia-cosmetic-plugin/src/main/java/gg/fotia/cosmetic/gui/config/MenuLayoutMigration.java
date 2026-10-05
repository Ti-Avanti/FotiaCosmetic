package gg.fotia.cosmetic.gui.config;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** 升级已发布的默认布局，定制布局保留位置并补齐新增配置。 */
public final class MenuLayoutMigration {
    private static final List<String> PREVIOUS_DEFAULT = List.of(
            "##M#W#G##", "LCCCCCCCR", "#SSSSSSS#", "#SSSSSSS#", "#SSSSSSS#", "P###U#X#N");

    private MenuLayoutMigration() {}

    public static void migrate(JavaPlugin plugin) {
        Path path = plugin.getDataFolder().toPath().resolve("menus/main.yml");
        try {
            var current = new YamlConfiguration();
            current.load(path.toFile());
            if (current.getInt("menu-version", 1) != 2) return;
            var stream = plugin.getResource("menus/main.yml");
            if (stream == null) throw new IllegalStateException("缺少默认主菜单");
            YamlConfiguration defaults;
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                defaults = YamlConfiguration.loadConfiguration(reader);
            }
            Path backup = path.resolveSibling("main.yml.before-layout-v3.bak");
            if (!Files.exists(backup)) Files.copy(path, backup);
            var knownRoles = defaults.getConfigurationSection("roles").getKeys(false).stream()
                    .filter(key -> !key.equals("back") && !key.equals("empty")).toList();
            boolean standard = current.getStringList("layout").equals(PREVIOUS_DEFAULT)
                    && knownRoles.stream().allMatch(key ->
                            defaults.getString("roles." + key).equals(current.getString("roles." + key)));
            if (standard) {
                current.set("layout", defaults.get("layout"));
                current.set("roles", defaults.get("roles"));
            } else {
                ConfigurationSection roles = current.getConfigurationSection("roles");
                if (roles == null) throw new IllegalArgumentException("roles 缺失");
                Set<Character> used = new HashSet<>();
                knownRoles.forEach(key -> {
                    String text = roles.getString(key, "");
                    if (text.length() == 1) used.add(text.charAt(0));
                });
                // 旧版本允许未绑定字符表示空格，将这些字符归一为显式空格角色。
                char empty = freeCharacter(used, '.');
                used.add(empty);
                current.set("roles.empty", String.valueOf(empty));
                current.set("layout", current.getStringList("layout").stream().map(row -> {
                    StringBuilder result = new StringBuilder();
                    for (char value : row.toCharArray()) result.append(used.contains(value) ? value : empty);
                    return result.toString();
                }).toList());
                current.set("roles.back", String.valueOf(freeCharacter(used, 'B')));
            }
            ConfigurationSection back = defaults.getConfigurationSection("controls.back");
            if (back != null) for (String key : back.getKeys(true)) {
                String target = "controls.back." + key;
                if (!back.isConfigurationSection(key) && !current.contains(target)) {
                    current.set(target, back.get(key));
                    current.setComments(target, back.getComments(key));
                }
            }
            current.set("menu-version", 3);
            Files.writeString(path, current.saveToString(), StandardCharsets.UTF_8);
            plugin.getLogger().info(standard
                    ? "已升级 main.yml：每类三格、27 个皮肤位置和返回按钮；旧配置已备份。"
                    : "已升级 main.yml 配置版本并保留定制布局；可在 layout 添加 roles.back 对应字符显示返回按钮。");
        } catch (Exception error) {
            throw new IllegalStateException("菜单布局升级失败，请检查 main.yml 和升级前备份", error);
        }
    }

    private static char freeCharacter(Set<Character> used, char preferred) {
        if (!used.contains(preferred)) return preferred;
        for (char value : "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789".toCharArray())
            if (!used.contains(value)) return value;
        throw new IllegalArgumentException("roles 没有可分配的菜单字符");
    }
}
