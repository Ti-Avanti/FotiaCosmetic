package gg.fotia.cosmetic.catalog;

import org.bukkit.inventory.ItemFlag;

import java.util.Objects;
import java.util.Set;

public record ItemSpec(
        ItemSourceType source,
        String id,
        int amount,
        String itemModel,
        Integer customModelData,
        String tooltipStyle,
        Boolean glow,
        Set<ItemFlag> flags,
        LocalizedText text
) {
    public ItemSpec {
        Objects.requireNonNull(source, "source");
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("物品 id 不能为空");
        }
        if (amount < 1 || amount > 99) {
            throw new IllegalArgumentException("物品 amount 必须在 1 到 99 之间");
        }
        flags = Set.copyOf(flags);
        Objects.requireNonNull(text, "text");
    }
}
