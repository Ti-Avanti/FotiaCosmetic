package gg.fotia.cosmetic.gui;

/** 外部子分类的筛选状态，分页仍由统一菜单保存。 */
public record ExternalMenuState(String category, OwnershipFilter filter, String quality) {
    public ExternalMenuState {
        category = category == null ? "" : category;
        quality = quality == null ? "" : quality;
        filter = filter == null ? OwnershipFilter.ALL : filter;
    }
    public ExternalMenuState(String category, boolean ownedOnly, String quality) {
        this(category, ownedOnly ? OwnershipFilter.OWNED : OwnershipFilter.ALL, quality);
    }
    public boolean ownedOnly() { return filter == OwnershipFilter.OWNED; }
    public static ExternalMenuState empty() { return new ExternalMenuState("", false, ""); }
}
