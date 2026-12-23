package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;

/** 菜单筛选仅保存于玩家会话，不改变真实所有权。 */
public enum OwnershipFilter {
    ALL, OWNED, UPGRADED, UNOWNED;

    public boolean matches(boolean owned) {
        return this == ALL || this == OWNED && owned || this == UNOWNED && !owned;
    }

    boolean matches(PlayerCosmeticSnapshot profile, String id) {
        boolean owned = SetMenuData.owned(profile, id);
        return this == UPGRADED ? owned && profile.upgradedCosmetics().contains(id) : matches(owned);
    }

    /** 不提供进阶状态的分类跳过进阶筛选。 */
    public OwnershipFilter next() { return next(true, false); }

    OwnershipFilter next(boolean showUnowned, boolean upgrades) {
        return switch (this) {
            case ALL -> OWNED;
            case OWNED -> upgrades ? UPGRADED : showUnowned ? UNOWNED : OWNED;
            case UPGRADED -> showUnowned ? UNOWNED : OWNED;
            case UNOWNED -> showUnowned ? ALL : OWNED;
        };
    }

    public String languageKey() { return "ownership-filter." + name().toLowerCase(java.util.Locale.ROOT); }
}
