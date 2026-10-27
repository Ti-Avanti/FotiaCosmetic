package gg.fotia.cosmetic.gui.config;

import java.util.List;

/** 同一字符可占多个槽位；不同字符独立持有外观，但可以绑定同一功能。 */
public record MenuButtonDefinition(char symbol, List<Integer> slots, MenuButtonAction action,
                                   Appearance main, Appearance weapons, Appearance effects) {
    public MenuButtonDefinition { slots = List.copyOf(slots); }
    public MenuButtonDefinition(char symbol, List<Integer> slots, MenuButtonAction action, Appearance main, Appearance weapons) {
        this(symbol, slots, action, main, weapons, main);
    }

    public record Appearance(MenuItemTemplate active, MenuItemTemplate inactive, boolean hideWhenDisabled) {}
}
