package gg.fotia.cosmetic.weapon;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.render.ActualEquipmentManager;
import gg.fotia.cosmetic.render.EquipmentOverrideContributor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.Map;
import java.util.Optional;

public final class WeaponManager implements EquipmentOverrideContributor {
    private final WeaponItemCodec codec;
    private final WeaponAppearanceApplier appearances;
    private final WeaponResolver resolver;
    private final BoundWeaponSkins boundSkins;
    private final ActualEquipmentManager actualEquipment;
    private final VirtualProjectileCodec projectiles;

    public WeaponManager(
            WeaponItemCodec codec,
            WeaponAppearanceApplier appearances,
            WeaponResolver resolver,
            ActualEquipmentManager actualEquipment,
            VirtualProjectileCodec projectiles
    ) {
        this.codec = codec;
        this.appearances = appearances;
        this.resolver = resolver;
        this.boundSkins = new BoundWeaponSkins(codec, resolver, appearances);
        this.actualEquipment = actualEquipment;
        this.projectiles = projectiles;
    }

    @Override
    public void contribute(
            Player player,
            PlayerCosmeticSnapshot profile,
            ContentSnapshot content,
            Map<EquipmentSlot, ItemStack> overrides
    ) {
        reconcileStoredWeapons(player, profile, content);
        processHand(player, profile, content, EquipmentSlot.HAND, overrides);
        processHand(player, profile, content, EquipmentSlot.OFF_HAND, overrides);
    }

    public Optional<WeaponSelection> selection(
            Player player,
            PlayerCosmeticSnapshot profile,
            ContentSnapshot content,
            ItemStack item
    ) {
        if (item == null || item.getType().isAir() || actualEquipment.tagged(item)) {
            return Optional.empty();
        }
        ItemStack original = codec.tagged(item) ? codec.original(item) : item.clone();
        return resolver.selected(player, profile, content, original).flatMap(resolved ->
                content.itemFactory().build(resolved.definition().visualItem(), player)
                        .map(template -> new WeaponSelection(
                                resolved.weaponType(),
                                resolved.definition(),
                                original,
                                appearances.apply(original, template, resolved.definition()),
                                content.displayPolicy().weaponMode(
                                        content.settings().serverId(),
                                        player.getWorld().getName(),
                                        (WeaponTarget) resolved.definition().target()
                                ),
                                profile.playerId().toString(),
                                profile.upgradedCosmetics().contains(resolved.definition().id())
                        ))
        );
    }

    public ItemStack projectileAppearance(ContentSnapshot content, WeaponSelection selection) {
        return content.itemFactory().prepareServerCarrier(
                selection.definition().visualItem(),
                selection.appearance()
        );
    }

    public ItemStack applyActualSkin(Player player, Optional<PlayerCosmeticSnapshot> profile, ContentSnapshot content, ItemStack original) {
        ItemStack checked = boundSkins.reconcile(player, profile, content, original, false);
        if (profile.isEmpty() || codec.currentCarrier(checked)) return checked.clone();
        return selection(player, profile.get(), content, checked).filter(selected -> selected.mode() == RenderMode.ACTUAL)
                .map(selected -> activateActual(content, selected)).orElseGet(checked::clone);
    }

    ItemStack activateActual(ContentSnapshot content, WeaponSelection selection) {
        ItemStack carrier = projectileAppearance(content, selection);
        ItemStack active = codec.active(
                carrier,
                selection.original(),
                selection.definition().id(),
                selection.weaponType()
        );
        return selection.owner() == null ? active : codec.bind(active, selection.owner(), selection.advanced());
    }

    ItemStack normalizePickup(
            Player player,
            Optional<PlayerCosmeticSnapshot> profile,
            ContentSnapshot content,
            ItemStack item
    ) {
        ItemStack candidate = projectiles.tagged(item) ? projectiles.original(item) : item;
        return boundSkins.reconcile(player, profile, content, candidate, true);
    }

    public ItemStack restoreOriginal(ItemStack item) {
        ItemStack candidate = projectiles.tagged(item) ? projectiles.original(item) : item;
        return codec.tagged(candidate) ? codec.original(candidate) : candidate;
    }

    public boolean weaponTagged(ItemStack item) {
        return codec.tagged(item);
    }

    public boolean currentActualCarrier(ItemStack item) {
        return codec.currentCarrier(item);
    }

    private void processHand(
            Player player,
            PlayerCosmeticSnapshot profile,
            ContentSnapshot content,
            EquipmentSlot hand,
            Map<EquipmentSlot, ItemStack> overrides
    ) {
        ItemStack current = handItem(player, hand);
        if (current == null || current.getType().isAir() || actualEquipment.tagged(current)) {
            return;
        }
        if (codec.currentCarrier(current)) {
            return;
        }
        selection(player, profile, content, current).ifPresent(selected -> {
            if (selected.mode() == RenderMode.ACTUAL) {
                setHandItem(player, hand, activateActual(content, selected));
            } else if (selected.mode() == RenderMode.VIRTUAL) {
                overrides.put(hand, selected.appearance());
            }
        });
    }

    private void reconcileStoredWeapons(
            Player player,
            PlayerCosmeticSnapshot profile,
            ContentSnapshot content
    ) {
        PlayerInventory inventory = player.getInventory();
        ItemStack[] stored = inventory.getStorageContents();
        for (int slot = 0; slot < stored.length; slot++) {
            ItemStack current = stored[slot];
            ItemStack normalized = normalizeTagged(player, profile, current, content);
            if (normalized != current) {
                inventory.setItem(slot, normalized);
            }
        }
        ItemStack offHand = inventory.getItemInOffHand();
        ItemStack normalizedOffHand = normalizeTagged(player, profile, offHand, content);
        if (normalizedOffHand != offHand) {
            inventory.setItemInOffHand(normalizedOffHand);
        }
    }

    private ItemStack normalizeTagged(
            Player player,
            PlayerCosmeticSnapshot profile,
            ItemStack item,
            ContentSnapshot content
    ) {
        if (item != null && projectiles.tagged(item)) {
            return projectiles.original(item);
        }
        return boundSkins.reconcile(player, Optional.of(profile), content, item, false);
    }

    private ItemStack handItem(Player player, EquipmentSlot hand) {
        return hand == EquipmentSlot.HAND
                ? player.getInventory().getItemInMainHand()
                : player.getInventory().getItemInOffHand();
    }

    private void setHandItem(Player player, EquipmentSlot hand, ItemStack item) {
        if (hand == EquipmentSlot.HAND) {
            player.getInventory().setItemInMainHand(item);
        } else {
            player.getInventory().setItemInOffHand(item);
        }
    }

    public record WeaponSelection(
            WeaponType weaponType,
            CosmeticDefinition definition,
            ItemStack original,
            ItemStack appearance,
            RenderMode mode,
            String owner,
            boolean advanced
    ) {
        public WeaponSelection(WeaponType type, CosmeticDefinition definition, ItemStack original,
                               ItemStack appearance, RenderMode mode) {
            this(type, definition, original, appearance, mode, null, false);
        }

        public WeaponSelection {
            original = original.clone();
            appearance = appearance.clone();
        }
    }
}
