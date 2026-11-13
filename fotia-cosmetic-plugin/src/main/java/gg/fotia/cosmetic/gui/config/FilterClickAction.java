package gg.fotia.cosmetic.gui.config;

public enum FilterClickAction {
    OWNERSHIP, RARITY, RESET;

    public String languageKey() { return "filter-controls." + name().toLowerCase(java.util.Locale.ROOT); }
}
