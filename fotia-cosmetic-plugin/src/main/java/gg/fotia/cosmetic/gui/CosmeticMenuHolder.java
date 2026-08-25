package gg.fotia.cosmetic.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class CosmeticMenuHolder implements InventoryHolder {
    private final UUID playerId;
    private final MenuState state;
    private final Map<Integer, MenuAction> actions = new HashMap<>();
    private Inventory inventory;

    public CosmeticMenuHolder(UUID playerId, MenuState state) {
        this.playerId = playerId;
        this.state = state;
    }

    public UUID playerId() {
        return playerId;
    }

    public MenuState state() {
        return state;
    }

    public void inventory(Inventory inventory) {
        if (this.inventory != null) {
            throw new IllegalStateException("菜单 Inventory 只能设置一次");
        }
        this.inventory = inventory;
    }

    public void action(int slot, MenuAction action) {
        actions.put(slot, action);
    }

    public MenuAction action(int slot) {
        return actions.get(slot);
    }

    @Override
    public @NotNull Inventory getInventory() {
        if (inventory == null) {
            throw new IllegalStateException("菜单 Inventory 尚未创建");
        }
        return inventory;
    }
}
