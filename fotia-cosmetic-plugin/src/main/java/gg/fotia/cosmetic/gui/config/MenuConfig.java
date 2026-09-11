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
        SingleControl weaponMenu,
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

    public record Controls(Control previous, Control unequip, SingleControl close, Control next) {
    }

    public record Control(int slot, MenuItemTemplate enabled, MenuItemTemplate disabled) {
    }

    public record SingleControl(int slot, MenuItemTemplate item) {
    }

    public record Filler(List<Integer> slots, MenuItemTemplate item) {
        public Filler {
            slots = List.copyOf(slots);
        }
    }
}
