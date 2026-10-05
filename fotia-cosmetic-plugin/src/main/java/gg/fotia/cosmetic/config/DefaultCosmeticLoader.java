package gg.fotia.cosmetic.config;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.catalog.CosmeticCatalog;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Locale;

public final class DefaultCosmeticLoader {
    private final File file;
    private final CosmeticCatalog catalog;

    public DefaultCosmeticLoader(File file, CosmeticCatalog catalog) {
        this.file = file;
        this.catalog = catalog;
    }

    public DefaultCosmetics load() {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException exception) {
            throw new IllegalArgumentException(file.getAbsolutePath() + " 无法读取：" + exception.getMessage(), exception);
        }
        ConfigurationSection slots = yaml.getConfigurationSection("slots");
        if (slots == null) {
            throw invalid("slots", "必须是部位配置节点，可使用 slots: {} 关闭全部默认时装");
        }
        EnumMap<CosmeticSlot, CosmeticDefinition> defaults = new EnumMap<>(CosmeticSlot.class);
        for (String key : slots.getKeys(false)) {
            String path = "slots." + key;
            CosmeticSlot slot;
            try {
                slot = CosmeticSlot.valueOf(key.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                throw invalid(path, "未知部位，可用值：head、chest、legs、feet、back、off_hand、balloon");
            }
            if (!slots.isString(key)) {
                throw invalid(path, "必须填写时装 ID 字符串，空字符串表示关闭该部位的默认时装");
            }
            String id = slots.getString(key, "").trim();
            if (id.isEmpty()) {
                continue;
            }
            CosmeticDefinition definition = catalog.find(id)
                    .orElseThrow(() -> invalid(path, "时装不存在、未启用或已被配置校验隔离：" + id));
            if (!(definition.target() instanceof SlotTarget target) || target.slot() != slot) {
                throw invalid(path, "时装 " + id + " 属于 " + definition.target().key() + "，与配置部位不匹配");
            }
            if (defaults.putIfAbsent(slot, definition) != null) {
                throw invalid(path, "重复配置了同一个部位");
            }
        }
        return new DefaultCosmetics(defaults);
    }

    private IllegalArgumentException invalid(String path, String message) {
        return new IllegalArgumentException(file.getAbsolutePath() + "#" + path + "：" + message);
    }
}
