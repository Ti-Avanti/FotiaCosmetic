package gg.fotia.cosmetic.config;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.catalog.CatalogLoadResult;
import gg.fotia.cosmetic.catalog.CatalogLoader;
import gg.fotia.cosmetic.catalog.CosmeticCatalog;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.catalog.CosmeticTargets;
import gg.fotia.cosmetic.gui.config.MenuConfig;
import gg.fotia.cosmetic.gui.config.MenuConfigLoader;
import gg.fotia.cosmetic.gui.config.MenuItemTemplate;
import gg.fotia.cosmetic.gui.config.WeaponMenuConfig;
import gg.fotia.cosmetic.gui.config.WeaponMenuConfigLoader;
import gg.fotia.cosmetic.item.ItemFactory;
import gg.fotia.cosmetic.item.ItemSourceRegistry;
import gg.fotia.cosmetic.locale.LocaleManager;
import gg.fotia.cosmetic.policy.DisplayPolicy;
import gg.fotia.cosmetic.policy.DisplayPolicyLoader;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ContentLoader {
    private final JavaPlugin plugin;

    public ContentLoader(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public ContentSnapshot load(PluginSettings settings) {
        LocaleManager locales = new LocaleManager(plugin, settings.defaultLocale());
        locales.reload(settings.defaultLocale());
        ItemSourceRegistry sources = ItemSourceRegistry.create(plugin);
        ItemFactory itemFactory = new ItemFactory(sources, locales, settings.defaultLocale());

        DisplayPolicy displayPolicy = new DisplayPolicyLoader(
                new File(plugin.getDataFolder(), "display-rules.yml")
        ).load();
        CatalogLoadResult catalogResult = new CatalogLoader(plugin, sources).load();
        List<String> catalogErrors = new ArrayList<>(catalogResult.errors());
        CosmeticCatalog catalog = validateActualItems(catalogResult.catalog(), displayPolicy, catalogErrors);
        for (String error : catalogErrors) {
            plugin.getLogger().warning("已隔离无效时装定义：" + error);
        }

        MenuConfig menu = new MenuConfigLoader(
                new File(plugin.getDataFolder(), "menus/main.yml"),
                sources
        ).load();
        validateCategoryTargets(menu);
        validateMenuLanguageKeys(menu, locales);
        WeaponMenuConfig weaponMenu = new WeaponMenuConfigLoader(
                new File(plugin.getDataFolder(), "menus/weapons.yml"),
                sources
        ).load();
        validateWeaponMenuLanguageKeys(weaponMenu, locales);

        return new ContentSnapshot(
                settings,
                locales,
                sources,
                itemFactory,
                catalog,
                displayPolicy,
                menu,
                weaponMenu
        );
    }

    private CosmeticCatalog validateActualItems(
            CosmeticCatalog catalog,
            DisplayPolicy displayPolicy,
            List<String> errors
    ) {
        List<CosmeticDefinition> valid = new ArrayList<>();
        for (CosmeticDefinition definition : catalog.definitions()) {
            if (definition.target() instanceof SlotTarget slotTarget
                    && requiresActualItem(slotTarget.slot())
                    && displayPolicy.mayUseActual(slotTarget.slot())
                    && definition.actualItem() == null) {
                errors.add(definition.id() + "：该部位存在 ACTUAL 规则，因此必须配置 actual-item");
                continue;
            }
            valid.add(definition);
        }
        return new CosmeticCatalog(valid);
    }

    private boolean requiresActualItem(CosmeticSlot slot) {
        return switch (slot) {
            case HEAD, CHEST, LEGS, FEET, OFF_HAND -> true;
            case BACK, BALLOON -> false;
        };
    }

    private void validateMenuLanguageKeys(MenuConfig menu, LocaleManager locales) {
        requireLanguageKey(locales, menu.titleKey(), "menus/main.yml#title-key");
        for (MenuConfig.Category category : menu.categories().values()) {
            validateTemplateKeys(locales, category.selected(), "categories." + category.id() + ".selected");
            validateTemplateKeys(locales, category.unselected(), "categories." + category.id() + ".unselected");
        }
        validateTemplateKeys(locales, menu.weaponMenu().item(), "weapon-menu.item");
        menu.cosmeticStates().forEach((state, template) ->
                validateTemplateKeys(locales, template, "cosmetic-states." + state)
        );
        validateControlKeys(locales, menu.controls().previous(), "controls.previous");
        validateControlKeys(locales, menu.controls().unequip(), "controls.unequip");
        validateTemplateKeys(locales, menu.controls().close().item(), "controls.close.item");
        validateControlKeys(locales, menu.controls().next(), "controls.next");
        validateTemplateKeys(locales, menu.filler().item(), "filler.item");
    }

    private void validateWeaponMenuLanguageKeys(WeaponMenuConfig menu, LocaleManager locales) {
        requireLanguageKey(locales, menu.titleKey(), "menus/weapons.yml#title-key");
        menu.weaponTabs().forEach((weaponType, tab) -> {
            validateTemplateKeys(locales, tab.selected(), "weapon-types." + weaponType.name().toLowerCase(Locale.ROOT) + ".selected");
            validateTemplateKeys(locales, tab.unselected(), "weapon-types." + weaponType.name().toLowerCase(Locale.ROOT) + ".unselected");
        });
        menu.cosmeticStates().forEach((state, template) ->
                validateTemplateKeys(locales, template, "weapon-menu.cosmetic-states." + state)
        );
        validateControlKeys(locales, menu.controls().weaponPrevious(), "weapon-menu.controls.weapon-previous");
        validateControlKeys(locales, menu.controls().weaponNext(), "weapon-menu.controls.weapon-next");
        validateControlKeys(locales, menu.controls().previous(), "weapon-menu.controls.previous");
        validateTemplateKeys(locales, menu.controls().back().item(), "weapon-menu.controls.back.item");
        validateControlKeys(locales, menu.controls().unequip(), "weapon-menu.controls.unequip");
        validateTemplateKeys(locales, menu.controls().close().item(), "weapon-menu.controls.close.item");
        validateControlKeys(locales, menu.controls().next(), "weapon-menu.controls.next");
        validateTemplateKeys(locales, menu.filler().item(), "weapon-menu.filler.item");
    }

    private void validateCategoryTargets(MenuConfig menu) {
        for (MenuConfig.Category category : menu.categories().values()) {
            if (!category.target().equalsIgnoreCase("weapons")) {
                try {
                    CosmeticTargets.parse(category.target());
                } catch (IllegalArgumentException exception) {
                    throw new IllegalArgumentException(
                            "menus/main.yml#categories." + category.id() + ".target 无效：" + exception.getMessage(),
                            exception
                    );
                }
            }
        }
    }

    private void validateControlKeys(LocaleManager locales, MenuConfig.Control control, String path) {
        validateTemplateKeys(locales, control.enabled(), path + ".enabled");
        validateTemplateKeys(locales, control.disabled(), path + ".disabled");
    }

    private void validateTemplateKeys(LocaleManager locales, MenuItemTemplate template, String path) {
        if (template.nameKey() != null) {
            requireLanguageKey(locales, template.nameKey(), "menus/main.yml#" + path + ".name-key");
        }
        for (String key : template.loreKeys()) {
            requireLanguageKey(locales, key, "menus/main.yml#" + path + ".lore-keys");
        }
    }

    private void requireLanguageKey(LocaleManager locales, String key, String path) {
        if (!locales.hasKey(key)) {
            throw new IllegalArgumentException(path + " 引用了不存在的英语语言键：" + key);
        }
    }
}
