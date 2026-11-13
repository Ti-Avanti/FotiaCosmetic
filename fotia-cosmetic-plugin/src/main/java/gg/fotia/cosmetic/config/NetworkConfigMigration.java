package gg.fotia.cosmetic.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

final class NetworkConfigMigration {
    static void install(JavaPlugin plugin) {
        var path = plugin.getDataFolder().toPath().resolve("config.yml");
        try (var stream = plugin.getResource("config.yml")) {
            if (stream == null) throw new IOException("缺少默认 config.yml");
            var defaults = YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8));
            var current = new YamlConfiguration();
            current.loadFromString(Files.readString(path, StandardCharsets.UTF_8));
            boolean changed = false;
            for (String key : defaults.getConfigurationSection("network").getKeys(false)) {
                String setting = "network." + key;
                if (!current.contains(setting)) {
                    current.set(setting, defaults.get(setting));
                    current.setComments(setting, defaults.getComments(setting));
                    changed = true;
                }
            }
            if (changed) Files.writeString(path, current.saveToString(), StandardCharsets.UTF_8);
        } catch (IOException | org.bukkit.configuration.InvalidConfigurationException error) {
            throw new IllegalStateException("补齐跨服配置失败", error);
        }
    }
}
