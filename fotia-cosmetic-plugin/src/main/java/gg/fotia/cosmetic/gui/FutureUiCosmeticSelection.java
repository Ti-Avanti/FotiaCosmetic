package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import java.util.Optional;

/** 试穿仅存在于当前菜单会话，不修改拥有记录或实际装备。 */
final class FutureUiCosmeticSelection {
    private FutureUiCosmeticSelection() { }

    static Optional<CosmeticDefinition> focused(ContentSnapshot c, PlayerCosmeticSnapshot profile,
                                                FutureUiCosmeticSession session) {
        if (session.state.sets()) return session.state.setOverview() ? Optional.empty()
                : SetMenuData.member(c, session.state.set().id(), session.focused.isEmpty() ? session.state.set().focused() : session.focused)
                        .map(d -> CosmeticDefinition.appearance(d, profile));
        String id = session.focused.isEmpty()
                ? CosmeticMenuData.selected(profile, session.state.target(c)) : session.focused;
        if (id == null || id.isEmpty()) return Optional.empty();
        return c.catalog().find(id).map(d -> CosmeticDefinition.appearance(d, profile))
                .filter(d -> d.target().equals(session.state.target(c)))
                .filter(d -> session.focused.isEmpty() || d.obtainable());
    }

    static boolean preview(ContentSnapshot c, PlayerCosmeticSnapshot profile,
                           FutureUiCosmeticSession session, String id) {
        // 必须来自当前可浏览目录；禁用、未上架或其他分类的 ID 不可绕过菜单访问。
        if (CosmeticMenuData.entries(c, profile, session.state).stream().noneMatch(d -> d.id().equals(id))) return false;
        session.focused = id;
        if (session.state.setDetail()) session.state = session.state.withSetFocus(id);
        return true;
    }
}
