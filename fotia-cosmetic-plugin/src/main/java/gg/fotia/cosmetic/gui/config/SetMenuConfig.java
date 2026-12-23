package gg.fotia.cosmetic.gui.config;

/** 套装列表、子套装列表和单件详情共用导航，独立配置箱子布局。 */
public record SetMenuConfig(boolean enabled, int categoryPosition, MenuItemTemplate selected,
                            MenuItemTemplate unselected, MenuItemTemplate cover,
                            MenuConfig list, MenuConfig detail, TrimMenuConfig trimControls,
                            MenuConfig children, MenuItemTemplate childrenCover) {
    public SetMenuConfig(boolean enabled, int position, MenuItemTemplate selected, MenuItemTemplate unselected,
                         MenuItemTemplate cover, MenuConfig list, MenuConfig detail) {
        this(enabled, position, selected, unselected, cover, list, detail, null, list, cover);
    }
    public static final String CATEGORY_ID = "sets";
    public static SetMenuConfig disabled() { return new SetMenuConfig(false, 0, null, null, null, null, null); }
}
