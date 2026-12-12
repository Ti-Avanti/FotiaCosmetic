package gg.fotia.cosmetic.gui.config;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;

/** 将旧角色按钮和新按钮实例统一编译为只读布局。 */
final class MenuButtonConfigLoader {
    private final MenuTemplateParser templates;

    MenuButtonConfigLoader(MenuTemplateParser templates) { this.templates = templates; }

    List<MenuButtonDefinition> load(ConfigurationSection root, MenuLayout layout, Map<String, Character> roles) {
        var definitions = new ArrayList<MenuButtonDefinition>();
        boolean splitSpawnTab = ExternalMenuConfig.splitSpawnTab(root.getConfigurationSection("external-menu"));
        var symbols = new HashSet<>(roles.values());
        for (MenuButtonAction action : MenuButtonAction.values()) {
            if (action == MenuButtonAction.SPAWN_MENU && !splitSpawnTab) continue;
            Character symbol = roles.get(action.key());
            if (symbol != null) definitions.add(button(root, layout, symbol, action, null));
        }
        ConfigurationSection buttons = section(root, "buttons", false);
        if (buttons != null) for (String key : buttons.getKeys(false)) {
            String path = "buttons." + key;
            if (key.length() != 1 || Character.isWhitespace(key.charAt(0)) || Character.isSurrogate(key.charAt(0)))
                throw new IllegalArgumentException(path + " 必须使用一个非空白字符作为按钮标记");
            char symbol = key.charAt(0);
            if (!symbols.add(symbol)) throw new IllegalArgumentException(path + " 与 roles 中的字符冲突");
            ConfigurationSection override = section(buttons, key, true);
            MenuButtonAction action = MenuButtonAction.parse(override.getString("action"), path + ".action");
            if (action == MenuButtonAction.SPAWN_MENU && !splitSpawnTab) continue;
            validate(override, action);
            definitions.add(button(root, layout, symbol, action, override));
        }
        for (String row : root.getStringList("layout")) for (char symbol : row.toCharArray())
            if (!symbols.contains(symbol)) throw new IllegalArgumentException("layout 使用了未定义的角色或按钮字符：" + symbol);

        var required = EnumSet.of(MenuButtonAction.MAIN_MENU, MenuButtonAction.WEAPON_MENU,
                MenuButtonAction.LEGENDARY_MENU, MenuButtonAction.PREVIOUS, MenuButtonAction.NEXT,
                MenuButtonAction.CATEGORY_PREVIOUS, MenuButtonAction.CATEGORY_NEXT, MenuButtonAction.UNEQUIP);
        for (MenuButtonDefinition definition : definitions) if (!definition.slots().isEmpty()) {
            required.remove(definition.action());
            if (definition.action() == MenuButtonAction.RESET) required.remove(MenuButtonAction.UNEQUIP);
        }
        if (!required.isEmpty()) throw new IllegalArgumentException("layout 缺少功能按钮："
                + required.stream().map(MenuButtonAction::key).toList());
        return definitions.stream().filter(definition -> !definition.slots().isEmpty()).toList();
    }

    private MenuButtonDefinition button(ConfigurationSection root, MenuLayout layout, char symbol,
                                        MenuButtonAction action, ConfigurationSection override) {
        String path = override == null ? "roles." + action.key() : override.getCurrentPath();
        var main = appearance(root, action, override, path, action.key());
        var weapons = action == MenuButtonAction.UNEQUIP ? appearance(root, action, override, path, "reset") : main;
        var effects = (action == MenuButtonAction.UNEQUIP || action == MenuButtonAction.RESET) && root.isConfigurationSection("controls.effects-unequip")
                ? appearance(root, action, override, path, "effects-unequip") : main;
        return new MenuButtonDefinition(symbol, layout.slots(symbol), action, main, weapons, effects);
    }

    private MenuButtonDefinition.Appearance appearance(ConfigurationSection root, MenuButtonAction action,
                                                       ConfigurationSection override, String path, String key) {
        boolean tab = action.kind() == MenuButtonAction.Kind.TAB;
        boolean plain = action.kind() == MenuButtonAction.Kind.BUTTON;
        ConfigurationSection defaults = section(root, tab ? key : "controls." + key, true);
        String active = tab ? "selected" : "enabled", inactive = tab ? "unselected" : "disabled";
        var baseItem = section(defaults, "item", false);
        var item = override == null ? null : section(override, "item", false);
        MenuItemTemplate on = templates.layered(path + "." + (plain ? "item" : active), tab ? true : null,
                baseItem, plain ? null : section(defaults, active, false), item,
                override == null || plain ? null : section(override, active, false));
        MenuItemTemplate off = plain ? on : templates.layered(path + "." + inactive, tab ? false : null,
                baseItem, section(defaults, inactive, false), item,
                override == null ? null : section(override, inactive, false));
        boolean hide = override != null && override.contains("hide-when-disabled")
                ? override.getBoolean("hide-when-disabled") : defaults.getBoolean("hide-when-disabled", false);
        return new MenuButtonDefinition.Appearance(on, off, hide);
    }

    private void validate(ConfigurationSection button, MenuButtonAction action) {
        var allowed = new HashSet<>(Set.of("action", "item"));
        switch (action.kind()) {
            case TAB -> allowed.addAll(Set.of("selected", "unselected"));
            case CONTROL -> allowed.addAll(Set.of("enabled", "disabled", "hide-when-disabled"));
            case BUTTON -> { }
        }
        for (String key : button.getKeys(false)) if (!allowed.contains(key))
            throw new IllegalArgumentException(button.getCurrentPath() + "." + key + " 不适用于 " + action.key());
        if (button.contains("hide-when-disabled") && !button.isBoolean("hide-when-disabled"))
            throw new IllegalArgumentException(button.getCurrentPath() + ".hide-when-disabled 必须为 true 或 false");
    }

    private ConfigurationSection section(ConfigurationSection root, String key, boolean required) {
        var section = root.getConfigurationSection(key);
        if (section == null && (required || root.contains(key)))
            throw new IllegalArgumentException((root.getCurrentPath().isEmpty() ? "" : root.getCurrentPath() + ".") + key + " 必须是对象节点");
        return section;
    }
}
