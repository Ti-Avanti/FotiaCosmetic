package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.api.model.WeaponType;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/** 武器类型和图标模板；页面导航统一使用 main.yml。 */
public record WeaponMenuConfig(Map<WeaponType, WeaponTab> weaponTabs,
                               Map<String, MenuItemTemplate> cosmeticStates, boolean showUnowned,
                               boolean defaultOwnedOnly) {
    public WeaponMenuConfig {
        weaponTabs = Collections.unmodifiableMap(new EnumMap<>(weaponTabs));
        cosmeticStates = Map.copyOf(cosmeticStates);
    }
    public WeaponMenuConfig(Map<WeaponType, WeaponTab> weaponTabs,
                            Map<String, MenuItemTemplate> cosmeticStates, boolean showUnowned) {
        this(weaponTabs, cosmeticStates, showUnowned, true);
    }
    public record WeaponTab(WeaponType weaponType, MenuItemTemplate selected, MenuItemTemplate unselected) {}
}
