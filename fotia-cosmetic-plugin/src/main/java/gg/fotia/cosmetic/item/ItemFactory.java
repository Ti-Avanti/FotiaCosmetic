package gg.fotia.cosmetic.item;

import gg.fotia.cosmetic.catalog.ItemSpec;
import gg.fotia.cosmetic.catalog.LocalizedText;
import gg.fotia.cosmetic.locale.LocaleManager;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class ItemFactory {
    private final ItemSourceRegistry sources;
    private final LocaleManager locales;
    private final String defaultLocale;
    private final Map<TemplateKey, ItemStack> templates = new HashMap<>();
    private final Map<String, Component> parsedText = new HashMap<>();

    public ItemFactory(ItemSourceRegistry sources, LocaleManager locales, String defaultLocale) {
        this.sources = Objects.requireNonNull(sources, "sources");
        this.locales = Objects.requireNonNull(locales, "locales");
        this.defaultLocale = Objects.requireNonNull(defaultLocale, "defaultLocale");
    }

    public Optional<ItemStack> build(ItemSpec spec, Player player) {
        return sources.source(spec.source()).flatMap(source -> {
            if (!source.cacheable()) {
                return source.build(spec.id(), player).map(stack -> applyOverrides(stack, spec, player));
            }
            String locale = gg.fotia.translator.bridge.PaperTranslatorBridge.locale(player, defaultLocale);
            // 使用解析后的配置文本作为键，未知客户端语言不会产生无限种缓存条目。
            TemplateKey key = new TemplateKey(spec,
                    spec.text().name(locale, defaultLocale).orElse(null),
                    spec.text().lore(locale, defaultLocale));
            ItemStack template = templates.computeIfAbsent(key, ignored -> source.build(spec.id(), player)
                    .map(stack -> applyOverrides(stack, spec, player)).orElse(null));
            return Optional.ofNullable(template).map(ItemStack::clone);
        });
    }

    public ItemStack prepareServerCarrier(ItemSpec spec, ItemStack rendered) {
        return sources.source(spec.source())
                .map(source -> source.prepareServerCarrier(spec.id(), rendered))
                .orElseGet(rendered::clone);
    }

    /** 穿戴物品未单独配置名称时，沿用菜单图标的本地化时装名称。 */
    public Optional<ItemStack> build(ItemSpec spec, Player player, LocalizedText fallbackName) {
        String locale = gg.fotia.translator.bridge.PaperTranslatorBridge.locale(player, defaultLocale);
        if (spec.text().name(locale, defaultLocale).isPresent()) return build(spec, player);
        var name = fallbackName.name(locale, defaultLocale);
        return build(spec, player).map(item -> {
            if (name.isPresent()) {
                ItemMeta meta = item.getItemMeta();
                meta.displayName(parseText(name.get()));
                item.setItemMeta(meta);
            }
            return item;
        });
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

        String locale = gg.fotia.translator.bridge.PaperTranslatorBridge.locale(player, defaultLocale);
        spec.text().name(locale, defaultLocale)
                .ifPresent(name -> meta.displayName(parseText(name)));
        List<String> lore = spec.text().lore(locale, defaultLocale);
        if (!lore.isEmpty()) {
            meta.lore(lore.stream().map(this::parseText).toList());
        }

        stack.setItemMeta(meta);
        return stack;
    }

    public boolean available(ItemSpec spec) {
        return sources.source(spec.source()).map(source -> source.valid(spec.id())).orElse(false);
    }

    private Component parseText(String value) {
        return parsedText.computeIfAbsent(value, locales::parse);
    }

    private record TemplateKey(ItemSpec spec, String name, List<String> lore) {
    }

    private NamespacedKey requiredKey(String value, String path) {
        NamespacedKey key = NamespacedKey.fromString(value);
        if (key == null) {
            throw new IllegalArgumentException(path + " 不是有效命名空间键：" + value);
        }
        return key;
    }
}
