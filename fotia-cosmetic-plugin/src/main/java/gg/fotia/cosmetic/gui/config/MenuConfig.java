package gg.fotia.cosmetic.gui.config;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record MenuConfig(
        String titleKey,
        int rows,
        List<Integer> contentSlots,
        Map<String, Category> categories,
        WeaponTabs weaponTabs,
        Map<String, MenuItemTemplate> cosmeticStates,
        Controls controls,
        Filler filler
) {
    public MenuConfig {
        contentSlots = List.copyOf(contentSlots);
        categories = Collections.unmodifiableMap(new LinkedHashMap<>(categories));
        cosmeticStates = Collections.unmodifiableMap(new LinkedHashMap<>(cosmeticStates));
    }

    public int size() {
        return rows * 9;
    }

    public record Category(
            String id,
            int slot,
            String target,
            MenuItemTemplate selected,
            MenuItemTemplate unselected
    ) {
    }

    public record WeaponTabs(
            List<Integer> slots,
            MenuItemTemplate selected,
            MenuItemTemplate unselected
    ) {
        public WeaponTabs {
            slots = List.copyOf(slots);
        }
    }

    public record Controls(Control previous, Control unequip, SingleControl close, Control next) {
    }

    public record Control(int slot, MenuItemTemplate enabled, MenuItemTemplate disabled) {
    }

    public record SingleControl(int slot, MenuItemTemplate item) {
    }

    public record Filler(boolean enabled, MenuItemTemplate item) {
    }
}
