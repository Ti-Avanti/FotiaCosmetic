package gg.fotia.cosmetic.api;

import java.util.UUID;
import org.bukkit.plugin.Plugin;

/** 主线程调用；临时显示不会修改玩家已保存的时装选择。 */
public interface TemporaryCosmeticService {
    boolean showHead(Plugin owner, UUID player, String cosmeticId, int priority);
    /** 临时物品外观不会写入玩家拥有列表或改变真实装备；实现必须复制传入物品。 */
    default boolean showHeadItem(Plugin owner, UUID player, org.bukkit.inventory.ItemStack visual, int priority) { return false; }
    /** 真实头盔：保留 base 的材质、护甲属性与附魔，使用时装外观；空 ID 允许使用原版外观。 */
    default boolean showActualHead(Plugin owner, UUID player, String cosmeticId,
            org.bukkit.inventory.ItemStack base, boolean followSelection, int priority) { return false; }
    /** 使用直接提供的外观创建真实头盔，实现必须复制两个物品。 */
    default boolean showActualHeadItem(Plugin owner, UUID player, org.bukkit.inventory.ItemStack visual,
            org.bukkit.inventory.ItemStack base, int priority) { return false; }
    /** 由调用方管理可移动的真实头盔；空装备槽不补发，抑制通常的固定头部时装覆盖。base 仅用于迁移旧锁槽载体。 */
    default boolean allowMovableHead(Plugin owner, UUID player, org.bukkit.inventory.ItemStack base, int priority) { return false; }
    void clear(Plugin owner, UUID player);
    void clear(Plugin owner);
}
