package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.item.ItemSourceRegistry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class MenuConfigLoader {
    private static final Set<String> REQUIRED_STATES = Set.of("available", "equipped", "locked", "hidden");

    private final File file;
    private final MenuTemplateParser templates;

    public MenuConfigLoader(File file, ItemSourceRegistry sources) {
        this.file = file;
        this.templates = new MenuTemplateParser(sources);
    }

    public MenuConfig load() {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException exception) {
            throw new IllegalArgumentException(file.getAbsolutePath() + " 无法读取：" + exception.getMessage(), exception);
        }

        return load(yaml);
    }

    MenuConfig load(YamlConfiguration yaml) {
        int version = yaml.getInt("menu-version", 1);
        if (version < 3) throw new IllegalArgumentException("旧版菜单需要重启服务器以自动备份并升级，当前配置未生效");
        if (version > 3) throw new IllegalArgumentException("不支持的 menu-version");
        if (yaml.getStringList("layout").isEmpty()) throw new IllegalArgumentException("layout 不能为空");
        ExternalMenuMigration.ensureSpawnTab(yaml);
        return loadLayout(yaml);
    }

    private MenuConfig loadLayout(YamlConfiguration yaml) {
        MenuLayout layout = MenuLayout.parse(yaml.getStringList("layout"));
        ConfigurationSection roles = requireSection(yaml, "roles", "roles");
        Map<String, Character> roleCharacters = roles(
                roles,
                "category",
                "weapon-menu",
                "main-menu",
                "legendary-menu",
                "category-previous",
                "category-next",
                "cosmetic",
                "previous",
                "unequip",
                "close",
                "back",
                "next",
                "filler",
                "empty"
        );
        List<MenuButtonDefinition> buttons = new MenuButtonConfigLoader(templates).load(yaml, layout, roleCharacters);
        List<Integer> categorySlots = requiredRoleSlots(
                layout,
                roleCharacters.get("category"),
                "roles.category"
        );
        List<Integer> contentSlots = requiredRoleSlots(
                layout,
                roleCharacters.get("cosmetic"),
                "roles.cosmetic"
        );

        LinkedHashMap<String, MenuConfig.Category> categories = new LinkedHashMap<>();
        ConfigurationSection categoryRoot = requireSection(yaml, "categories", "categories");
        int categoryIndex = 0;
        for (String rawId : categoryRoot.getKeys(false)) {
            String id = rawId.toLowerCase(Locale.ROOT);
            ConfigurationSection section = requireSection(categoryRoot, rawId, "categories." + rawId);
            String target = requiredString(section, "target", "categories." + rawId + ".target");
            if (target.equalsIgnoreCase("weapons")) {
                throw new IllegalArgumentException("新布局请使用 weapon-menu，不要在 categories 中声明 weapons");
            }
            categories.put(id, new MenuConfig.Category(
                    id,
                    categorySlots.get(categoryIndex++ % categorySlots.size()),
                    target,
                    parseTemplate(requireSection(section, "selected", "categories." + rawId + ".selected"), true),
                    parseTemplate(requireSection(section, "unselected", "categories." + rawId + ".unselected"), true)
            ));
        }
        if (categories.isEmpty()) {
            throw new IllegalArgumentException("categories 至少需要一个分类");
        }

        MenuConfig.Tab weaponMenu = parseTab(layout, roleCharacters, yaml, "weapon-menu");
        LinkedHashMap<String, MenuItemTemplate> states = parseStates(yaml);
        ConfigurationSection controlsRoot = requireSection(yaml, "controls", "controls");
        MenuConfig.Controls controls = new MenuConfig.Controls(
                parseLayoutControl(layout, roleCharacters, controlsRoot, "previous"),
                parseLayoutControl(layout, roleCharacters, controlsRoot, "unequip"),
                parseLayoutButton(layout, roleCharacters, controlsRoot, "close", false),
                parseLayoutControl(layout, roleCharacters, controlsRoot, "next")
        );
        ConfigurationSection fillerRoot = requireSection(yaml, "filler", "filler");
        MenuConfig.Filler filler = new MenuConfig.Filler(
                layout.slots(roleCharacters.get("filler")),
                parseTemplate(requireSection(fillerRoot, "item", "filler.item"), true)
        );
        return new MenuConfig(
                requiredString(yaml, "title-key", "title-key"),
                layout.rows(),
                contentSlots,
                categories,
                weaponMenu,
                states,
                controls,
                filler,
                MenuUiOptions.parse(yaml, "fotiacosmetic/wardrobe"),
                new MenuNavigation(
                        parseTab(layout, roleCharacters, yaml, "main-menu"),
                        parseTab(layout, roleCharacters, yaml, "legendary-menu"),
                        categorySlots,
                        parseLayoutControl(layout, roleCharacters, controlsRoot, "category-previous"),
                        parseLayoutControl(layout, roleCharacters, controlsRoot, "category-next"),
                        new MenuConfig.Control(controls.unequip().slots(),
                                parseTemplate(requireSection(controlsRoot, "reset.enabled", "controls.reset.enabled"), true),
                                parseTemplate(requireSection(controlsRoot, "reset.disabled", "controls.reset.disabled"), true),
                                controlsRoot.getBoolean("reset.hide-when-disabled", false)),
                        parseLayoutButton(layout, roleCharacters, controlsRoot, "back", false),
                        MenuReturnAction.parse(controlsRoot.getConfigurationSection("back.action"))
                ),
                yaml.getBoolean("show-unowned", true),
                buttons,
                ExternalMenuConfig.parse(yaml.getConfigurationSection("external-menu"), templates, categorySlots),
                yaml.getBoolean("default-owned-only", true)
        );
    }

    private LinkedHashMap<String, MenuItemTemplate> parseStates(YamlConfiguration yaml) {
        LinkedHashMap<String, MenuItemTemplate> states = new LinkedHashMap<>();
        ConfigurationSection stateRoot = requireSection(yaml, "cosmetic-states", "cosmetic-states");
        for (String state : stateRoot.getKeys(false)) {
            states.put(state.toLowerCase(Locale.ROOT), parseTemplate(
                    requireSection(stateRoot, state, "cosmetic-states." + state),
                    false
            ));
        }
        if (!states.keySet().containsAll(REQUIRED_STATES)) {
            throw new IllegalArgumentException("cosmetic-states 必须包含 " + String.join(", ", REQUIRED_STATES));
        }
        return states;
    }

    private MenuConfig.Control parseLayoutControl(
            MenuLayout layout,
            Map<String, Character> roles,
            ConfigurationSection root,
            String key
    ) {
        ConfigurationSection section = requireSection(root, key, "controls." + key);
        return new MenuConfig.Control(
                layout.slots(roles.get(key)),
                parseTemplate(requireSection(section, "enabled", "controls." + key + ".enabled"), true),
                parseTemplate(requireSection(section, "disabled", "controls." + key + ".disabled"), true),
                section.getBoolean("hide-when-disabled", false)
        );
    }

    private MenuConfig.Tab parseTab(MenuLayout layout, Map<String, Character> roles, ConfigurationSection root, String key) {
        ConfigurationSection section = requireSection(root, key, key);
        return new MenuConfig.Tab(layout.slots(roles.get(key)),
                templates.variant(section, "selected", "item"), templates.variant(section, "unselected", "item"));
    }

    private MenuConfig.Button parseLayoutButton(
            MenuLayout layout,
            Map<String, Character> roles,
            ConfigurationSection root,
            String key,
            boolean required
    ) {
        ConfigurationSection section = requireSection(root, key, "controls." + key);
        return new MenuConfig.Button(
                required ? requiredRoleSlots(layout, roles.get(key), "roles." + key) : layout.slots(roles.get(key)),
                parseTemplate(requireSection(section, "item", "controls." + key + ".item"), true)
        );
    }

    private Map<String, Character> roles(ConfigurationSection section, String... keys) {
        LinkedHashMap<String, Character> result = new LinkedHashMap<>();
        HashSet<Character> seen = new HashSet<>();
        var names = new java.util.ArrayList<>(java.util.List.of(keys));
        for (String optional : java.util.List.of("effects-menu", "spawn-menu", "owned-filter", "quality-filter"))
            if (section.contains(optional)) names.add(optional);
        for (String key : names) {
            String value = requiredString(section, key, "roles." + key);
            if (value.length() != 1) {
                throw new IllegalArgumentException("roles." + key + " 必须是单个字符");
            }
            char role = value.charAt(0);
            if (!seen.add(role)) {
                throw new IllegalArgumentException("roles 中的字符不能重复：" + role);
            }
            result.put(key, role);
        }
        return Map.copyOf(result);
    }

    private List<Integer> requiredRoleSlots(MenuLayout layout, char role, String path) {
        List<Integer> slots = layout.slots(role);
        if (slots.isEmpty()) {
            throw new IllegalArgumentException(path + " 在 layout 中没有对应槽位");
        }
        return slots;
    }

    private MenuItemTemplate parseTemplate(ConfigurationSection section, boolean iconRequired) {
        return templates.parse(section, iconRequired);
    }

    private ConfigurationSection requireSection(ConfigurationSection parent, String child, String path) {
        ConfigurationSection section = parent.getConfigurationSection(child);
        if (section == null) {
            throw new IllegalArgumentException(path + " 必须是对象节点");
        }
        return section;
    }

    private String requiredString(ConfigurationSection section, String child, String path) {
        String value = section.getString(child);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(path + " 不能为空");
        }
        return value.trim();
    }

}
