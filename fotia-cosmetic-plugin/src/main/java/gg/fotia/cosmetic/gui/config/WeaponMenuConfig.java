package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.api.model.WeaponType;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public record WeaponMenuConfig(
        String titleKey,
        int rows,
        List<Integer> weaponTypeSlots,
        List<Integer> contentSlots,
        Map<WeaponType, WeaponTab> weaponTabs,
        Map<String, MenuItemTemplate> cosmeticStates,
        Controls controls,
        MenuConfig.Filler filler
) {
    public WeaponMenuConfig {
        weaponTypeSlots = List.copyOf(weaponTypeSlots);
        contentSlots = List.copyOf(contentSlots);
        weaponTabs = Collections.unmodifiableMap(new EnumMap<>(weaponTabs));
        cosmeticStates = Map.copyOf(cosmeticStates);
    }

    public int size() {
        return rows * 9;
    }

    public record WeaponTab(
            WeaponType weaponType,
            MenuItemTemplate selected,
            MenuItemTemplate unselected
    ) {
    }

    public record Controls(
            MenuConfig.Control weaponPrevious,
            MenuConfig.Control weaponNext,
            MenuConfig.Control previous,
            MenuConfig.SingleControl back,
            MenuConfig.Control unequip,
            MenuConfig.SingleControl close,
            MenuConfig.Control next
    ) {
    }
}
