package gg.fotia.cosmetic.item;

import gg.fotia.cosmetic.catalog.ItemSpec;
import gg.fotia.cosmetic.locale.LocaleManager;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class ItemFactory {
    private final ItemSourceRegistry sources;
    private final LocaleManager locales;
    private final String defaultLocale;

    public ItemFactory(ItemSourceRegistry sources, LocaleManager locales, String defaultLocale) {
        this.sources = Objects.requireNonNull(sources, "sources");
        this.locales = Objects.requireNonNull(locales, "locales");
        this.defaultLocale = Objects.requireNonNull(defaultLocale, "defaultLocale");
    }

    public Optional<ItemStack> build(ItemSpec spec, Player player) {
        return sources.source(spec.source())
                .flatMap(source -> source.build(spec.id(), player))
                .map(stack -> applyOverrides(stack, spec, player));
    }

    public ItemStack applyOverrides(ItemStack input, ItemSpec spec, Player player) {
        ItemStack stack = input.clone();
        stack.setAmount(spec.amount());
        ItemMeta meta = stack.getItemMeta();

        if (spec.itemModel() != null) {
            meta.setItemModel(requiredKey(spec.itemModel(), "item-model"));
        }
        if (spec.customModelData() != null) {
            meta.setCustomModelData(spec.customModelData());
        }
        if (spec.tooltipStyle() != null) {
            meta.setTooltipStyle(requiredKey(spec.tooltipStyle(), "tooltip-style"));
        }
        if (spec.glow() != null) {
            meta.setEnchantmentGlintOverride(spec.glow());
        }
        if (!spec.flags().isEmpty()) {
            meta.addItemFlags(spec.flags().toArray(ItemFlag[]::new));
        }

        String locale = player == null ? defaultLocale : player.getLocale();
        spec.text().name(locale, defaultLocale)
                .ifPresent(name -> meta.displayName(locales.parse(name)));
        List<String> lore = spec.text().lore(locale, defaultLocale);
        if (!lore.isEmpty()) {
            meta.lore(lore.stream().map(locales::parse).toList());
        }

        stack.setItemMeta(meta);
        return stack;
    }

    public boolean available(ItemSpec spec) {
        return sources.source(spec.source()).map(source -> source.valid(spec.id())).orElse(false);
    }

    private NamespacedKey requiredKey(String value, String path) {
        NamespacedKey key = NamespacedKey.fromString(value);
        if (key == null) {
            throw new IllegalArgumentException(path + " 不是有效命名空间键：" + value);
        }
        return key;
    }
}
