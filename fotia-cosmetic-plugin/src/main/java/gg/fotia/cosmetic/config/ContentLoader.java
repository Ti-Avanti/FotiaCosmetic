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
        var rarities = gg.fotia.cosmetic.rarity.RarityLoader.load(new File(plugin.getDataFolder(), "rarities.yml"));
        for (var rarity : rarities.ordered())
            if (!rarity.nameKey().isBlank() && !locales.hasKey(rarity.nameKey()))
                throw new IllegalArgumentException("rarities." + rarity.id() + ".name-key 不存在：" + rarity.nameKey());
        var filterMenu = new gg.fotia.cosmetic.gui.config.FilterMenuConfigLoader(new File(plugin.getDataFolder(), "menus/filters.yml"), sources).load();
        validateTemplateKeys(locales, filterMenu.entry(), "filters.entry");
        if (!locales.hasKey(filterMenu.hintKey())) throw new IllegalArgumentException("筛选按钮提示语言键不存在：" + filterMenu.hintKey());
        filterMenu.clickActions().forEach((click, action) -> {
            String clickKey = "filter-controls.click." + click.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
            if (!locales.hasKey(clickKey) || !locales.hasKey(action.languageKey()))
                throw new IllegalArgumentException("筛选点击提示语言键不存在：" + clickKey + " / " + action.languageKey());
        });
        CatalogLoadResult catalogResult = new CatalogLoader(plugin, sources, rarities).load();
        List<String> catalogErrors = new ArrayList<>(catalogResult.errors());
        CosmeticCatalog catalog = validateActualItems(catalogResult.catalog(), displayPolicy, catalogErrors);
        for (String error : catalogErrors) {
            plugin.getLogger().warning("已隔离无效时装定义：" + error);
        }
        DefaultCosmetics defaultCosmetics = new DefaultCosmeticLoader(
                new File(plugin.getDataFolder(), "default-cosmetics.yml"), catalog
        ).load();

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
        var legendaryMenu = new gg.fotia.cosmetic.gui.config.LegendaryMenuConfigLoader(
                new File(plugin.getDataFolder(), "menus/legendary.yml"), sources).load();
        legendaryMenu.weapons().forEach((id, entry) -> {
            validateTemplateKeys(locales, entry.icon(), "legendary." + id + ".icon");
            validateTemplateKeys(locales, entry.selected(), "legendary." + id + ".selected");
            validateTemplateKeys(locales, entry.unselected(), "legendary." + id + ".unselected");
        });

        var sets = new gg.fotia.cosmetic.sets.CosmeticSetLoader(
                plugin.getDataFolder().toPath().resolve("sets"), catalog, sources, rarities).load();
        sets.errors().forEach(error -> plugin.getLogger().warning("已隔离无效套装定义：" + error));
        var setMenu = new gg.fotia.cosmetic.gui.config.SetMenuConfigLoader(
                new File(plugin.getDataFolder(), "menus/sets.yml"),
                new File(plugin.getDataFolder(), "menus/main.yml"), sources).load();
        if (setMenu.enabled()) {
            validateTemplateKeys(locales, setMenu.selected(), "sets.category.selected");
            validateTemplateKeys(locales, setMenu.unselected(), "sets.category.unselected");
            validateTemplateKeys(locales, setMenu.cover(), "sets.cover");
            validateTemplateKeys(locales, setMenu.childrenCover(), "sets.children-cover");
            validateMenuLanguageKeys(setMenu.list(), locales);
            validateMenuLanguageKeys(setMenu.children(), locales);
            validateMenuLanguageKeys(setMenu.detail(), locales);
        }
        return new ContentSnapshot(
                settings,
                locales,
                sources,
                itemFactory,
                catalog,
                displayPolicy,
                menu,
                weaponMenu,
                defaultCosmetics,
                legendaryMenu,
                sets.catalog(),
                setMenu,
                rarities,
                filterMenu,
                gg.fotia.cosmetic.trim.ArmorTrimCatalog.load(new File(plugin.getDataFolder(), "armor-trims.yml"), rarities)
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
        var groups = gg.fotia.cosmetic.upgrade.UpgradeGroup.load(new File(plugin.getDataFolder(), "upgrade-groups.yml"));
        var result = new CosmeticCatalog(valid, groups);
        groups.forEach((groupId, group) -> {
            if (!group.children().isEmpty()) return;
            for (var id : group.cosmetics()) {
                if (result.find(id).filter(gg.fotia.cosmetic.upgrade.UpgradePlan::eligible).isEmpty())
                    plugin.getLogger().warning("进阶分组 " + groupId + " 忽略未上架、未启用或没有进阶外观的时装 " + id);
            }
        });
        return result;
    }

    private boolean requiresActualItem(CosmeticSlot slot) {
        return switch (slot) {
            case HEAD, CHEST, LEGS, FEET, OFF_HAND -> true;
            case BACK, BALLOON, PARACHUTE -> false;
        };
    }

    private void validateMenuLanguageKeys(MenuConfig menu, LocaleManager locales) {
        requireLanguageKey(locales, menu.titleKey(), "menus/main.yml#title-key");
        for (MenuConfig.Category category : menu.categories().values()) {
            validateTemplateKeys(locales, category.selected(), "categories." + category.id() + ".selected");
            validateTemplateKeys(locales, category.unselected(), "categories." + category.id() + ".unselected");
        }
        validateTabKeys(locales, menu.weaponMenu(), "weapon-menu");
        menu.external().categories().forEach((id, category) -> {
            validateTemplateKeys(locales, category.selected(), "external-menu.categories." + id + ".selected");
            validateTemplateKeys(locales, category.unselected(), "external-menu.categories." + id + ".unselected");
        });
        if (menu.external().enabled()) {
            validateTemplateKeys(locales, menu.external().unavailable(), "external-menu.unavailable");
            validateTemplateKeys(locales, menu.external().empty(), "external-menu.empty");
        }
        for (var button : menu.buttons()) {
            validateTemplateKeys(locales, button.main().active(), "buttons." + button.symbol());
            validateTemplateKeys(locales, button.main().inactive(), "buttons." + button.symbol());
        }
        menu.cosmeticStates().forEach((state, template) ->
                validateTemplateKeys(locales, template, "cosmetic-states." + state)
        );
        validateControlKeys(locales, menu.controls().previous(), "controls.previous");
        validateControlKeys(locales, menu.controls().unequip(), "controls.unequip");
        validateTemplateKeys(locales, menu.controls().close().item(), "controls.close.item");
        validateControlKeys(locales, menu.controls().next(), "controls.next");
        validateTemplateKeys(locales, menu.filler().item(), "filler.item");
        var navigation = menu.navigation();
        if (navigation != null) {
            validateTabKeys(locales, navigation.main(), "main-menu");
            validateTabKeys(locales, navigation.legendary(), "legendary-menu");
            validateTemplateKeys(locales, navigation.back().item(), "controls.back.item");
            validateControlKeys(locales, navigation.previous(), "controls.category-previous");
            validateControlKeys(locales, navigation.next(), "controls.category-next");
            validateControlKeys(locales, navigation.reset(), "controls.reset");
        }
    }

    private void validateWeaponMenuLanguageKeys(WeaponMenuConfig menu, LocaleManager locales) {
        menu.weaponTabs().forEach((weaponType, tab) -> {
            validateTemplateKeys(locales, tab.selected(), "weapon-types." + weaponType.name().toLowerCase(Locale.ROOT) + ".selected");
            validateTemplateKeys(locales, tab.unselected(), "weapon-types." + weaponType.name().toLowerCase(Locale.ROOT) + ".unselected");
        });
        menu.cosmeticStates().forEach((state, template) ->
                validateTemplateKeys(locales, template, "weapon-menu.cosmetic-states." + state)
        );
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

    private void validateTabKeys(LocaleManager locales, MenuConfig.Tab tab, String path) {
        validateTemplateKeys(locales, tab.selected(), path + ".selected");
        validateTemplateKeys(locales, tab.unselected(), path + ".unselected");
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
