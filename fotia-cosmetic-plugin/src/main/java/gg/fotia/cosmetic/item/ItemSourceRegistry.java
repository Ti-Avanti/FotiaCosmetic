package gg.fotia.cosmetic.item;

import gg.fotia.cosmetic.catalog.ItemSourceType;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class ItemSourceRegistry {
    private final Map<ItemSourceType, ItemSource> sources;

    private ItemSourceRegistry(Map<ItemSourceType, ItemSource> sources) {
        this.sources = Map.copyOf(sources);
    }

    public static ItemSourceRegistry create(Plugin plugin) {
        Objects.requireNonNull(plugin, "plugin");
        EnumMap<ItemSourceType, ItemSource> sources = new EnumMap<>(ItemSourceType.class);
        sources.put(ItemSourceType.VANILLA, new VanillaItemSource());
        if (Bukkit.getPluginManager().isPluginEnabled("CraftEngine")) {
            sources.put(ItemSourceType.CRAFTENGINE, new CraftEngineItemSource());
            plugin.getLogger().info("已启用 CraftEngine 26.x 物品来源适配器");
        } else {
            plugin.getLogger().info("未检测到 CraftEngine，普通模型时装将被隔离；传奇武器皮肤保留目录以供跨服预选");
        }
        return new ItemSourceRegistry(sources);
    }

    public Optional<ItemSource> source(ItemSourceType type) {
        return Optional.ofNullable(sources.get(type));
    }

    public boolean available(ItemSourceType type) {
        return sources.containsKey(type);
    }

    public ItemStack forClient(@Nullable ItemStack item, Player viewer) {
        if (item == null || item.getType().isAir()) {
            return ItemStack.empty();
        }
        ItemSource source = sources.getOrDefault(ItemSourceType.CRAFTENGINE, sources.get(ItemSourceType.VANILLA));
        return source.forClient(item, viewer);
    }
}
