package gg.fotia.cosmetic.render;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.catalog.CosmeticCatalog;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.catalog.ItemSpec;
import gg.fotia.cosmetic.catalog.LocalizedText;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.item.ItemFactory;
import java.util.Map;
import java.util.Optional;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;

class MovableHeadItemsTest {
    @Test
    void leavesOrdinaryItemsAndAlreadyCurrentCarriersUntouched() {
        var heads = new MovableHeadItems(() -> { throw new AssertionError("Unneeded catalog rebuild"); });
        var player = mock(Player.class);
        ItemStack ordinary = item();
        assertSame(ordinary, heads.repair(player, ordinary));

        ItemStack current = item();
        var data = current.getItemMeta().getPersistentDataContainer();
        when(data.get(new NamespacedKey("fotiacosmetic", "movable_head_skin"), PersistentDataType.STRING)).thenReturn("hat");
        when(data.has(new NamespacedKey("fotiacosmetic", "movable_head_original"), PersistentDataType.BYTE_ARRAY)).thenReturn(true);
        when(data.get(new NamespacedKey("fotiacosmetic", "movable_head_format"), PersistentDataType.STRING)).thenReturn("1:DIAMOND_HELMET");
        assertSame(current, heads.repair(player, current));
    }

    @Test
    void keepsTheHelmetCarrierAndUsesTheCosmeticNameInsteadOfTheCraftEngineIdentity() {
        var content = mock(ContentSnapshot.class);
        var catalog = mock(CosmeticCatalog.class);
        var factory = mock(ItemFactory.class);
        var definition = mock(CosmeticDefinition.class);
        var source = mock(ItemSpec.class);
        var icon = mock(ItemSpec.class);
        var name = new LocalizedText(Map.of("zh_cn", "<!i>&b帽子"), Map.of());
        var player = mock(Player.class);
        ItemStack current = item(), base = item(), appearance = item(), helmet = item(), customCarrier = item();
        when(current.clone()).thenReturn(base);
        when(content.catalog()).thenReturn(catalog);
        when(content.itemFactory()).thenReturn(factory);
        when(catalog.find("hat")).thenReturn(Optional.of(definition));
        when(definition.target()).thenReturn(new SlotTarget(CosmeticSlot.HEAD));
        when(definition.actualItem()).thenReturn(source);
        when(definition.icon()).thenReturn(icon);
        when(icon.text()).thenReturn(name);
        when(factory.build(source, player)).thenReturn(Optional.of(appearance));
        when(factory.build(source, player, name)).thenReturn(Optional.of(appearance));
        when(factory.prepareServerCarrier(source, helmet)).thenReturn(customCarrier);
        try (var composition = mockStatic(HeadEquipmentAppearance.class)) {
            composition.when(() -> HeadEquipmentAppearance.apply(base, appearance)).thenReturn(helmet);

            var result = new MovableHeadItems(() -> content).create(player, null, current, "hat", false);

            assertSame(helmet, result.orElseThrow());
            verify(factory, never()).prepareServerCarrier(any(), any());
            verify(factory).build(source, player, name);
        }
    }

    private ItemStack item() {
        ItemStack item = mock(ItemStack.class);
        var meta = mock(ItemMeta.class);
        Material material = mock(Material.class);
        when(material.name()).thenReturn("DIAMOND_HELMET");
        when(item.getType()).thenReturn(material);
        when(item.getAmount()).thenReturn(1);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        when(item.serializeAsBytes()).thenReturn(new byte[]{1, 2, 3});
        return item;
    }
}
