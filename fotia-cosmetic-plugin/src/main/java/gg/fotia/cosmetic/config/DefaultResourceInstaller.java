package gg.fotia.cosmetic.config;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.List;
import java.util.Objects;

public final class DefaultResourceInstaller {
    private static final List<String> RESOURCES = List.of(
            "display-rules.yml",
            "cosmetics/default.yml",
            "menus/main.yml",
            "menus/weapons.yml",
            "languages/zh_cn.yml",
            "languages/zh_tw.yml",
            "languages/ja_jp.yml",
            "languages/ko_kr.yml",
            "languages/en_us.yml",
            "languages/de_de.yml",
            "languages/fr_fr.yml",
            "languages/pt_br.yml",
            "languages/es_es.yml"
    );

    private final JavaPlugin plugin;

    public DefaultResourceInstaller(JavaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    public void install() {
        plugin.saveDefaultConfig();
        for (String resource : RESOURCES) {
            File target = new File(plugin.getDataFolder(), resource);
            if (!target.isFile()) {
                plugin.saveResource(resource, false);
            }
        }
    }
}
