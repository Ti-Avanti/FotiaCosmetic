package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.catalog.ItemSourceType;
import org.bukkit.inventory.ItemFlag;

import java.util.List;
import java.util.Set;

public record MenuItemTemplate(
        boolean replaceIcon,
        ItemSourceType source,
        String id,
        int amount,
        String nameKey,
        String name,
        List<String> loreKeys,
        List<String> lore,
        String itemModel,
        Integer customModelData,
        String tooltipStyle,
        Boolean glow,
        Set<ItemFlag> flags
) {
    public MenuItemTemplate {
        loreKeys = List.copyOf(loreKeys);
        lore = List.copyOf(lore);
        flags = Set.copyOf(flags);
        if (amount < 1 || amount > 99) {
            throw new IllegalArgumentException("菜单物品 amount 必须在 1 到 99 之间");
        }
    }

    public boolean hasOwnIcon() {
        return id != null && !id.isBlank();
    }
}
