package gg.fotia.cosmetic.policy;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.catalog.CosmeticTargets;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class DisplayPolicyLoader {
    private final File file;

    public DisplayPolicyLoader(File file) {
        this.file = file;
    }

    public DisplayPolicy load() {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException exception) {
            throw new IllegalArgumentException(file.getAbsolutePath() + " 无法读取：" + exception.getMessage(), exception);
        }

        ConfigurationSection globalSection = requireSection(yaml, "global", "global");
        PolicyLayer global = parseLayer(globalSection, "global");
        for (CosmeticSlot slot : CosmeticSlot.values()) {
            if (!global.slots().containsKey(slot)) {
                throw new IllegalArgumentException("global.slots 缺少 " + slot.name().toLowerCase(Locale.ROOT));
            }
        }
        for (WeaponType weaponType : WeaponType.values()) {
            if (!global.weapons().containsKey(weaponType)) {
                throw new IllegalArgumentException("global.weapons 缺少 " + weaponType.name().toLowerCase(Locale.ROOT));
            }
        }

        LinkedHashMap<String, ServerPolicy> servers = new LinkedHashMap<>();
        ConfigurationSection serverRoot = yaml.getConfigurationSection("servers");
        if (serverRoot != null) {
            for (String serverId : serverRoot.getKeys(false)) {
                ConfigurationSection serverSection = requireSection(serverRoot, serverId, "servers." + serverId);
                PolicyLayer serverLayer = parseLayer(serverSection, "servers." + serverId);
                LinkedHashMap<String, PolicyLayer> worlds = new LinkedHashMap<>();
                ConfigurationSection worldRoot = serverSection.getConfigurationSection("worlds");
                if (worldRoot != null) {
                    for (String worldName : worldRoot.getKeys(false)) {
                        ConfigurationSection worldSection = requireSection(
                                worldRoot,
                                worldName,
                                "servers." + serverId + ".worlds." + worldName
                        );
                        worlds.put(worldName, parseLayer(
                                worldSection,
                                "servers." + serverId + ".worlds." + worldName
                        ));
                    }
                }
                servers.put(serverId, new ServerPolicy(serverLayer, worlds));
            }
        }
        return new DisplayPolicy(global, servers);
    }

    private PolicyLayer parseLayer(ConfigurationSection section, String path) {
        EnumMap<CosmeticSlot, RenderMode> slots = new EnumMap<>(CosmeticSlot.class);
        ConfigurationSection slotSection = section.getConfigurationSection("slots");
        if (slotSection != null) {
            for (String key : slotSection.getKeys(false)) {
                CosmeticSlot slot;
                try {
                    slot = CosmeticTargets.parseSlot(key);
                } catch (IllegalArgumentException exception) {
                    throw new IllegalArgumentException(path + ".slots." + key + " 的部位无效", exception);
                }
                slots.put(slot, parseMode(slotSection.getString(key), path + ".slots." + key));
            }
        }

        EnumMap<WeaponType, RenderMode> weapons = new EnumMap<>(WeaponType.class);
        ConfigurationSection weaponSection = section.getConfigurationSection("weapons");
        if (weaponSection != null) {
            for (String key : weaponSection.getKeys(false)) {
                WeaponType weaponType = parseEnum(WeaponType.class, key, path + ".weapons." + key);
                RenderMode mode = parseMode(weaponSection.getString(key), path + ".weapons." + key);
                if (mode == RenderMode.FOTIAMODEL) throw new IllegalArgumentException(path + ".weapons." + key + "：FOTIAMODEL 仅用于身体时装部位，武器继续使用物品皮肤");
                weapons.put(weaponType, mode);
            }
        }
        return new PolicyLayer(slots, weapons, weaponMaterials(section, path));
    }

    private Map<WeaponType, Set<Material>> weaponMaterials(ConfigurationSection layer, String path) {
        if (!layer.contains("weapon-materials")) return Map.of();
        String root = path + ".weapon-materials";
        ConfigurationSection section = requireSection(layer, "weapon-materials", root);
        EnumMap<WeaponType, Set<Material>> result = new EnumMap<>(WeaponType.class);
        for (String key : section.getKeys(false)) {
            String entry = root + "." + key;
            WeaponType type = parseEnum(WeaponType.class, key, entry);
            List<?> values = section.getList(key);
            if (values == null) throw new IllegalArgumentException(entry + " 必须是原版物品材质列表");
            EnumSet<Material> materials = EnumSet.noneOf(Material.class);
            for (Object value : values) {
                String name = value instanceof String text ? text.trim().toLowerCase(Locale.ROOT) : "";
                if (name.startsWith("minecraft:")) name = name.substring("minecraft:".length());
                Material material = Material.getMaterial(name.toUpperCase(Locale.ROOT));
                if (material == null || material.isLegacy() || material.isAir() || !material.isItem()) {
                    throw new IllegalArgumentException(entry + " 的原版物品材质无效：" + value);
                }
                materials.add(material);
            }
            result.put(type, materials);
        }
        return result;
    }

    private RenderMode parseMode(String raw, String path) {
        if (raw == null) {
            throw new IllegalArgumentException(path + " 必须是 ACTUAL、VIRTUAL、FOTIAMODEL 或 HIDDEN");
        }
        return parseEnum(RenderMode.class, raw, path);
    }

    private <E extends Enum<E>> E parseEnum(Class<E> type, String raw, String path) {
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException(path + " 的值无效：" + raw, exception);
        }
    }

    private ConfigurationSection requireSection(ConfigurationSection parent, String child, String path) {
        ConfigurationSection section = parent.getConfigurationSection(child);
        if (section == null) {
            throw new IllegalArgumentException(path + " 必须是对象节点");
        }
        return section;
    }
}
