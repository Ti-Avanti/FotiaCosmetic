package gg.fotia.cosmetic.render;

import gg.fotia.cosmetic.api.TemporaryCosmeticService;
import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.config.ContentSnapshot;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

public final class TemporaryHeadCosmetics implements TemporaryCosmeticService, EquipmentOverrideContributor, Listener {
    private record Overlay(Plugin owner, String cosmetic, ItemStack item, ItemStack base,
                           boolean followSelection, int priority, long sequence, boolean movable) {
        Overlay(Plugin owner, String cosmetic, ItemStack item, ItemStack base, boolean followSelection, int priority, long sequence) {
            this(owner, cosmetic, item, base, followSelection, priority, sequence, false);
        }
    }
    private final Supplier<ContentSnapshot> content;
    private final RenderCoordinator renders;
    private final Map<UUID, Map<Plugin, Overlay>> overlays = new HashMap<>();
    private long sequence;

    public TemporaryHeadCosmetics(Supplier<ContentSnapshot> content, RenderCoordinator renders) { this.content = content; this.renders = renders; }
    private static void mainThread() { if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Temporary cosmetics must be changed on the server thread"); }
    @Override public boolean showHead(Plugin owner, UUID player, String cosmeticId, int priority) {
        mainThread();
        if (!owner.isEnabled()) return false;
        var current = content.get();
        var definition = current.catalog().find(cosmeticId).orElse(null);
        if (definition == null || !(definition.target() instanceof SlotTarget slot) || slot.slot() != CosmeticSlot.HEAD) return false;
        Player online = Bukkit.getPlayer(player);
        if (online != null && current.itemFactory().build(definition.visualItem(), online, definition.icon().text()).isEmpty()) return false;
        overlays.computeIfAbsent(player, id -> new HashMap<>()).put(owner, new Overlay(owner, cosmeticId, null, null, false, priority, ++sequence));
        renders.refresh(player); return true;
    }
    @Override public boolean showHeadItem(Plugin owner, UUID player, ItemStack visual, int priority) {
        mainThread(); if (!owner.isEnabled() || visual == null || visual.getType().isAir()) return false;
        ItemStack item = visual.clone(); item.setAmount(1);
        overlays.computeIfAbsent(player, id -> new HashMap<>()).put(owner, new Overlay(owner, "", item, null, false, priority, ++sequence));
        renders.refresh(player); return true;
    }
    @Override public boolean showActualHead(Plugin owner, UUID player, String cosmeticId,
            ItemStack base, boolean followSelection, int priority) {
        mainThread();
        if (!cosmeticId.isEmpty()) {
            var definition = content.get().catalog().find(cosmeticId).orElse(null);
            if (definition == null || !(definition.target() instanceof SlotTarget slot) || slot.slot() != CosmeticSlot.HEAD) return false;
        }
        return actual(owner, player, cosmeticId, null, base, followSelection, priority);
    }
    @Override public boolean showActualHeadItem(Plugin owner, UUID player, ItemStack visual, ItemStack base, int priority) {
        mainThread();
        if (visual == null || visual.getType().isAir()) return false;
        return actual(owner, player, "", visual, base, false, priority);
    }
    private boolean actual(Plugin owner, UUID player, String cosmetic, ItemStack visual,
            ItemStack base, boolean followSelection, int priority) {
        if (!owner.isEnabled() || base == null || base.getType().isAir()) return false;
        var values = overlays.computeIfAbsent(player, ignored -> new HashMap<>());
        Overlay old = values.get(owner);
        if (old == null || !old.cosmetic.equals(cosmetic) || !java.util.Objects.equals(old.item, visual)
                || !java.util.Objects.equals(old.base, base) || old.followSelection != followSelection || old.priority != priority)
            values.put(owner, new Overlay(owner, cosmetic, visual == null ? null : visual.clone(), base.clone(), followSelection, priority, ++sequence));
        renders.refresh(player);
        return true;
    }
    private Overlay selected(UUID player) {
        return overlays.getOrDefault(player, Map.of()).values().stream().filter(value -> value.owner.isEnabled())
                .max(Comparator.comparingInt(Overlay::priority).thenComparingLong(Overlay::sequence)).orElse(null);
    }
    @Override public boolean allowMovableHead(Plugin owner, UUID player, ItemStack base, int priority) {
        mainThread();
        if (!owner.isEnabled() || base == null || base.getType().isAir()) return false;
        var values = overlays.computeIfAbsent(player, ignored -> new HashMap<>()); Overlay old = values.get(owner);
        if (old == null || !old.movable || old.priority != priority || !base.equals(old.base))
            values.put(owner, new Overlay(owner, "", null, base.clone(), false, priority, ++sequence, true));
        renders.movableHead(player, base); renders.refresh(player); return true;
    }
    Map<CosmeticSlot, ActualEquipmentOverride> actual(Player player, PlayerCosmeticSnapshot profile, ContentSnapshot current) {
        Overlay overlay = selected(player.getUniqueId());
        if (overlay == null || overlay.base == null) return Map.of();
        if (overlay.movable) return Map.of(CosmeticSlot.HEAD, new ActualEquipmentOverride("movable/" + overlay.owner.getName(), overlay.base, true));
        String selected = overlay.followSelection
                ? CosmeticSelectionResolver.followingSelection(profile, CosmeticSlot.HEAD, current,
                        player.getWorld().getName(), overlay.cosmetic)
                : overlay.cosmetic;
        ItemStack appearance = overlay.item;
        if (appearance == null && !selected.isEmpty()) {
            var definition = current.catalog().find(selected)
                    .map(d -> gg.fotia.cosmetic.catalog.CosmeticDefinition.appearance(d, profile)).orElse(null);
            if (definition != null) appearance = current.itemFactory().build(
                    definition.actualItem() == null ? definition.visualItem() : definition.actualItem(), player, definition.icon().text()).orElse(null);
        }
        String id = "temporary/" + overlay.owner.getName() + "/" + overlay.sequence + "/"
                + gg.fotia.cosmetic.catalog.CosmeticDefinition.appearanceKey(selected, profile);
        return Map.of(CosmeticSlot.HEAD, new ActualEquipmentOverride(id, HeadEquipmentAppearance.apply(overlay.base, appearance)));
    }
    @Override public void clear(Plugin owner, UUID player) {
        mainThread();
        Map<Plugin, Overlay> values = overlays.get(player);
        if (values == null || values.remove(owner) == null) return;
        if (values.isEmpty()) overlays.remove(player);
        renders.refresh(player);
    }
    @Override public void clear(Plugin owner) { mainThread(); for (UUID player : List.copyOf(overlays.keySet())) clear(owner, player); }
    @EventHandler public void disabled(PluginDisableEvent event) { clear(event.getPlugin()); }
    @Override public void contribute(Player player, PlayerCosmeticSnapshot profile, ContentSnapshot current, Map<EquipmentSlot, ItemStack> equipment) {
        Overlay selected = selected(player.getUniqueId());
        if (selected != null && selected.base != null) { equipment.remove(EquipmentSlot.HEAD); return; }
        Map<Plugin, Overlay> values = overlays.get(player.getUniqueId()); if (values == null) return;
        values.values().stream().filter(value -> value.owner.isEnabled())
            .sorted(Comparator.comparingInt(Overlay::priority).thenComparingLong(Overlay::sequence).reversed())
            .map(value -> value.item != null ? java.util.Optional.of(value.item.clone()) : current.catalog().find(value.cosmetic)
                    .map(d -> gg.fotia.cosmetic.catalog.CosmeticDefinition.appearance(d, profile))
                    .flatMap(definition -> current.itemFactory().build(definition.visualItem(), player, definition.icon().text())))
            .filter(java.util.Optional::isPresent).findFirst().flatMap(value -> value)
            .ifPresent(item -> equipment.put(EquipmentSlot.HEAD, item));
    }
}
