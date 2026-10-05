package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.catalog.ItemSpec;
import gg.fotia.cosmetic.catalog.LocalizedText;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.MenuItemTemplate;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

public final class MenuItemFactory {
    private final Supplier<ContentSnapshot> content;

    public MenuItemFactory(Supplier<ContentSnapshot> content) {
        this.content = content;
    }

    public Optional<ItemStack> build(
            Player player,
            MenuItemTemplate template,
            ItemStack base,
            Map<String, String> textPlaceholders,
            Map<String, Component> componentPlaceholders
    ) {
        ContentSnapshot snapshot = content.get();
        ItemSpec overrides = asSpec(template, base);
        ItemStack item;
        if (base == null || (template.replaceIcon() && template.hasOwnIcon())) {
            if (!template.hasOwnIcon()) {
                return Optional.empty();
            }
            item = snapshot.itemFactory().build(overrides, player).orElse(null);
            if (item == null) {
                return Optional.empty();
            }
        } else {
            item = snapshot.itemFactory().applyOverrides(base, overrides, player);
        }

        ItemMeta meta = item.getItemMeta();
        if (template.nameKey() != null) {
            meta.displayName(snapshot.locales().component(
                    gg.fotia.translator.bridge.PaperTranslatorBridge.locale(player, snapshot.settings().defaultLocale()),
                    template.nameKey(),
                    textPlaceholders,
                    componentPlaceholders
            ));
        } else if (template.name() != null) {
            meta.displayName(snapshot.locales().parse(
                    template.name(),
                    textPlaceholders,
                    componentPlaceholders
            ));
        }

        List<Component> lore = meta.lore() == null
                ? new ArrayList<>()
                : new ArrayList<>(Objects.requireNonNull(meta.lore()));
        for (String key : template.loreKeys()) {
            lore.add(snapshot.locales().component(
                    gg.fotia.translator.bridge.PaperTranslatorBridge.locale(player, snapshot.settings().defaultLocale()),
                    key,
                    textPlaceholders,
                    componentPlaceholders
            ));
        }
        for (String line : template.lore()) {
            lore.add(snapshot.locales().parse(line, textPlaceholders, componentPlaceholders));
        }
        if (!lore.isEmpty()) {
            meta.lore(lore);
        }
        item.setItemMeta(meta);
        return Optional.of(item);
    }

    private ItemSpec asSpec(MenuItemTemplate template, ItemStack base) {
        String id = template.hasOwnIcon()
                ? template.id()
                : base == null ? "PAPER" : base.getType().name();
        return new ItemSpec(
                template.source(),
                id,
                template.amount(),
                template.itemModel(),
                template.customModelData(),
                template.tooltipStyle(),
                template.glow(),
                template.flags(),
                LocalizedText.EMPTY
        );
    }
}
