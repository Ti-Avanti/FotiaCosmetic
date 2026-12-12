package gg.fotia.cosmetic.gui.config;

import java.util.Locale;

/** 独立按钮可绑定的现有菜单功能。 */
public enum MenuButtonAction {
    MAIN_MENU(Kind.TAB), WEAPON_MENU(Kind.TAB), LEGENDARY_MENU(Kind.TAB), EFFECTS_MENU(Kind.TAB), SPAWN_MENU(Kind.TAB),
    OWNED_FILTER(Kind.CONTROL), QUALITY_FILTER(Kind.CONTROL),
    PREVIOUS(Kind.CONTROL), NEXT(Kind.CONTROL),
    CATEGORY_PREVIOUS(Kind.CONTROL), CATEGORY_NEXT(Kind.CONTROL),
    UNEQUIP(Kind.CONTROL), RESET(Kind.CONTROL), BACK(Kind.BUTTON), CLOSE(Kind.BUTTON);

    public enum Kind { TAB, CONTROL, BUTTON }

    private final Kind kind;

    MenuButtonAction(Kind kind) { this.kind = kind; }
    public Kind kind() { return kind; }
    public String key() { return name().toLowerCase(Locale.ROOT).replace('_', '-'); }

    public static MenuButtonAction parse(String value, String path) {
        if (value != null) for (MenuButtonAction action : values())
            if (action.key().equals(value.trim().toLowerCase(Locale.ROOT))) return action;
        throw new IllegalArgumentException(path + " 不是有效的按钮功能：" + value);
    }
}
