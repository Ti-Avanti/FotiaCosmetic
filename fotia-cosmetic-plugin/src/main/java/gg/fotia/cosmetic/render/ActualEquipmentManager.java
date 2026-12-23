package gg.fotia.cosmetic.render;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.item.ItemFactory;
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
    private record StoredEquipment(ItemStack original, String cosmeticId, ItemFactory factory, CosmeticDefinition appearance) {}

    private final Map<UUID, EnumMap<CosmeticSlot, StoredEquipment>> escrow = new HashMap<>();
    private final Map<UUID, EnumMap<CosmeticSlot, String>> pausedAfterDeath = new HashMap<>();

    public ActualEquipmentManager(ActualItemCodec codec) {
        this.codec = codec;
    }

    public void reconcile(Player player, PlayerCosmeticSnapshot profile, ContentSnapshot content) {
        reconcile(player, profile, content, Map.of());
    }

    void reconcile(Player player, PlayerCosmeticSnapshot profile, ContentSnapshot content,
                   Map<CosmeticSlot, ActualEquipmentOverride> overrides) {
        UUID playerId = player.getUniqueId();
        if (content.settings().render().reEquipAfterDeath()) pausedAfterDeath.remove(playerId);
        var paused = pausedAfterDeath.get(playerId);
        for (CosmeticSlot slot : CosmeticSlot.values()) {
            if (!EquipmentSlots.physicalCosmeticSlot(slot)) {
                continue;
            }
            ActualEquipmentOverride override = overrides.get(slot);
            if (override != null) {
                if (override.movable()) { releaseMovable(player, slot, override.item()); continue; }
                ensure(player, slot, override.id(), content.itemFactory(), null, () -> override.item().clone());
                continue;
            }
            RenderMode mode = content.displayPolicy().mode(
                    content.settings().serverId(),
                    player.getWorld().getName(),
                    slot
            );
            Optional<CosmeticDefinition> definition = CosmeticSelectionResolver.resolve(profile, slot, content);
            if (paused != null && paused.containsKey(slot)) {
                // 仅暂停本次会话中死亡时的选择，避免后续装备事件或定时同步立即重新穿上。
                if (definition.isPresent() && definition.get().id().equals(paused.get(slot))) {
                    restore(player, slot);
                    continue;
                }
                paused.remove(slot);
            }
            if (mode != RenderMode.ACTUAL || definition.isEmpty() || definition.get().actualItem() == null) {
                restore(player, slot);
                continue;
            }
            ensure(player, slot, definition.get(), content);
        }
        if (paused != null && paused.isEmpty()) pausedAfterDeath.remove(playerId);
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
        var playerEscrow = escrow.get(player.getUniqueId());
        if (original == null && playerEscrow != null) {
            StoredEquipment stored = playerEscrow.remove(slot);
            if (stored != null) {
                original = stored.original().clone();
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
            // 新换入的装备可能与原件属性完全相同，是否已归还只看该槽位的托管记录。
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

    void onDeath(Player player, boolean keepInventory, boolean reEquip) {
        UUID id = player.getUniqueId();
        var stored = escrow.get(id);
        if (!reEquip && stored != null) {
            var paused = pausedAfterDeath.computeIfAbsent(id, ignored -> new EnumMap<>(CosmeticSlot.class));
            stored.forEach((slot, item) -> paused.put(slot, item.cosmeticId()));
        }
        if (!keepInventory) escrow.remove(id);
    }

    void onQuit(Player player, boolean restoreOnQuit) {
        UUID id = player.getUniqueId();
        pausedAfterDeath.remove(id);
        if (restoreOnQuit) {
            restoreAll(player);
            return;
        }
        // 完整载体已内嵌原装备。若退出前载体被外部改写，先交还仅在内存中保留的原件。
        var stored = escrow.get(id);
        if (stored == null) return;
        for (var slot : stored.keySet().toArray(CosmeticSlot[]::new)) {
            if (!codec.tagged(player.getInventory().getItem(EquipmentSlots.bukkit(slot)))) restore(player, slot);
        }
        escrow.remove(id);
    }

    private void ensure(
            Player player,
            CosmeticSlot slot,
            CosmeticDefinition definition,
            ContentSnapshot content
    ) {
        ensure(player, slot, definition.id(), content.itemFactory(), definition, () -> content.itemFactory().build(
                definition.actualItem(), player, definition.icon().text())
                .orElseThrow(() -> new IllegalStateException("无法构建实际时装物品：" + definition.id())));
    }

    private void ensure(Player player, CosmeticSlot slot, String cosmeticId, ItemFactory factory,
                        CosmeticDefinition definition, java.util.function.Supplier<ItemStack> appearance) {
        EquipmentSlot equipmentSlot = EquipmentSlots.bukkit(slot);
        PlayerInventory inventory = player.getInventory();
        ItemStack current = inventory.getItem(equipmentSlot);
        var stored = escrow.get(player.getUniqueId());
        var previous = stored == null ? null : stored.get(slot);
        if (previous != null && previous.factory() == factory && previous.appearance() == definition
                && codec.matches(current, player.getUniqueId(), slot, cosmeticId)) {
            return;
        }
        ItemStack cosmetic = appearance.get();
        if (codec.tagged(current)) {
            current = safeOriginal(current, player, slot);
        } else if (previous != null) {
            // 外部清空槽位时沿用原件；换入另一件装备时，先归还旧原件再托管新装备。
            restore(player, slot);
            current = inventory.getItem(equipmentSlot);
        }

        ItemStack original = current == null ? ItemStack.of(Material.AIR) : current.clone();
        ItemStack wrapped = codec.wrap(cosmetic, original, player.getUniqueId(), slot, cosmeticId);
        escrow.computeIfAbsent(player.getUniqueId(), ignored -> new EnumMap<>(CosmeticSlot.class))
                .put(slot, new StoredEquipment(original, cosmeticId, factory, definition));
        inventory.setItem(equipmentSlot, wrapped);
    }

    private ItemStack safeOriginal(ItemStack current, Player player, CosmeticSlot slot) {
        try {
            return codec.original(current);
        } catch (IllegalStateException exception) {
            var playerEscrow = escrow.get(player.getUniqueId());
            if (playerEscrow != null && playerEscrow.containsKey(slot)) {
                return playerEscrow.get(slot).original().clone();
            }
            throw exception;
        }
    }
}
