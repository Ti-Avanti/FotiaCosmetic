package gg.fotia.cosmetic.weapon;

import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.catalog.ItemSourceType;
import gg.fotia.cosmetic.item.ItemTooltipAppearance;
import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.inventory.ItemStack;

import java.util.HashSet;
import java.util.Set;

public final class WeaponAppearanceApplier {
    private static final Set<DataComponentType> MODEL_TYPES = Set.of(
            DataComponentTypes.ITEM_MODEL,
            DataComponentTypes.CUSTOM_MODEL_DATA,
            DataComponentTypes.TOOLTIP_STYLE,
            DataComponentTypes.DYED_COLOR
    );

    public ItemStack apply(ItemStack original, ItemStack appearanceTemplate, CosmeticDefinition definition) {
        ItemStack result = original.clone();
        if (definition.replaceWeaponMaterial()) {
            result.setType(appearanceTemplate.getType());
        }
        Set<DataComponentType> copiedTypes = new HashSet<>();
        if (definition.replaceWeaponMaterial()
                || definition.visualItem().source() == ItemSourceType.CRAFTENGINE) {
            copiedTypes.addAll(MODEL_TYPES);
        } else {
            if (definition.visualItem().itemModel() != null) {
                copiedTypes.add(DataComponentTypes.ITEM_MODEL);
            }
            if (definition.visualItem().customModelData() != null) {
                copiedTypes.add(DataComponentTypes.CUSTOM_MODEL_DATA);
            }
            if (definition.visualItem().tooltipStyle() != null) {
                copiedTypes.add(DataComponentTypes.TOOLTIP_STYLE);
            }
        }
        if (!definition.visualItem().text().names().isEmpty()) {
            copiedTypes.add(DataComponentTypes.CUSTOM_NAME);
            copiedTypes.add(DataComponentTypes.ITEM_NAME);
        }
        if (!definition.visualItem().text().lore().isEmpty()) {
            copiedTypes.add(DataComponentTypes.LORE);
        }
        if (definition.visualItem().glow() != null
                || definition.visualItem().source() == ItemSourceType.CRAFTENGINE) {
            copiedTypes.add(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE);
        }
        for (DataComponentType type : copiedTypes) {
            if (!appearanceTemplate.hasData(type)) {
                result.unsetData(type);
            }
        }
        result.copyDataFrom(appearanceTemplate, copiedTypes::contains);
        if (!definition.visualItem().flags().isEmpty()) {
            ItemTooltipAppearance.apply(result, appearanceTemplate, definition.visualItem().flags());
        }
        result.setAmount(original.getAmount());
        return result;
    }
}
