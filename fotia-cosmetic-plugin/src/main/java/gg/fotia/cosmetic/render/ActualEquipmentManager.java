package gg.fotia.cosmetic.render;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class ActualEquipmentManager {
    private final ActualItemCodec codec;
    private final Map<UUID, EnumMap<CosmeticSlot, ItemStack>> escrow = new HashMap<>();

    public ActualEquipmentManager(ActualItemCodec codec) {
        this.codec = codec;
    }

    public void reconcile(Player player, PlayerCosmeticSnapshot profile, ContentSnapshot content) {
        reconcile(player, profile, content, Map.of());
    }

    void reconcile(Player player, PlayerCosmeticSnapshot profile, ContentSnapshot content,
                   Map<CosmeticSlot, ActualEquipmentOverride> overrides) {
        for (CosmeticSlot slot : CosmeticSlot.values()) {
            if (!EquipmentSlots.physicalCosmeticSlot(slot)) {
                continue;
            }
            ActualEquipmentOverride override = overrides.get(slot);
            if (override != null) {
                if (override.movable()) { releaseMovable(player, slot, override.item()); continue; }
                ensure(player, slot, override.id(), () -> override.item().clone());
                continue;
            }
            RenderMode mode = content.displayPolicy().mode(
                    content.settings().serverId(),
                    player.getWorld().getName(),
                    slot
            );
            Optional<CosmeticDefinition> definition = CosmeticSelectionResolver.resolve(profile, slot, content);
            if (mode != RenderMode.ACTUAL || definition.isEmpty() || definition.get().actualItem() == null) {
                restore(player, slot);
                continue;
            }
            ensure(player, slot, definition.get(), content);
        }
    }

    public void restoreAll(Player player) {
        for (CosmeticSlot slot : CosmeticSlot.values()) {
            if (EquipmentSlots.physicalCosmeticSlot(slot)) {
                restore(player, slot);
            }
        }
        escrow.remove(player.getUniqueId());
    }

    public void restore(Player player, CosmeticSlot slot) {
        EquipmentSlot equipmentSlot = EquipmentSlots.bukkit(slot);
        if (equipmentSlot == null) {
            return;
        }
        PlayerInventory inventory = player.getInventory();
        ItemStack current = inventory.getItem(equipmentSlot);
        ItemStack original = null;
        if (codec.tagged(current)) {
            original = safeOriginal(current, player, slot);
        }
        EnumMap<CosmeticSlot, ItemStack> playerEscrow = escrow.get(player.getUniqueId());
        if (original == null && playerEscrow != null) {
            ItemStack stored = playerEscrow.remove(slot);
            if (stored != null) {
                original = stored.clone();
            }
        } else if (playerEscrow != null) {
            playerEscrow.remove(slot);
        }
        if (playerEscrow != null && playerEscrow.isEmpty()) {
            escrow.remove(player.getUniqueId());
        }
        if (original == null) {
            return;
        }
        if (codec.tagged(current) || current == null || current.getType().isAir()) {
            inventory.setItem(equipmentSlot, original);
        } else if (!original.getType().isAir()) {
            Map<Integer, ItemStack> leftovers = inventory.addItem(original);
            leftovers.values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
        }
    }

    public boolean tagged(ItemStack item) {
        return codec.tagged(item);
    }
    /** 将旧的锁槽载体交还为真实装备；之后槽位为空也不会再创建装备或恢复托管副本。 */
    void releaseMovable(Player player, CosmeticSlot slot, ItemStack fallback) {
        EquipmentSlot equipmentSlot = EquipmentSlots.bukkit(slot);
        ItemStack current = player.getInventory().getItem(equipmentSlot);
        if (codec.tagged(current)) {
            ItemStack original = safeOriginal(current, player, slot);
            player.getInventory().setItem(equipmentSlot, original.getType().isAir() ? fallback.clone() : original);
        }
        var stored = escrow.get(player.getUniqueId());
        if (stored != null) { stored.remove(slot); if (stored.isEmpty()) escrow.remove(player.getUniqueId()); }
    }

    public boolean hasActualEquipment(Player player) {
        for (CosmeticSlot slot : CosmeticSlot.values()) {
            EquipmentSlot equipmentSlot = EquipmentSlots.bukkit(slot);
            if (equipmentSlot != null && codec.tagged(player.getInventory().getItem(equipmentSlot))) {
                return true;
            }
        }
        return false;
    }

    public ItemStack unwrapLoose(ItemStack item) {
        return codec.tagged(item) ? codec.original(item) : item;
    }

    public void clearEscrow(UUID playerId) {
        escrow.remove(playerId);
    }

    private void ensure(
            Player player,
            CosmeticSlot slot,
            CosmeticDefinition definition,
            ContentSnapshot content
    ) {
        ensure(player, slot, definition.id(), () -> content.itemFactory().build(
                definition.actualItem(), player, definition.icon().text())
                .orElseThrow(() -> new IllegalStateException("无法构建实际时装物品：" + definition.id())));
    }

    private void ensure(Player player, CosmeticSlot slot, String cosmeticId,
                        java.util.function.Supplier<ItemStack> appearance) {
        EquipmentSlot equipmentSlot = EquipmentSlots.bukkit(slot);
        PlayerInventory inventory = player.getInventory();
        ItemStack current = inventory.getItem(equipmentSlot);
        if (codec.matches(current, player.getUniqueId(), slot, cosmeticId)) {
            return;
        }
        if (codec.tagged(current)) {
            current = safeOriginal(current, player, slot);
            inventory.setItem(equipmentSlot, current);
        }

        ItemStack original = current == null ? ItemStack.of(Material.AIR) : current.clone();
        ItemStack wrapped = codec.wrap(appearance.get(), original, player.getUniqueId(), slot, cosmeticId);
        escrow.computeIfAbsent(player.getUniqueId(), ignored -> new EnumMap<>(CosmeticSlot.class))
                .put(slot, original.clone());
        inventory.setItem(equipmentSlot, wrapped);
    }

    private ItemStack safeOriginal(ItemStack current, Player player, CosmeticSlot slot) {
        try {
            return codec.original(current);
        } catch (IllegalStateException exception) {
            EnumMap<CosmeticSlot, ItemStack> playerEscrow = escrow.get(player.getUniqueId());
            if (playerEscrow != null && playerEscrow.containsKey(slot)) {
                return playerEscrow.get(slot).clone();
            }
            throw exception;
        }
    }
}
