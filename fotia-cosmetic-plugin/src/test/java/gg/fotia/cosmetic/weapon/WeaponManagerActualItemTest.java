package gg.fotia.cosmetic.weapon;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.catalog.CosmeticCatalog;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.catalog.ItemSpec;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.config.PluginSettings;
import gg.fotia.cosmetic.item.ItemFactory;
import gg.fotia.cosmetic.policy.DisplayPolicy;
import gg.fotia.cosmetic.render.ActualEquipmentManager;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WeaponManagerActualItemTest {
    @ParameterizedTest
    @EnumSource(WeaponType.class)
    void activatesEveryWeaponTypeAsItsSourceSpecificServerCarrier(WeaponType weaponType) {
        WeaponItemCodec codec = mock(WeaponItemCodec.class);
        WeaponManager manager = manager(codec, mock(VirtualProjectileCodec.class));

        ItemStack original = mock(ItemStack.class);
        ItemStack appearance = mock(ItemStack.class);
        ItemStack serverCarrier = mock(ItemStack.class);
        ItemStack active = mock(ItemStack.class);
        when(original.clone()).thenReturn(original);
        when(appearance.clone()).thenReturn(appearance);

        ItemSpec visualItem = mock(ItemSpec.class);
        CosmeticDefinition definition = mock(CosmeticDefinition.class);
        String skinId = "skin_" + weaponType.name().toLowerCase();
        when(definition.id()).thenReturn(skinId);
        when(definition.visualItem()).thenReturn(visualItem);

        ItemFactory itemFactory = mock(ItemFactory.class);
        ContentSnapshot content = mock(ContentSnapshot.class);
        when(content.itemFactory()).thenReturn(itemFactory);
        when(itemFactory.prepareServerCarrier(same(visualItem), same(appearance))).thenReturn(serverCarrier);
        when(codec.active(serverCarrier, original, skinId, weaponType)).thenReturn(active);

        WeaponManager.WeaponSelection selection = new WeaponManager.WeaponSelection(
                weaponType,
                definition,
                original,
                appearance,
                RenderMode.ACTUAL
        );

        assertSame(active, manager.activateActual(content, selection));
    }

    @Test
    void keepsAnActualShieldUnchangedWhenThePickerOwnsAndSelectsItsSkin() {
        WeaponItemCodec codec = mock(WeaponItemCodec.class);
        VirtualProjectileCodec projectiles = mock(VirtualProjectileCodec.class);
        WeaponManager manager = manager(codec, projectiles);
        ItemStack shield = mock(ItemStack.class);
        Player player = playerIn("world");
        PlayerCosmeticSnapshot profile = profile(
                Set.of("shield_skin"),
                Map.of(WeaponType.SHIELD, "shield_skin")
        );
        ContentSnapshot content = actualPolicy(WeaponType.SHIELD, "world");

        when(projectiles.tagged(shield)).thenReturn(false);
        when(codec.tagged(shield)).thenReturn(true);
        when(codec.weaponType(shield)).thenReturn(Optional.of(WeaponType.SHIELD));
        when(codec.skinId(shield)).thenReturn(Optional.of("shield_skin"));
        when(codec.currentCarrier(shield)).thenReturn(true);

        assertSame(shield, manager.normalizePickup(player, Optional.of(profile), content, shield));
        verify(codec, never()).original(shield);
    }

    @Test
    void keepsActualSkinWhenThePickerDoesNotOwnIt() {
        WeaponItemCodec codec = mock(WeaponItemCodec.class);
        VirtualProjectileCodec projectiles = mock(VirtualProjectileCodec.class);
        WeaponManager manager = manager(codec, projectiles);
        ItemStack actualTrident = mock(ItemStack.class);
        Player player = playerIn("world");
        PlayerCosmeticSnapshot profile = profile(
                Set.of(),
                Map.of(WeaponType.TRIDENT, "poseidon")
        );
        ContentSnapshot content = actualPolicy(WeaponType.TRIDENT, "world");

        when(projectiles.tagged(actualTrident)).thenReturn(false);
        when(codec.tagged(actualTrident)).thenReturn(true);
        when(codec.weaponType(actualTrident)).thenReturn(Optional.of(WeaponType.TRIDENT));
        when(codec.skinId(actualTrident)).thenReturn(Optional.of("poseidon"));
        when(codec.currentCarrier(actualTrident)).thenReturn(true);

        assertSame(actualTrident, manager.normalizePickup(player, Optional.of(profile), content, actualTrident));
        verify(codec, never()).original(actualTrident);
    }

    @Test
    void keepsActualSkinBeforeThePickerProfileHasLoaded() {
        WeaponItemCodec codec = mock(WeaponItemCodec.class);
        VirtualProjectileCodec projectiles = mock(VirtualProjectileCodec.class);
        WeaponManager manager = manager(codec, projectiles);
        ItemStack actualTrident = mock(ItemStack.class);
        Player player = playerIn("world");
        ContentSnapshot content = actualPolicy(WeaponType.TRIDENT, "world");

        when(projectiles.tagged(actualTrident)).thenReturn(false);
        when(codec.tagged(actualTrident)).thenReturn(true);
        when(codec.weaponType(actualTrident)).thenReturn(Optional.of(WeaponType.TRIDENT));
        when(codec.skinId(actualTrident)).thenReturn(Optional.of("poseidon"));
        when(codec.currentCarrier(actualTrident)).thenReturn(true);

        assertSame(actualTrident, manager.normalizePickup(player, Optional.empty(), content, actualTrident));
        verify(codec, never()).original(actualTrident);
    }

    @Test
    void restoresVirtualSkinWhenThePickerDoesNotOwnIt() {
        WeaponItemCodec codec = mock(WeaponItemCodec.class);
        VirtualProjectileCodec projectiles = mock(VirtualProjectileCodec.class);
        WeaponManager manager = manager(codec, projectiles);
        ItemStack skinnedTrident = mock(ItemStack.class);
        ItemStack original = mock(ItemStack.class);
        Player player = playerIn("world");
        PlayerCosmeticSnapshot profile = profile(Set.of(), Map.of());
        ContentSnapshot content = policy(WeaponType.TRIDENT, "world", RenderMode.VIRTUAL);

        when(projectiles.tagged(skinnedTrident)).thenReturn(false);
        when(codec.tagged(skinnedTrident)).thenReturn(true);
        when(codec.weaponType(skinnedTrident)).thenReturn(Optional.of(WeaponType.TRIDENT));
        when(codec.skinId(skinnedTrident)).thenReturn(Optional.of("poseidon"));
        when(codec.currentCarrier(skinnedTrident)).thenReturn(true);
        when(codec.original(skinnedTrident)).thenReturn(original);

        assertSame(original, manager.normalizePickup(player, Optional.of(profile), content, skinnedTrident));
    }

    @Test
    void keepsActualSkinDuringInventoryReconciliationForANewOwner() {
        WeaponItemCodec codec = mock(WeaponItemCodec.class);
        VirtualProjectileCodec projectiles = mock(VirtualProjectileCodec.class);
        WeaponManager manager = manager(codec, projectiles);
        ItemStack actualTrident = mock(ItemStack.class);
        Player player = playerIn("world");
        PlayerInventory inventory = mock(PlayerInventory.class);
        PlayerCosmeticSnapshot profile = profile(Set.of(), Map.of());
        ContentSnapshot content = actualPolicy(WeaponType.TRIDENT, "world");

        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[]{actualTrident});
        when(inventory.getItem(0)).thenReturn(actualTrident);
        when(codec.tagged(actualTrident)).thenReturn(true);
        when(codec.weaponType(actualTrident)).thenReturn(Optional.of(WeaponType.TRIDENT));
        when(codec.skinId(actualTrident)).thenReturn(Optional.of("poseidon"));
        when(codec.currentCarrier(actualTrident)).thenReturn(true);

        manager.contribute(player, profile, content, new java.util.HashMap<>());

        verify(codec, never()).original(actualTrident);
    }

    @Test
    void aForbiddenOriginalMaterialHidesAnAlreadyBoundSkinEvenBeforeThePickupProfileLoads() {
        WeaponItemCodec codec = mock(WeaponItemCodec.class);
        WeaponManager manager = manager(codec, mock(VirtualProjectileCodec.class));
        ItemStack carrier = mock(ItemStack.class), hidden = mock(ItemStack.class);
        ContentSnapshot content = actualPolicy(WeaponType.SWORD, "world");
        when(content.displayPolicy().weaponMaterials("default", "world", WeaponType.SWORD))
                .thenReturn(Optional.of(Set.of(Material.DIAMOND_SWORD)));
        when(codec.tagged(carrier)).thenReturn(true);
        when(codec.currentCarrier(carrier)).thenReturn(true);
        when(codec.weaponType(carrier)).thenReturn(Optional.of(WeaponType.SWORD));
        when(codec.skinId(carrier)).thenReturn(Optional.of("poseidon"));
        when(codec.originalMaterial(carrier)).thenReturn(Material.IRON_SWORD);
        when(codec.withOriginalMaterial(carrier)).thenReturn(carrier);
        when(codec.hideByMaterial(carrier)).thenReturn(hidden);

        assertSame(hidden, manager.normalizePickup(playerIn("world"), Optional.empty(), content, carrier));
    }

    @Test
    void leavesOrdinaryPickupItemsByReferenceWithoutCloning() {
        WeaponItemCodec codec = mock(WeaponItemCodec.class);
        VirtualProjectileCodec projectiles = mock(VirtualProjectileCodec.class);
        WeaponManager manager = manager(codec, projectiles);
        ItemStack ordinary = mock(ItemStack.class);
        when(projectiles.tagged(ordinary)).thenReturn(false);
        when(codec.tagged(ordinary)).thenReturn(false);

        assertSame(ordinary, manager.restoreOriginal(ordinary));
    }

    private WeaponManager manager(WeaponItemCodec codec, VirtualProjectileCodec projectiles) {
        return new WeaponManager(
                codec,
                null,
                new WeaponResolver((player, id) -> false),
                mock(ActualEquipmentManager.class),
                projectiles
        );
    }

    private Player playerIn(String worldName) {
        World world = mock(World.class);
        when(world.getName()).thenReturn(worldName);
        Player player = mock(Player.class);
        when(player.getWorld()).thenReturn(world);
        return player;
    }

    private PlayerCosmeticSnapshot profile(Set<String> owned, Map<WeaponType, String> selected) {
        PlayerCosmeticSnapshot profile = mock(PlayerCosmeticSnapshot.class);
        when(profile.ownedCosmetics()).thenReturn(owned);
        when(profile.selectedWeaponSkins()).thenReturn(selected);
        return profile;
    }

    private ContentSnapshot actualPolicy(WeaponType weaponType, String worldName) {
        return policy(weaponType, worldName, RenderMode.ACTUAL);
    }

    private ContentSnapshot policy(WeaponType weaponType, String worldName, RenderMode mode) {
        PluginSettings settings = mock(PluginSettings.class);
        when(settings.serverId()).thenReturn("default");
        DisplayPolicy policy = mock(DisplayPolicy.class);
        when(policy.weaponMode("default", worldName, weaponType)).thenReturn(mode);
        when(policy.weaponMode("default", worldName, new WeaponTarget(weaponType))).thenReturn(mode);
        ContentSnapshot content = mock(ContentSnapshot.class);
        when(content.settings()).thenReturn(settings);
        when(content.displayPolicy()).thenReturn(policy);
        String skin = weaponType == WeaponType.SHIELD ? "shield_skin" : "poseidon";
        CosmeticDefinition definition = mock(CosmeticDefinition.class);
        when(definition.target()).thenReturn(new WeaponTarget(weaponType));
        CosmeticCatalog catalog = mock(CosmeticCatalog.class);
        when(catalog.find(skin)).thenReturn(Optional.of(definition));
        when(content.catalog()).thenReturn(catalog);
        return content;
    }
}
