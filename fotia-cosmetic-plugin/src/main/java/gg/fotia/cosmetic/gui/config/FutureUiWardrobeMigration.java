package gg.fotia.cosmetic.gui.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** 仅升级旧默认衣橱的容量，自定义菜单 ID 和其他容量保持原配置。 */
public final class FutureUiWardrobeMigration {
    private FutureUiWardrobeMigration() { }
    public static void migrate(JavaPlugin plugin) {
        var root = plugin.getDataFolder().toPath();
        try {
            var path = root.resolve("menus/main.yml");
            var yaml = new YamlConfiguration(); yaml.load(path.toFile());
            if (!yaml.contains("futureui.wardrobe-version")) {
                var backup = path.resolveSibling("main.yml.before-wardrobe.bak");
                if (!Files.exists(backup)) Files.copy(path, backup);
                if (yaml.getString("futureui.menu", "").equals("fotiacosmetic/wardrobe")
                        && yaml.getInt("futureui.page-size", 4) == 4) yaml.set("futureui.page-size", 12);
                if (yaml.getString("futureui.compact.menu", "").equals("fotiacosmetic/wardrobe_compact")) {
                    if (yaml.getInt("futureui.compact.page-size", 2) == 2) yaml.set("futureui.compact.page-size", 24);
                    if (yaml.getInt("futureui.compact.category-page-size", 2) == 2) yaml.set("futureui.compact.category-page-size", 3);
                }
                yaml.set("futureui.wardrobe-version", 1);
                Files.writeString(path, yaml.saveToString(), StandardCharsets.UTF_8);
            }
            boolean changed = installViewOptions(yaml,"futureui.",false);
            changed |= installViewOptions(yaml,"futureui.compact.",true);
            if (changed) Files.writeString(path,yaml.saveToString(),StandardCharsets.UTF_8);
            path = root.resolve("futureui-preview.yml");
            yaml = new YamlConfiguration(); yaml.load(path.toFile());
            if (!yaml.contains("stage-background")) {
                yaml.set("stage-background", "wardrobe-stage.png");
                yaml.setComments("stage-background", java.util.List.of("衣橱大预览的舞台背景，相对于 previews；留空可关闭。"));
                Files.writeString(path, yaml.saveToString(), StandardCharsets.UTF_8);
            }
        } catch (Exception error) {
            throw new IllegalStateException("FutureUI 衣橱配置升级失败", error);
        }
    }
    private static boolean installViewOptions(YamlConfiguration yaml,String prefix,boolean compact) {
        var defaults=java.util.Map.<String,Object>of(
                "default-view",compact?"grid":"cards",
                "cards-page-size",compact?6:yaml.getInt(prefix+"page-size",12),
                "grid-page-size",compact?yaml.getInt(prefix+"page-size",24):24,
                "preview-width",compact?144:192,"preview-height",compact?180:189);
        boolean changed=false;
        for(var entry:defaults.entrySet())if(!yaml.contains(prefix+entry.getKey())){
            yaml.set(prefix+entry.getKey(),entry.getValue());changed=true;
        }
        if(changed){
            yaml.setComments(prefix+"default-view",java.util.List.of("默认展示方式：cards 或 grid；切换不改变画布尺寸。"));
            yaml.setComments(prefix+"preview-width",java.util.List.of("预览实际渲染像素，宽高均为 32..192；在后台计算，避免低分辨率放大。"));
        }
        return changed;
    }
}
