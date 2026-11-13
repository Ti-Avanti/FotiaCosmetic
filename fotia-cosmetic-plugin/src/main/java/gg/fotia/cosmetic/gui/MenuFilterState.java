package gg.fotia.cosmetic.gui;

/** 应用值属于列表；草稿仅在筛选界面内存在，关闭或返回不会提交。 */
public record MenuFilterState(String rarity, Draft draft) {
    public MenuFilterState { rarity = rarity == null ? "" : rarity; }
    public static MenuFilterState empty() { return new MenuFilterState("", null); }
    public record Draft(OwnershipFilter ownership, String rarity, int page) {
        public Draft {
            ownership = ownership == null ? OwnershipFilter.OWNED : ownership;
            rarity = rarity == null ? "" : rarity;
            page = Math.max(0, page);
        }
    }
}
