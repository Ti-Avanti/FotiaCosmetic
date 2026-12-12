package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.futureui.config.Node;
import java.util.*;
import org.bukkit.entity.Player;

/** 套装封面只携带导航数据，不能作为可装备的单件 ID。 */
final class FutureUiSetData {
    private FutureUiSetData() { }
    static List<Node> covers(ContentSnapshot c, Player p, PlayerCosmeticSnapshot profile,
                             FutureUiCosmeticSession session, int size, CosmeticMenuData.Listing listing) {
        return listing.covers().stream().skip((long) session.state.page() * size)
                .limit(size).map(set -> {
                    var progress = SetMenuData.progress(c, profile, set.id());
                    var row = new LinkedHashMap<String, Object>();
                    row.put("id", set.id()); row.put("name", SetMenuAppearance.name(c, p, set));
                    row.put("set-entry", true); row.put("set-member", false); row.put("weapon-entry", false);
                    row.put("selectable", true); row.put("owned", !progress.get("owned").equals("0"));
                    row.put("focused", false); row.put("selected", false); row.put("equipped", false);
                    row.put("hidden", false); row.put("busy", session.busy); row.put("icon", set.futureUiIcon());
                    row.put("state-label", c.locales().component(p, "set-menu.collection-short", progress));
                    row.put("detail-label", c.locales().component(p, "set-menu.wearing", progress));
                    row.put("rarity-label", MenuRarity.label(c, p, set.rarity()));
                    row.put("thumbnail-loading", false); row.put("thumbnail-available", false);
                    return Node.of(row);
                }).toList();
    }
}
