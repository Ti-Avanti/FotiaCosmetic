package gg.fotia.cosmetic.api.menu;

import java.util.Objects;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;

/** 每个条目使用稳定 ID；物品包含提供器已经本地化的名称和说明。 */
public record ExternalMenuEntry(String id, ItemStack icon, boolean owned, boolean equipped,
                                String quality, Component qualityName, Supplier<ItemStack> iconFactory) {
    public ExternalMenuEntry(String id, ItemStack icon, boolean owned, boolean equipped, String quality, Component qualityName) {
        this(id, icon, owned, equipped, quality, qualityName, null);
    }

    public ExternalMenuEntry {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Missing entry id");
        if (iconFactory == null) icon = Objects.requireNonNull(icon).clone();
        else if (icon != null) throw new IllegalArgumentException("Ambiguous icon source");
        quality = Objects.requireNonNullElse(quality, "");
        qualityName = Objects.requireNonNullElse(qualityName, Component.empty());
    }
    @Override public ItemStack icon() { return (iconFactory == null ? icon : Objects.requireNonNull(iconFactory.get())).clone(); }
}
