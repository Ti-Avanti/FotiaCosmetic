package gg.fotia.cosmetic.gui;

/** 只保存导航信息。上级是点击时的菜单状态，包含页码和筛选，不缓存物品或玩家资料。 */
public record SetMenuState(String id, boolean children, String focused, TrimMenuState trim, MenuState parent) {
    public static SetMenuState empty() { return new SetMenuState("", true, "", null, null); }

    SetMenuState focus(String member) {
        return new SetMenuState(id, children, member == null ? "" : member, trim, parent);
    }
}
