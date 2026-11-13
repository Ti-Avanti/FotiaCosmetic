package gg.fotia.cosmetic.gui;

/** 菜单筛选仅保存于玩家会话，不改变真实所有权。 */
public enum OwnershipFilter {
    ALL, OWNED, UNOWNED;

    public boolean matches(boolean owned) { return this == ALL || owned == (this == OWNED); }
    public OwnershipFilter next() { return values()[(ordinal() + 1) % values().length]; }
    public String languageKey() { return "ownership-filter." + name().toLowerCase(java.util.Locale.ROOT); }
}
