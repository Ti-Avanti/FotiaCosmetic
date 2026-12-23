package gg.fotia.cosmetic.api.menu;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;
import org.bukkit.entity.Player;

/**
 * 外部分类只提供内存快照和经过权限校验的业务操作；所有方法由主线程调用。
 * snapshot 不得执行阻塞 I/O。异步操作完成后，菜单会在主线程刷新。
 */
public interface ExternalMenuProvider {
    String id();
    List<String> categories();
    /** 外部插件主动打开界面时，在时装菜单权限和服务就绪检查后调用。返回 true 表示已展示。 */
    default boolean presentMenu(org.bukkit.plugin.Plugin owner, Player player, String category) { return false; }
    ExternalMenuSnapshot snapshot(Player player, String category);
    /** 界面只会读取可见条目的图标。原有提供器仍可直接返回完整快照。 */
    default ExternalMenuSnapshot menuSnapshot(Player player, String category) { return snapshot(player, category); }
    /** 返回该分类有进阶记录的条目 ID。empty 表示不支持进阶，菜单还会校验当前所有权。 */
    default java.util.Optional<java.util.Set<String>> upgradedEntries(Player player, String category) {
        return java.util.Optional.empty();
    }
    CompletionStage<ExternalMenuResult> perform(Player player, String category, String entryId, ExternalMenuAction action);
    /** 数据变更通知允许从任意线程调用；关闭句柄后必须移除监听。 */
    default AutoCloseable subscribe(Consumer<UUID> changed) { return () -> {}; }
}
