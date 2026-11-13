package gg.fotia.cosmetic.gui;

import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

/** 同尺寸菜单沿用现有窗口，合并标题、按钮和内容。 */
final class InventoryMenuPresenter {
    private final MenuTitlePackets titles;

    InventoryMenuPresenter(MenuTitlePackets titles) { this.titles = titles; }

    void show(Player player, Inventory inventory) {
        var view = player.getOpenInventory();
        if (view.getTopInventory().getHolder() instanceof CosmeticMenuHolder current
                && current.playerId().equals(player.getUniqueId()) && view.getTopInventory().getSize() == inventory.getSize()) {
            var rendered = (CosmeticMenuHolder) inventory.getHolder();
            boolean changedTitle = !java.util.Objects.equals(current.renderedTitle(), rendered.renderedTitle());
            current.refreshFrom(rendered);
            if (!changedTitle || titles.update(player, rendered.renderedTitle())) return;
        }
        // 尚未收到窗口信息或尺寸改变时，使用 Paper 的完整 Component 标题打开。
        titles.forget(player.getUniqueId());
        player.openInventory(inventory);
    }
}
