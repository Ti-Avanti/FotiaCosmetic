package gg.fotia.cosmetic.integration.craftengine;

import gg.fotia.cosmetic.FotiaCosmeticPlugin;
import net.momirealms.craftengine.bukkit.api.event.CraftEngineReloadEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.Objects;

public final class CraftEngineLifecycleListener implements Listener {
    private final FotiaCosmeticPlugin plugin;

    public CraftEngineLifecycleListener(FotiaCosmeticPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCraftEngineReload(CraftEngineReloadEvent event) {
        plugin.getServer().getScheduler().runTask(plugin, this::synchronizeCatalog);
    }

    private void synchronizeCatalog() {
        if (!plugin.isEnabled()) {
            return;
        }
        try {
            plugin.reloadRuntimeContent();
            plugin.getLogger().info(
                    "CraftEngine 时装目录同步完成，有效时装：" + plugin.content().catalog().definitions().size()
            );
        } catch (Exception exception) {
            plugin.getLogger().severe("CraftEngine 重载后同步时装目录失败：" + exception.getMessage());
        }
    }
}
