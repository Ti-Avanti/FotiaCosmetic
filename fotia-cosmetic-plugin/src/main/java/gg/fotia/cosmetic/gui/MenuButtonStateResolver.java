package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.gui.config.MenuButtonAction;

/** 同一功能共享可用/选中状态，与按钮材质和放置位置无关。 */
final class MenuButtonStateResolver {
    private MenuButtonStateResolver() {}

    record Context(MenuView view, boolean previous, boolean next,
                   boolean categoryPrevious, boolean categoryNext, boolean selectedCosmetic,
                   boolean effectsAvailable, boolean ownedOnly, boolean qualitySelected,
                   boolean ownershipAvailable, boolean ownershipLocked, boolean spawnTab) {
        Context(MenuView view, boolean previous, boolean next, boolean categoryPrevious, boolean categoryNext,
                boolean selectedCosmetic, boolean effectsAvailable, boolean ownedOnly, boolean qualitySelected) {
            this(view, previous, next, categoryPrevious, categoryNext, selectedCosmetic, effectsAvailable,
                    ownedOnly, qualitySelected, view == MenuView.EFFECTS, false, false);
        }
        Context(MenuView view, boolean previous, boolean next, boolean categoryPrevious, boolean categoryNext, boolean selectedCosmetic) {
            this(view, previous, next, categoryPrevious, categoryNext, selectedCosmetic, false, false, false);
        }
    }
    record State(boolean active, boolean clickable, MenuAction action) {}

    static State resolve(MenuButtonAction action, Context context) {
        return switch (action) {
            case MAIN_MENU -> tab(MenuView.MAIN, context);
            case WEAPON_MENU -> tab(MenuView.WEAPONS, context);
            case LEGENDARY_MENU -> tab(MenuView.LEGENDARY, context);
            case SPAWN_MENU -> new State(context.spawnTab(), context.effectsAvailable(), new MenuAction.OpenSpawn());
            case EFFECTS_MENU -> new State(context.view() == MenuView.EFFECTS && !context.spawnTab(),
                    context.effectsAvailable(), new MenuAction.SelectSection(MenuView.EFFECTS));
            case OWNED_FILTER -> new State(context.ownedOnly(), context.ownershipAvailable() && (context.view() != MenuView.EFFECTS || !context.ownershipLocked()), new MenuAction.OwnedFilter());
            case QUALITY_FILTER -> new State(context.qualitySelected(), context.view() == MenuView.EFFECTS, new MenuAction.QualityFilter());
            case PREVIOUS -> control(context.previous(), new MenuAction.PreviousPage());
            case NEXT -> control(context.next(), new MenuAction.NextPage());
            case CATEGORY_PREVIOUS -> control(context.categoryPrevious(), new MenuAction.PreviousWeaponTypePage());
            case CATEGORY_NEXT -> control(context.categoryNext(), new MenuAction.NextWeaponTypePage());
            case UNEQUIP, RESET -> control(context.selectedCosmetic(), new MenuAction.Unequip());
            case BACK -> control(true, new MenuAction.Back());
            case CLOSE -> control(true, new MenuAction.Close());
        };
    }

    private static State tab(MenuView view, Context context) {
        return new State(context.view() == view, true, new MenuAction.SelectSection(view));
    }

    private static State control(boolean enabled, MenuAction action) {
        return new State(enabled, enabled, action);
    }
}
