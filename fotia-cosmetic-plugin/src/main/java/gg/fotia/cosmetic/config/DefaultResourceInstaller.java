package gg.fotia.cosmetic.config;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.List;
import java.util.Objects;

public final class DefaultResourceInstaller {
    private static final List<String> RESOURCES = List.of(
            "display-rules.yml",
            "armor-trims.yml",
            "upgrade-groups.yml",
            "fotiamodel.yml",
            "futureui-preview.yml",
            "previews/wardrobe-stage.png",
            "default-cosmetics.yml",
            "cosmetics/default.yml",
            "cosmetics/parachutes.yml",
            "menus/main.yml",
            "menus/weapons.yml",
            "menus/legendary.yml",
            "menus/sets.yml",
            "menus/filters.yml",
            "rarities.yml",
            "sets/default.yml",
            "sets/series.yml",
            "languages/zh_cn.yml",
            "languages/zh_tw.yml",
            "languages/ja_jp.yml",
            "languages/ko_kr.yml",
            "languages/en_us.yml",
            "languages/de_de.yml",
            "languages/fr_fr.yml",
            "languages/pt_br.yml",
            "languages/es_es.yml",
            "languages/vi_vn.yml",
            "languages/th_th.yml"
    );

    private final JavaPlugin plugin;

    public DefaultResourceInstaller(JavaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    public void install() {
        plugin.saveDefaultConfig();
        NetworkConfigMigration.install(plugin);
        for (String resource : RESOURCES) {
            File target = new File(plugin.getDataFolder(), resource);
            if (!target.isFile()) {
                plugin.saveResource(resource, false);
            }
        }
        // 同时安装自定义物品与 CraftEngine 时补齐传奇皮肤示例，使用现有传奇武器资源包。
        if (plugin.getServer().getPluginManager().getPlugin("FotiaProfessions") != null
                && !new File(plugin.getDataFolder(), "cosmetics/professions.yml").isFile()) {
            plugin.saveResource("cosmetics/professions.yml", false);
        }
        // 默认目录和皮肤元数据必须能在没有实际物品插件的大厅服安装。
        {
            for (String id : List.of("lava_sword", "chainsaw", "emerald_sword", "dragon_sword", "armadillo_cannon",
                    "toxic_crossbow", "puffer_cannon", "sonic_crossbow", "guardian_cannon", "bee_gun", "poseidon_trident",
                    "jiefeng", "blood_blade", "soul_lantern", "iron_vest", "legendary_2026")) {
                String resource = "cosmetics/legendary/" + id + ".yml";
                if (!new File(plugin.getDataFolder(), resource).isFile()) plugin.saveResource(resource, false);
            }
        }
        gg.fotia.cosmetic.gui.config.LegendaryMenuMigration.migrate(plugin);
        gg.fotia.cosmetic.gui.config.TrimMenuConfig.install(plugin);
        gg.fotia.cosmetic.gui.config.UnifiedMenuMigration.migrate(plugin);
        gg.fotia.cosmetic.gui.config.MenuLayoutMigration.migrate(plugin);
        gg.fotia.cosmetic.gui.config.MenuVisibilityMigration.migrate(plugin);
        gg.fotia.cosmetic.gui.config.MenuButtonMigration.migrate(plugin);
        gg.fotia.cosmetic.gui.config.ExternalMenuMigration.migrate(plugin);
        gg.fotia.cosmetic.gui.config.MenuMaterialMigration.migrate(plugin);
        gg.fotia.cosmetic.gui.config.FutureUiWardrobeMigration.migrate(plugin);
    }
}
