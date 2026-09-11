package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.item.ItemSourceRegistry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class WeaponMenuConfigLoader {
    private static final Set<String> REQUIRED_STATES = Set.of("available", "equipped", "locked", "hidden");

    private final File file;
    private final MenuTemplateParser templates;

    public WeaponMenuConfigLoader(File file, ItemSourceRegistry sources) {
        this.file = file;
        this.templates = new MenuTemplateParser(sources);
    }

    public WeaponMenuConfig load() {
        YamlConfiguration yaml = loadYaml();
        MenuLayout layout = MenuLayout.parse(yaml.getStringList("layout"));
        ConfigurationSection roles = requireSection(yaml, "roles", "roles");
        Map<String, Character> roleCharacters = roles(
                roles,
                "weapon-type",
                "weapon-previous",
                "weapon-next",
                "cosmetic",
                "previous",
                "back",
                "unequip",
                "close",
                "next",
                "filler"
        );
        List<Integer> weaponSlots = requiredSlots(layout, roleCharacters.get("weapon-type"), "roles.weapon-type");
        List<Integer> contentSlots = requiredSlots(layout, roleCharacters.get("cosmetic"), "roles.cosmetic");

        ConfigurationSection weaponRoot = requireSection(yaml, "weapon-types", "weapon-types");
        EnumMap<WeaponType, WeaponMenuConfig.WeaponTab> weaponTabs = new EnumMap<>(WeaponType.class);
        WeaponType[] weaponTypes = WeaponType.values();
        for (int index = 0; index < weaponTypes.length; index++) {
            WeaponType weaponType = weaponTypes[index];
            String key = weaponType.name().toLowerCase(Locale.ROOT);
            ConfigurationSection section = requireSection(weaponRoot, key, "weapon-types." + key);
            weaponTabs.put(weaponType, new WeaponMenuConfig.WeaponTab(
                    weaponType,
                    templates.parse(requireSection(section, "selected", "weapon-types." + key + ".selected"), true),
                    templates.parse(requireSection(section, "unselected", "weapon-types." + key + ".unselected"), true)
            ));
        }

        Map<String, MenuItemTemplate> states = states(yaml);
        ConfigurationSection controlsRoot = requireSection(yaml, "controls", "controls");
        WeaponMenuConfig.Controls controls = new WeaponMenuConfig.Controls(
                control(layout, roleCharacters, controlsRoot, "weapon-previous"),
                control(layout, roleCharacters, controlsRoot, "weapon-next"),
                control(layout, roleCharacters, controlsRoot, "previous"),
                singleControl(layout, roleCharacters, controlsRoot, "back"),
                control(layout, roleCharacters, controlsRoot, "unequip"),
                singleControl(layout, roleCharacters, controlsRoot, "close"),
                control(layout, roleCharacters, controlsRoot, "next")
        );
        ConfigurationSection fillerRoot = requireSection(yaml, "filler", "filler");
        MenuConfig.Filler filler = new MenuConfig.Filler(
                layout.slots(roleCharacters.get("filler")),
                templates.parse(requireSection(fillerRoot, "item", "filler.item"), true)
        );
        return new WeaponMenuConfig(
                requiredString(yaml, "title-key", "title-key"),
                layout.rows(),
                weaponSlots,
                contentSlots,
                weaponTabs,
                states,
                controls,
                filler
        );
    }

    private YamlConfiguration loadYaml() {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
            return yaml;
        } catch (IOException | InvalidConfigurationException exception) {
            throw new IllegalArgumentException(file.getAbsolutePath() + " 无法读取：" + exception.getMessage(), exception);
        }
    }

    private Map<String, MenuItemTemplate> states(YamlConfiguration yaml) {
        LinkedHashMap<String, MenuItemTemplate> states = new LinkedHashMap<>();
        ConfigurationSection root = requireSection(yaml, "cosmetic-states", "cosmetic-states");
        for (String state : root.getKeys(false)) {
            states.put(state.toLowerCase(Locale.ROOT), templates.parse(
                    requireSection(root, state, "cosmetic-states." + state),
                    false
            ));
        }
        if (!states.keySet().containsAll(REQUIRED_STATES)) {
            throw new IllegalArgumentException("cosmetic-states 必须包含 " + String.join(", ", REQUIRED_STATES));
        }
        return Map.copyOf(states);
    }

    private MenuConfig.Control control(
            MenuLayout layout,
            Map<String, Character> roles,
            ConfigurationSection root,
            String key
    ) {
        ConfigurationSection section = requireSection(root, key, "controls." + key);
        return new MenuConfig.Control(
                singleSlot(layout, roles.get(key), "roles." + key),
                templates.parse(requireSection(section, "enabled", "controls." + key + ".enabled"), true),
                templates.parse(requireSection(section, "disabled", "controls." + key + ".disabled"), true)
        );
    }

    private MenuConfig.SingleControl singleControl(
            MenuLayout layout,
            Map<String, Character> roles,
            ConfigurationSection root,
            String key
    ) {
        ConfigurationSection section = requireSection(root, key, "controls." + key);
        return new MenuConfig.SingleControl(
                singleSlot(layout, roles.get(key), "roles." + key),
                templates.parse(requireSection(section, "item", "controls." + key + ".item"), true)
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

    private List<Integer> requiredSlots(MenuLayout layout, char role, String path) {
        List<Integer> slots = layout.slots(role);
        if (slots.isEmpty()) {
            throw new IllegalArgumentException(path + " 在 layout 中没有对应槽位");
        }
        return slots;
    }

    private int singleSlot(MenuLayout layout, char role, String path) {
        List<Integer> slots = requiredSlots(layout, role, path);
        if (slots.size() != 1) {
            throw new IllegalArgumentException(path + " 在 layout 中必须正好出现一次");
        }
        return slots.getFirst();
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
