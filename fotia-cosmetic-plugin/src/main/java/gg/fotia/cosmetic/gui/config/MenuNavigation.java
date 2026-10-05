package gg.fotia.cosmetic.gui.config;

import java.util.List;

/** 同一菜单的一级导航、二级分页和武器恢复按钮。 */
public record MenuNavigation(
        MenuConfig.Tab main,
        MenuConfig.Tab legendary,
        List<Integer> categorySlots,
        MenuConfig.Control previous,
        MenuConfig.Control next,
        MenuConfig.Control reset,
        MenuConfig.Button back,
        MenuReturnAction backAction
) {
    public MenuNavigation { categorySlots = List.copyOf(categorySlots); }
}
