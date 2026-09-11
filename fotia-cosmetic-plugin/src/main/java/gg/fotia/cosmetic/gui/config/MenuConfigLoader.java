package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.item.ItemSourceRegistry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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

        if (!yaml.getStringList("layout").isEmpty()) {
            return loadLayout(yaml);
        }
        return loadLegacy(yaml);
    }

    private MenuConfig loadLayout(YamlConfiguration yaml) {
        MenuLayout layout = MenuLayout.parse(yaml.getStringList("layout"));
        ConfigurationSection roles = requireSection(yaml, "roles", "roles");
        Map<String, Character> roleCharacters = roles(
                roles,
                "category",
                "weapon-menu",
                "cosmetic",
                "previous",
                "unequip",
                "close",
                "next",
                "filler"
        );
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
        if (categoryRoot.getKeys(false).size() != categorySlots.size()) {
            throw new IllegalArgumentException("layout 中 category 槽位数量必须与 categories 数量一致");
        }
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
                    categorySlots.get(categoryIndex++),
                    target,
                    parseTemplate(requireSection(section, "selected", "categories." + rawId + ".selected"), true),
                    parseTemplate(requireSection(section, "unselected", "categories." + rawId + ".unselected"), true)
            ));
        }
        if (categories.isEmpty()) {
            throw new IllegalArgumentException("categories 至少需要一个分类");
        }

        ConfigurationSection weaponMenuRoot = requireSection(yaml, "weapon-menu", "weapon-menu");
        MenuConfig.SingleControl weaponMenu = new MenuConfig.SingleControl(
                singleRoleSlot(layout, roleCharacters.get("weapon-menu"), "roles.weapon-menu"),
                parseTemplate(requireSection(weaponMenuRoot, "item", "weapon-menu.item"), true)
        );
        LinkedHashMap<String, MenuItemTemplate> states = parseStates(yaml);
        ConfigurationSection controlsRoot = requireSection(yaml, "controls", "controls");
        MenuConfig.Controls controls = new MenuConfig.Controls(
                parseLayoutControl(layout, roleCharacters, controlsRoot, "previous"),
                parseLayoutControl(layout, roleCharacters, controlsRoot, "unequip"),
                parseLayoutSingleControl(layout, roleCharacters, controlsRoot, "close"),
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
                filler
        );
    }

    private MenuConfig loadLegacy(YamlConfiguration yaml) {

        String titleKey = requiredString(yaml, "title-key", "title-key");
        int rows = yaml.getInt("rows", 6);
        if (rows < 1 || rows > 6) {
            throw new IllegalArgumentException("rows 必须在 1 到 6 之间");
        }
        int size = rows * 9;
        List<Integer> contentSlots = requiredSlots(yaml, "content-slots", size);
        Set<Integer> occupied = new HashSet<>(contentSlots);

        LinkedHashMap<String, MenuConfig.Category> categories = new LinkedHashMap<>();
        MenuConfig.SingleControl weaponMenu = null;
        ConfigurationSection categoryRoot = requireSection(yaml, "categories", "categories");
        for (String rawId : categoryRoot.getKeys(false)) {
            String id = rawId.toLowerCase(Locale.ROOT);
            ConfigurationSection section = requireSection(categoryRoot, rawId, "categories." + rawId);
            int slot = requiredSlot(section, "slot", size, "categories." + rawId + ".slot");
            reserve(occupied, slot, "categories." + rawId + ".slot");
            MenuConfig.Category category = new MenuConfig.Category(
                    id,
                    slot,
                    requiredString(section, "target", "categories." + rawId + ".target"),
                    parseTemplate(requireSection(section, "selected", "categories." + rawId + ".selected"), true),
                    parseTemplate(requireSection(section, "unselected", "categories." + rawId + ".unselected"), true)
            );
            if (category.target().equalsIgnoreCase("weapons")) {
                weaponMenu = new MenuConfig.SingleControl(category.slot(), category.unselected());
            } else {
                categories.put(id, category);
            }
        }
        if (categories.isEmpty()) {
            throw new IllegalArgumentException("categories 至少需要一个分类");
        }
        if (weaponMenu == null) {
            throw new IllegalArgumentException("旧版 categories 必须包含 target: weapons 的入口");
        }

        LinkedHashMap<String, MenuItemTemplate> states = parseStates(yaml);

        ConfigurationSection controlsRoot = requireSection(yaml, "controls", "controls");
        MenuConfig.Control previous = parseControl(controlsRoot, "previous", size, occupied);
        MenuConfig.Control unequip = parseControl(controlsRoot, "unequip", size, occupied);
        MenuConfig.SingleControl close = parseSingleControl(controlsRoot, "close", size, occupied);
        MenuConfig.Control next = parseControl(controlsRoot, "next", size, occupied);
        MenuConfig.Controls controls = new MenuConfig.Controls(previous, unequip, close, next);

        ConfigurationSection fillerRoot = requireSection(yaml, "filler", "filler");
        List<Integer> fillerSlots = new ArrayList<>();
        if (fillerRoot.getBoolean("enabled", true)) {
            for (int slot = 0; slot < size; slot++) {
                fillerSlots.add(slot);
            }
        }
        MenuConfig.Filler filler = new MenuConfig.Filler(
                fillerSlots,
                parseTemplate(requireSection(fillerRoot, "item", "filler.item"), true)
        );

        return new MenuConfig(
                titleKey,
                rows,
                contentSlots,
                categories,
                weaponMenu,
                states,
                controls,
                filler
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
                singleRoleSlot(layout, roles.get(key), "roles." + key),
                parseTemplate(requireSection(section, "enabled", "controls." + key + ".enabled"), true),
                parseTemplate(requireSection(section, "disabled", "controls." + key + ".disabled"), true)
        );
    }

    private MenuConfig.SingleControl parseLayoutSingleControl(
            MenuLayout layout,
            Map<String, Character> roles,
            ConfigurationSection root,
            String key
    ) {
        ConfigurationSection section = requireSection(root, key, "controls." + key);
        return new MenuConfig.SingleControl(
                singleRoleSlot(layout, roles.get(key), "roles." + key),
                parseTemplate(requireSection(section, "item", "controls." + key + ".item"), true)
        );
    }

    private Map<String, Character> roles(ConfigurationSection section, String... keys) {
        LinkedHashMap<String, Character> result = new LinkedHashMap<>();
        HashSet<Character> seen = new HashSet<>();
        for (String key : keys) {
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

    private int singleRoleSlot(MenuLayout layout, char role, String path) {
        List<Integer> slots = requiredRoleSlots(layout, role, path);
        if (slots.size() != 1) {
            throw new IllegalArgumentException(path + " 在 layout 中必须正好出现一次");
        }
        return slots.getFirst();
    }

    private MenuConfig.Control parseControl(
            ConfigurationSection root,
            String key,
            int size,
            Set<Integer> occupied
    ) {
        ConfigurationSection section = requireSection(root, key, "controls." + key);
        int slot = requiredSlot(section, "slot", size, "controls." + key + ".slot");
        reserve(occupied, slot, "controls." + key + ".slot");
        return new MenuConfig.Control(
                slot,
                parseTemplate(requireSection(section, "enabled", "controls." + key + ".enabled"), true),
                parseTemplate(requireSection(section, "disabled", "controls." + key + ".disabled"), true)
        );
    }

    private MenuConfig.SingleControl parseSingleControl(
            ConfigurationSection root,
            String key,
            int size,
            Set<Integer> occupied
    ) {
        ConfigurationSection section = requireSection(root, key, "controls." + key);
        int slot = requiredSlot(section, "slot", size, "controls." + key + ".slot");
        reserve(occupied, slot, "controls." + key + ".slot");
        return new MenuConfig.SingleControl(
                slot,
                parseTemplate(requireSection(section, "item", "controls." + key + ".item"), true)
        );
    }

    private MenuItemTemplate parseTemplate(ConfigurationSection section, boolean iconRequired) {
        return templates.parse(section, iconRequired);
    }

    private List<Integer> requiredSlots(ConfigurationSection section, String path, int size) {
        List<Integer> slots = section.getIntegerList(path);
        if (slots.isEmpty()) {
            throw new IllegalArgumentException(section.getCurrentPath() + "." + path + " 不能为空");
        }
        LinkedHashSet<Integer> unique = new LinkedHashSet<>();
        for (int slot : slots) {
            validateSlot(slot, size, section.getCurrentPath() + "." + path);
            if (!unique.add(slot)) {
                throw new IllegalArgumentException(section.getCurrentPath() + "." + path + " 包含重复槽位 " + slot);
            }
        }
        return List.copyOf(unique);
    }

    private int requiredSlot(ConfigurationSection section, String path, int size, String fullPath) {
        if (!section.contains(path)) {
            throw new IllegalArgumentException(fullPath + " 不能为空");
        }
        int slot = section.getInt(path);
        validateSlot(slot, size, fullPath);
        return slot;
    }

    private void validateSlot(int slot, int size, String path) {
        if (slot < 0 || slot >= size) {
            throw new IllegalArgumentException(path + " 超出菜单范围：" + slot);
        }
    }

    private void reserve(Set<Integer> occupied, int slot, String path) {
        if (!occupied.add(slot)) {
            throw new IllegalArgumentException(path + " 与其他菜单区域重复使用槽位 " + slot);
        }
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
