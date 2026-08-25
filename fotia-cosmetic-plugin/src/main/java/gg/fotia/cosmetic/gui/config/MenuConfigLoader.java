package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.catalog.ItemSourceType;
import gg.fotia.cosmetic.item.ItemSource;
import gg.fotia.cosmetic.item.ItemSourceRegistry;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemFlag;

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
    private final ItemSourceRegistry sources;

    public MenuConfigLoader(File file, ItemSourceRegistry sources) {
        this.file = file;
        this.sources = sources;
    }

    public MenuConfig load() {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException exception) {
            throw new IllegalArgumentException(file.getAbsolutePath() + " 无法读取：" + exception.getMessage(), exception);
        }

        String titleKey = requiredString(yaml, "title-key", "title-key");
        int rows = yaml.getInt("rows", 6);
        if (rows < 1 || rows > 6) {
            throw new IllegalArgumentException("rows 必须在 1 到 6 之间");
        }
        int size = rows * 9;
        List<Integer> contentSlots = requiredSlots(yaml, "content-slots", size);
        Set<Integer> occupied = new HashSet<>(contentSlots);

        LinkedHashMap<String, MenuConfig.Category> categories = new LinkedHashMap<>();
        ConfigurationSection categoryRoot = requireSection(yaml, "categories", "categories");
        for (String rawId : categoryRoot.getKeys(false)) {
            String id = rawId.toLowerCase(Locale.ROOT);
            ConfigurationSection section = requireSection(categoryRoot, rawId, "categories." + rawId);
            int slot = requiredSlot(section, "slot", size, "categories." + rawId + ".slot");
            reserve(occupied, slot, "categories." + rawId + ".slot");
            categories.put(id, new MenuConfig.Category(
                    id,
                    slot,
                    requiredString(section, "target", "categories." + rawId + ".target"),
                    parseTemplate(requireSection(section, "selected", "categories." + rawId + ".selected"), true),
                    parseTemplate(requireSection(section, "unselected", "categories." + rawId + ".unselected"), true)
            ));
        }
        if (categories.isEmpty()) {
            throw new IllegalArgumentException("categories 至少需要一个分类");
        }

        ConfigurationSection weaponRoot = requireSection(yaml, "weapon-tabs", "weapon-tabs");
        List<Integer> weaponSlots = requiredSlots(weaponRoot, "slots", size);
        if (weaponSlots.size() != WeaponType.values().length) {
            throw new IllegalArgumentException("weapon-tabs.slots 必须正好提供 " + WeaponType.values().length + " 个槽位");
        }
        for (int slot : weaponSlots) {
            reserve(occupied, slot, "weapon-tabs.slots");
        }
        MenuConfig.WeaponTabs weaponTabs = new MenuConfig.WeaponTabs(
                weaponSlots,
                parseTemplate(requireSection(weaponRoot, "selected", "weapon-tabs.selected"), true),
                parseTemplate(requireSection(weaponRoot, "unselected", "weapon-tabs.unselected"), true)
        );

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

        ConfigurationSection controlsRoot = requireSection(yaml, "controls", "controls");
        MenuConfig.Control previous = parseControl(controlsRoot, "previous", size, occupied);
        MenuConfig.Control unequip = parseControl(controlsRoot, "unequip", size, occupied);
        MenuConfig.SingleControl close = parseSingleControl(controlsRoot, "close", size, occupied);
        MenuConfig.Control next = parseControl(controlsRoot, "next", size, occupied);
        MenuConfig.Controls controls = new MenuConfig.Controls(previous, unequip, close, next);

        ConfigurationSection fillerRoot = requireSection(yaml, "filler", "filler");
        MenuConfig.Filler filler = new MenuConfig.Filler(
                fillerRoot.getBoolean("enabled", true),
                parseTemplate(requireSection(fillerRoot, "item", "filler.item"), true)
        );

        return new MenuConfig(
                titleKey,
                rows,
                contentSlots,
                categories,
                weaponTabs,
                states,
                controls,
                filler
        );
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
        boolean replaceIcon = section.getBoolean("replace-icon", false);
        ItemSourceType sourceType = parseEnum(
                ItemSourceType.class,
                section.getString("source", "VANILLA"),
                section.getCurrentPath() + ".source"
        );
        String id = optionalString(section, "id");
        if ((iconRequired || replaceIcon) && id == null) {
            throw new IllegalArgumentException(section.getCurrentPath() + ".id 不能为空");
        }
        if (id != null) {
            ItemSource source = sources.source(sourceType).orElseThrow(() ->
                    new IllegalArgumentException(section.getCurrentPath() + ".source 所需插件未启用：" + sourceType)
            );
            if (!source.valid(id)) {
                throw new IllegalArgumentException(section.getCurrentPath() + ".id 无法构建：" + id);
            }
        }

        String itemModel = optionalString(section, "item-model");
        String tooltipStyle = optionalString(section, "tooltip-style");
        validateKey(itemModel, section.getCurrentPath() + ".item-model");
        validateKey(tooltipStyle, section.getCurrentPath() + ".tooltip-style");

        LinkedHashSet<ItemFlag> flags = new LinkedHashSet<>();
        for (String raw : section.getStringList("flags")) {
            flags.add(parseEnum(ItemFlag.class, raw, section.getCurrentPath() + ".flags"));
        }
        return new MenuItemTemplate(
                replaceIcon,
                sourceType,
                id,
                section.getInt("amount", 1),
                optionalString(section, "name-key"),
                optionalString(section, "name"),
                section.getStringList("lore-keys"),
                section.getStringList("lore"),
                itemModel,
                section.contains("custom-model-data") ? section.getInt("custom-model-data") : null,
                tooltipStyle,
                section.contains("glow") ? section.getBoolean("glow") : null,
                flags
        );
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

    private void validateKey(String value, String path) {
        if (value != null && NamespacedKey.fromString(value) == null) {
            throw new IllegalArgumentException(path + " 不是有效命名空间键：" + value);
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

    private String optionalString(ConfigurationSection section, String child) {
        String value = section.getString(child);
        return value == null || value.isBlank() ? null : value.trim();
    }

    private <E extends Enum<E>> E parseEnum(Class<E> type, String raw, String path) {
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException(path + " 的值无效：" + raw, exception);
        }
    }
}
