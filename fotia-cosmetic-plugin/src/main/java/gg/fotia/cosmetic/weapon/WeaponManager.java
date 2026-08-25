package gg.fotia.cosmetic.weapon;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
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
        return resolver.selected(profile, content.catalog(), original).flatMap(resolved ->
                content.itemFactory().build(resolved.definition().visualItem(), player)
                        .map(template -> new WeaponSelection(
                                resolved.weaponType(),
                                resolved.definition(),
                                original,
                                appearances.apply(original, template, resolved.definition()),
                                content.displayPolicy().weaponMode(
                                        content.settings().serverId(),
                                        player.getWorld().getName(),
                                        resolved.weaponType()
                                )
                        ))
        );
    }

    public ItemStack restoreOriginal(ItemStack item) {
        return codec.tagged(item) ? codec.original(item) : item.clone();
    }

    public boolean weaponTagged(ItemStack item) {
        return codec.tagged(item);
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
        Optional<WeaponSelection> selected = selection(player, profile, content, current);
        WeaponType storedType = codec.weaponType(current).orElse(null);
        WeaponType effectiveType = selected.map(WeaponSelection::weaponType).orElse(storedType);
        if (effectiveType == null) {
            return;
        }
        RenderMode mode = content.displayPolicy().weaponMode(
                content.settings().serverId(),
                player.getWorld().getName(),
                effectiveType
        );

        if (mode == RenderMode.ACTUAL) {
            if (selected.isPresent()) {
                WeaponSelection value = selected.get();
                if (!codec.matches(current, value.definition().id(), value.weaponType(), true)) {
                    ItemStack activated = codec.active(
                            value.appearance(),
                            value.original(),
                            value.definition().id(),
                            value.weaponType()
                    );
                    setHandItem(player, hand, activated);
                }
            }
            return;
        }

        ItemStack normalized = current;
        if (codec.tagged(current) && codec.active(current)) {
            normalized = codec.dormant(current);
            setHandItem(player, hand, normalized);
        }
        if (mode == RenderMode.VIRTUAL && selected.isPresent()) {
            overrides.put(hand, selected.get().appearance());
        }
    }

    private void reconcileStoredWeapons(
            Player player,
            PlayerCosmeticSnapshot profile,
            ContentSnapshot content
    ) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getStorageContents().length; slot++) {
            ItemStack current = inventory.getItem(slot);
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
        if (item == null || !codec.tagged(item)) {
            return item;
        }
        Optional<WeaponType> type = codec.weaponType(item);
        if (type.isEmpty()) {
            return codec.original(item);
        }
        Optional<String> storedSkin = codec.skinId(item);
        String selectedSkin = profile.selectedWeaponSkins().get(type.get());
        if (storedSkin.isEmpty() || !storedSkin.get().equals(selectedSkin)) {
            return codec.original(item);
        }
        Optional<CosmeticDefinition> storedDefinition = storedSkin.flatMap(content.catalog()::find);
        if (storedDefinition.isEmpty()) {
            return codec.original(item);
        }
        RenderMode mode = content.displayPolicy().weaponMode(
                content.settings().serverId(),
                player.getWorld().getName(),
                type.get()
        );
        if (mode != RenderMode.ACTUAL) {
            return codec.active(item) ? codec.dormant(item) : item;
        }
        if (codec.active(item)) {
            return item;
        }
        ItemStack original = codec.original(item);
        Optional<ItemStack> template = content.itemFactory().build(storedDefinition.get().visualItem(), player);
        if (template.isEmpty()) {
            return item;
        }
        ItemStack appearance = appearances.apply(original, template.get(), storedDefinition.get());
        return codec.reactivate(item, appearance);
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
            RenderMode mode
    ) {
        public WeaponSelection {
            original = original.clone();
            appearance = appearance.clone();
        }
    }
}
