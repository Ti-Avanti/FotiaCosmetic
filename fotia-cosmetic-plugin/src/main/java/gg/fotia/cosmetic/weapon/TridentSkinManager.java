package gg.fotia.cosmetic.weapon;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.profile.ProfileManager;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

public final class TridentSkinManager implements Listener {
    private final Supplier<ContentSnapshot> content;
    private final ProfileManager profiles;
    private final WeaponManager weapons;
    private final VirtualProjectileCodec codec;
    private final Set<UUID> activeVirtualTridents = new HashSet<>();

    public TridentSkinManager(
            Supplier<ContentSnapshot> content,
            ProfileManager profiles,
            WeaponManager weapons,
            VirtualProjectileCodec codec
    ) {
        this.content = content;
        this.profiles = profiles;
        this.weapons = weapons;
        this.codec = codec;
    }

    public void recoverLoadedProjectiles() {
        for (World world : Bukkit.getWorlds()) {
            for (Trident trident : world.getEntitiesByClass(Trident.class)) {
                restore(trident);
            }
        }
    }

    public void shutdown() {
        for (UUID entityId : Set.copyOf(activeVirtualTridents)) {
            Entity entity = Bukkit.getEntity(entityId);
            if (entity instanceof Trident trident) {
                restore(trident);
            }
        }
        activeVirtualTridents.clear();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity() instanceof Trident trident)
                || !(trident.getShooter() instanceof Player shooter)) {
            return;
        }
        Optional<PlayerCosmeticSnapshot> profile = profiles.onlineSnapshot(shooter.getUniqueId());
        ContentSnapshot snapshot = content.get();
        ItemStack originalCarrier = trident.getItem();
        if (weapons.weaponTagged(originalCarrier)) {
            ItemStack checked = weapons.normalizePickup(shooter, profile, snapshot, originalCarrier);
            if (checked != originalCarrier) trident.setItem(checked);
            if (weapons.currentActualCarrier(checked)) return;
            originalCarrier = checked;
        }
        if (profile.isEmpty()) {
            return;
        }
        Optional<WeaponManager.WeaponSelection> selection = weapons.selection(
                shooter,
                profile.get(),
                snapshot,
                originalCarrier
        );
        if (selection.isEmpty() || selection.get().mode() != RenderMode.VIRTUAL) {
            return;
        }
        ItemStack projectileAppearance = weapons.projectileAppearance(snapshot, selection.get());
        trident.setItem(codec.visual(projectileAppearance, originalCarrier));
        activeVirtualTridents.add(trident.getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onArrowPickup(PlayerPickupArrowEvent event) {
        if (!(event.getArrow() instanceof Trident trident)) {
            return;
        }
        ItemStack current = trident.getItem();
        ItemStack pickup = weapons.normalizePickup(
                event.getPlayer(),
                profiles.onlineSnapshot(event.getPlayer().getUniqueId()),
                content.get(),
                current
        );
        if (pickup != current) {
            trident.setItem(pickup);
            event.getItem().setItemStack(pickup.clone());
        }
        if (codec.tagged(current)) {
            activeVirtualTridents.remove(trident.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onItemPickup(EntityPickupItemEvent event) {
        ItemStack current = event.getItem().getItemStack();
        ItemStack pickup = event.getEntity() instanceof Player player
                ? weapons.normalizePickup(
                        player,
                        profiles.onlineSnapshot(player.getUniqueId()),
                        content.get(),
                        current
                )
                : weapons.restoreOriginal(current);
        if (pickup != current) {
            event.getItem().setItemStack(pickup);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity instanceof Trident trident
                    && codec.tagged(trident.getItem())
                    && !activeVirtualTridents.contains(trident.getUniqueId())) {
                restore(trident);
            }
        }
    }

    private void restore(Trident trident) {
        if (codec.tagged(trident.getItem())) {
            trident.setItem(codec.original(trident.getItem()));
        }
        activeVirtualTridents.remove(trident.getUniqueId());
    }
}
