package gg.fotia.cosmetic.gui.config;

/** 套装作为主菜单的虚拟分类，列表和详情分别配置箱子布局。 */
public record SetMenuConfig(boolean enabled, int categoryPosition, MenuItemTemplate selected,
                            MenuItemTemplate unselected, MenuItemTemplate cover,
                            MenuConfig list, MenuConfig detail) {
    public static final String CATEGORY_ID = "sets";
    public static SetMenuConfig disabled() { return new SetMenuConfig(false, 0, null, null, null, null, null); }
}
