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
        Tab weaponMenu,
        Map<String, MenuItemTemplate> cosmeticStates,
        Controls controls,
        Filler filler,
        MenuUiOptions ui,
        MenuNavigation navigation,
        boolean showUnowned,
        List<MenuButtonDefinition> buttons,
        ExternalMenuConfig external,
        boolean defaultOwnedOnly
) {
    public MenuConfig {
        contentSlots = List.copyOf(contentSlots);
        categories = Collections.unmodifiableMap(new LinkedHashMap<>(categories));
        cosmeticStates = Collections.unmodifiableMap(new LinkedHashMap<>(cosmeticStates));
        buttons = List.copyOf(buttons);
        external = external == null ? ExternalMenuConfig.disabled() : external;
    }

    public MenuConfig(String titleKey, int rows, List<Integer> contentSlots, Map<String, Category> categories,
                      Tab weaponMenu, Map<String, MenuItemTemplate> cosmeticStates, Controls controls,
                      Filler filler, MenuUiOptions ui, MenuNavigation navigation, boolean showUnowned,
                      List<MenuButtonDefinition> buttons, ExternalMenuConfig external) {
        this(titleKey, rows, contentSlots, categories, weaponMenu, cosmeticStates, controls, filler, ui,
                navigation, showUnowned, buttons, external, true);
    }

    public MenuConfig(String titleKey, int rows, List<Integer> contentSlots, Map<String, Category> categories,
                      Tab weaponMenu, Map<String, MenuItemTemplate> cosmeticStates, Controls controls,
                      Filler filler, MenuUiOptions ui, MenuNavigation navigation, boolean showUnowned, List<MenuButtonDefinition> buttons) {
        this(titleKey, rows, contentSlots, categories, weaponMenu, cosmeticStates, controls, filler, ui, navigation, showUnowned, buttons, ExternalMenuConfig.disabled());
    }

    public MenuConfig(String titleKey, int rows, List<Integer> contentSlots, Map<String, Category> categories,
                      Tab weaponMenu, Map<String, MenuItemTemplate> cosmeticStates, Controls controls,
                      Filler filler, MenuUiOptions ui, MenuNavigation navigation, boolean showUnowned) {
        this(titleKey, rows, contentSlots, categories, weaponMenu, cosmeticStates, controls,
                filler, ui, navigation, showUnowned, List.of());
    }

    public MenuConfig(String titleKey, int rows, List<Integer> contentSlots, Map<String, Category> categories,
                      Tab weaponMenu, Map<String, MenuItemTemplate> cosmeticStates, Controls controls, Filler filler) {
        this(titleKey, rows, contentSlots, categories, weaponMenu, cosmeticStates, controls, filler, MenuUiOptions.inventory(), null, false);
    }

    public MenuConfig(String titleKey, int rows, List<Integer> contentSlots, Map<String, Category> categories,
                      Tab weaponMenu, Map<String, MenuItemTemplate> cosmeticStates, Controls controls,
                      Filler filler, MenuUiOptions ui) {
        this(titleKey, rows, contentSlots, categories, weaponMenu, cosmeticStates, controls, filler, ui, null, false);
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

    public record Controls(Control previous, Control unequip, Button close, Control next) {
    }

    public record Control(List<Integer> slots, MenuItemTemplate enabled, MenuItemTemplate disabled, boolean hideWhenDisabled) {
        public Control { slots = List.copyOf(slots); }
        public boolean visible(boolean active) { return active || !hideWhenDisabled; }
    }

    public record Tab(List<Integer> slots, MenuItemTemplate selected, MenuItemTemplate unselected) {
        public Tab { slots = List.copyOf(slots); }
    }

    public record Button(List<Integer> slots, MenuItemTemplate item) {
        public Button { slots = List.copyOf(slots); }
    }

    public record Filler(List<Integer> slots, MenuItemTemplate item) {
        public Filler {
            slots = List.copyOf(slots);
        }
    }
}
