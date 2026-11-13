package gg.fotia.cosmetic.gui.config;

import org.bukkit.configuration.ConfigurationSection;
import java.util.Locale;

/** 管理员逐页选择 UI；不依赖 FutureUI 类，缺少可选插件时仍能加载。 */
public record MenuUiOptions(String engine, Profile standard, Profile compact, boolean compactByDefault) {
    public record Presentation(int cardsPageSize, int gridPageSize, boolean gridByDefault) {
        public int pageSize(boolean grid) { return grid ? gridPageSize : cardsPageSize; }
    }
    public record PreviewSize(int width, int height) {}
    public record Profile(String menu,int pageSize,int categoryPageSize, Presentation presentation, PreviewSize preview) {
        public Profile(String menu, int pageSize, int categoryPageSize) {
            this(menu,pageSize,categoryPageSize,new Presentation(pageSize,pageSize,false),new PreviewSize(96,108));
        }
    }
    public Profile profile(boolean small){return small?compact:standard;}
    public static MenuUiOptions inventory() { return new MenuUiOptions("inventory",new Profile("",4,5),new Profile("",2,2),false); }
    public static MenuUiOptions parse(ConfigurationSection yaml, String fallback) {
        String engine=yaml.getString("ui-engine","inventory").toLowerCase(Locale.ROOT);
        if(!engine.equals("inventory")&&!engine.equals("futureui"))throw new IllegalArgumentException("ui-engine must be inventory or futureui");
        String layout=yaml.getString("futureui.default-layout","compact").toLowerCase(Locale.ROOT);
        if(!layout.equals("standard")&&!layout.equals("compact"))throw new IllegalArgumentException("futureui.default-layout must be standard or compact");
        return new MenuUiOptions(engine,profile(yaml,"futureui.",fallback,12,5,false),profile(yaml,"futureui.compact.",fallback+"_compact",24,3,true),layout.equals("compact"));
    }
    private static Profile profile(ConfigurationSection yaml,String prefix,String fallback,int items,int categories,boolean compact){
        int pageSize=yaml.getInt(prefix+"page-size",items),categorySize=yaml.getInt(prefix+"category-page-size",categories);
        if(pageSize<1||pageSize>36)throw new IllegalArgumentException("futureui.page-size must be 1..36");
        if(categorySize<1||categorySize>9)throw new IllegalArgumentException("futureui.category-page-size must be 1..9");
        int cards=yaml.getInt(prefix+"cards-page-size",compact?6:pageSize);
        int grid=yaml.getInt(prefix+"grid-page-size",compact?pageSize:24);
        if(cards<1||cards>36||grid<1||grid>36)throw new IllegalArgumentException(prefix+"cards/grid-page-size must be 1..36");
        String view=yaml.getString(prefix+"default-view",compact?"grid":"cards").toLowerCase(Locale.ROOT);
        if(!view.equals("cards")&&!view.equals("grid"))throw new IllegalArgumentException(prefix+"default-view must be cards or grid");
        int width=yaml.getInt(prefix+"preview-width",compact?144:192),height=yaml.getInt(prefix+"preview-height",compact?180:189);
        if(width<32||width>192||height<32||height>192)throw new IllegalArgumentException(prefix+"preview dimensions must be 32..192");
        return new Profile(yaml.getString(prefix+"menu",fallback),pageSize,categorySize,
                new Presentation(cards,grid,view.equals("grid")),new PreviewSize(width,height));
    }
}
