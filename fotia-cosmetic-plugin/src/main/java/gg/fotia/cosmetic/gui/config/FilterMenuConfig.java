package gg.fotia.cosmetic.gui.config;

import java.util.*;
import org.bukkit.event.inventory.ClickType;

public record FilterMenuConfig(Map<ClickType, FilterClickAction> clickActions, MenuItemTemplate entry,
                               String hintKey, int futureUiPageSize, boolean installFutureUiTemplates,
                               boolean upgradedFilter, boolean showUpgradeHint) {
    public FilterMenuConfig(Map<ClickType, FilterClickAction> clickActions, MenuItemTemplate entry, String hintKey,
                            int futureUiPageSize, boolean installFutureUiTemplates) {
        this(clickActions, entry, hintKey, futureUiPageSize, installFutureUiTemplates, true, true);
    }
    public FilterMenuConfig { clickActions = Collections.unmodifiableMap(new LinkedHashMap<>(clickActions)); }
}
