package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.gui.config.MenuUiOptions;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

/** 只保存玩家的菜单尺寸，不改变管理员选择的 UI 引擎。仅在服务器主线程访问。 */
final class MenuLayoutPreference {
    private static final NamespacedKey KEY=new NamespacedKey("fotiacosmetic","menu-layout");
    private MenuLayoutPreference() {}
    static boolean compact(Player player,MenuUiOptions options){
        String value=player.getPersistentDataContainer().get(KEY,PersistentDataType.STRING);
        return value==null?options.compactByDefault():value.equals("compact");
    }
    static void set(Player player,boolean compact){
        player.getPersistentDataContainer().set(KEY,PersistentDataType.STRING,compact?"compact":"standard");
    }
}
