package gg.fotia.cosmetic.gui.config;

import org.bukkit.configuration.ConfigurationSection;
import java.util.Locale;

/** 管理员逐页选择 UI；不依赖 FutureUI 类，缺少可选插件时仍能加载。 */
public record MenuUiOptions(String engine, Profile standard, Profile compact, boolean compactByDefault) {
    public record Profile(String menu,int pageSize,int categoryPageSize) {}
    public Profile profile(boolean small){return small?compact:standard;}
    public static MenuUiOptions inventory() { return new MenuUiOptions("inventory",new Profile("",4,5),new Profile("",2,2),false); }
    public static MenuUiOptions parse(ConfigurationSection yaml, String fallback) {
        String engine=yaml.getString("ui-engine","inventory").toLowerCase(Locale.ROOT);
        if(!engine.equals("inventory")&&!engine.equals("futureui"))throw new IllegalArgumentException("ui-engine must be inventory or futureui");
        String layout=yaml.getString("futureui.default-layout","compact").toLowerCase(Locale.ROOT);
        if(!layout.equals("standard")&&!layout.equals("compact"))throw new IllegalArgumentException("futureui.default-layout must be standard or compact");
        return new MenuUiOptions(engine,profile(yaml,"futureui.",fallback,4,5),profile(yaml,"futureui.compact.",fallback+"_compact",2,2),layout.equals("compact"));
    }
    private static Profile profile(ConfigurationSection yaml,String prefix,String fallback,int items,int categories){
        int pageSize=yaml.getInt(prefix+"page-size",items),categorySize=yaml.getInt(prefix+"category-page-size",categories);
        if(pageSize<1||pageSize>12)throw new IllegalArgumentException("futureui.page-size must be 1..12");
        if(categorySize<1||categorySize>9)throw new IllegalArgumentException("futureui.category-page-size must be 1..9");
        return new Profile(yaml.getString(prefix+"menu",fallback),pageSize,categorySize);
    }
}
