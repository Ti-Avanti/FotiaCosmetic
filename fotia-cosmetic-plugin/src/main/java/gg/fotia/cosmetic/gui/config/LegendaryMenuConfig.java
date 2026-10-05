package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.api.model.WeaponTarget;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** 本地目录是分类显示的依据，不要求安装实际武器插件。 */
public record LegendaryMenuConfig(Map<String, Entry> weapons) {
    public LegendaryMenuConfig { weapons = Collections.unmodifiableMap(new LinkedHashMap<>(weapons)); }
    public static LegendaryMenuConfig empty() { return new LegendaryMenuConfig(Map.of()); }
    public record Entry(String id, WeaponTarget target, MenuItemTemplate icon, boolean providerIcon,
                        MenuItemTemplate selected, MenuItemTemplate unselected) {}
}
