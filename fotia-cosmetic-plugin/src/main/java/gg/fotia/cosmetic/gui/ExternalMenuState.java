package gg.fotia.cosmetic.gui;

/** 外部子分类的筛选状态，分页仍由统一菜单保存。 */
public record ExternalMenuState(String category, boolean ownedOnly, String quality) {
    public ExternalMenuState {
        category = category == null ? "" : category;
        quality = quality == null ? "" : quality;
    }
    public static ExternalMenuState empty() { return new ExternalMenuState("", false, ""); }
}
