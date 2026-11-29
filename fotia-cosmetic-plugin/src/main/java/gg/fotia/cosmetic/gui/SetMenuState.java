package gg.fotia.cosmetic.gui;

/** 详情只持有来源位置和选中成员，不保存任何拥有或穿戴副本。 */
public record SetMenuState(String id, int overviewPage, OwnershipFilter overviewOwnership, String focused, String overviewRarity, TrimMenuState trim) {
    public SetMenuState(String id, int overviewPage, OwnershipFilter ownership, String focused, String rarity) {
        this(id, overviewPage, ownership, focused, rarity, null);
    }
    public SetMenuState(String id, int overviewPage, OwnershipFilter overviewOwnership, String focused) {
        this(id, overviewPage, overviewOwnership, focused, "");
    }
    public SetMenuState {
        overviewRarity = overviewRarity == null ? "" : overviewRarity;
        id = id == null ? "" : id;
        overviewPage = Math.max(0, overviewPage);
        overviewOwnership = overviewOwnership == null ? OwnershipFilter.ALL : overviewOwnership;
        focused = focused == null ? "" : focused;
    }
    public static SetMenuState empty() { return new SetMenuState("", 0, OwnershipFilter.ALL, ""); }
}
