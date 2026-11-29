package gg.fotia.cosmetic.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class CosmeticMenuHolder implements InventoryHolder {
    private final UUID playerId;
    private MenuState state;
    private final Map<Integer, MenuAction> actions = new HashMap<>();
    private Inventory inventory;
    int informationSlot = -1;
    WardrobeTrims trimPage;
    WardrobeEffects effects;
    private gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot lastProfile;
    private long nextExpiration = Long.MAX_VALUE;
    void profile(gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot value) {
        lastProfile = value;
        nextExpiration = value == null ? Long.MAX_VALUE : SetMenuData.nextExpiration(value, System.currentTimeMillis());
    }
    boolean needsRefresh(gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot value) {
        return !java.util.Objects.equals(lastProfile, value) || System.currentTimeMillis() >= nextExpiration;
    }
    private net.kyori.adventure.text.Component renderedTitle;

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
    void renderedTitle(net.kyori.adventure.text.Component title) { renderedTitle = title; }
    net.kyori.adventure.text.Component renderedTitle() { return renderedTitle; }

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

    void refreshFrom(CosmeticMenuHolder rendered) {
        state = rendered.state;
        informationSlot = rendered.informationSlot;
        trimPage = rendered.trimPage;
        effects = rendered.effects;
        renderedTitle = rendered.renderedTitle;
        actions.clear(); actions.putAll(rendered.actions);
        lastProfile = rendered.lastProfile; nextExpiration = rendered.nextExpiration;
        var next = rendered.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++)
            if (!java.util.Objects.equals(inventory.getItem(slot), next.getItem(slot))) inventory.setItem(slot, next.getItem(slot));
    }

    @Override
    public @NotNull Inventory getInventory() {
        if (inventory == null) {
            throw new IllegalStateException("菜单 Inventory 尚未创建");
        }
        return inventory;
    }
}
