package gg.fotia.cosmetic.render;

import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.resources.ResourceLocation;

final class FotiaVisionEquipmentMask {
    private static final ResourceLocation HIDDEN = new ResourceLocation("arcmenu", "local_cursor/empty");

    private FotiaVisionEquipmentMask() {
    }

    static java.util.function.Predicate<java.util.UUID> forPlugin(org.bukkit.plugin.Plugin plugin) {
        if (!plugin.getServer().getPluginManager().isPluginEnabled("FotiaVision")) return id -> false;
        try {
            var visibility = plugin.getServer().getServicesManager()
                    .load(gg.fotia.vision.api.FotiaVisionEquipmentVisibility.class);
            if (visibility != null) return visibility::concealsEquipment;
        } catch (NoClassDefFoundError olderVision) {
            // 旧版菜单仍可通过已有的隐藏物品识别逻辑协作。
        }
        return id -> false;
    }

    private static final class Mask {
        static final ItemStack ITEM = ItemStack.builder().type(ItemTypes.PAPER).amount(1)
                .component(ComponentTypes.ITEM_MODEL,
                        new com.github.retrooper.packetevents.protocol.component.builtin.item.ItemModel(HIDDEN)).build();
    }

    static ItemStack blank() { return Mask.ITEM; }

    static boolean covers(com.github.retrooper.packetevents.protocol.player.EquipmentSlot slot) {
        return slot == com.github.retrooper.packetevents.protocol.player.EquipmentSlot.HELMET
                || slot == com.github.retrooper.packetevents.protocol.player.EquipmentSlot.OFF_HAND
                || slot == com.github.retrooper.packetevents.protocol.player.EquipmentSlot.MAIN_HAND;
    }

    static boolean isMask(ItemStack item) {
        if (item == null || item.getType() != ItemTypes.PAPER) return false;
        var model = item.getComponent(ComponentTypes.ITEM_MODEL).orElse(null);
        return model != null && HIDDEN.equals(model.getModelLocation());
    }
}
