package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.*;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.MenuUiOptions;
import gg.fotia.cosmetic.gui.preview.CosmeticPreviewService;
import gg.fotia.cosmetic.render.CosmeticSelectionResolver;
import gg.fotia.futureui.config.Node;
import gg.fotia.translator.bridge.PaperTranslatorBridge;
import java.util.*;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/** 两种显示引擎共享菜单目录，FutureUI 仅转换展示数据。 */
final class FutureUiCosmeticData {
    private FutureUiCosmeticData() {}
    static MenuUiOptions options(ContentSnapshot c, MenuState state) { return c.menu().ui(); }
    static int selectedCategoryPage(ContentSnapshot c, MenuState state, boolean compact) {
        var categories = CosmeticMenuData.categories(c, state.view());
        for (int i=0;i<categories.size();i++) if(categories.get(i).id().equals(state.selectedCategory()))
            return i/options(c,state).profile(compact).categoryPageSize();
        return 0;
    }
    static List<CosmeticDefinition> owned(ContentSnapshot c, PlayerCosmeticSnapshot p, MenuState state) {
        return CosmeticMenuData.entries(c,p,state);
    }
    static String equipped(PlayerCosmeticSnapshot p, CosmeticTarget target) { return CosmeticMenuData.selected(p,target); }
    static boolean hidden(ContentSnapshot c, Player player, CosmeticTarget target) { return CosmeticMenuData.hidden(c,player,target); }
    static void normalize(FutureUiCosmeticSession session, ContentSnapshot c, PlayerCosmeticSnapshot p) {
        session.state=CosmeticMenuData.normalize(c,session.state);
        var options=options(c,session.state).profile(session.compact);
        session.categoryPage=CosmeticMenuData.page(session.categoryPage,CosmeticMenuData.categories(c,session.state.view()).size(),options.categoryPageSize());
        session.state=session.state.withPage(CosmeticMenuData.page(session.state.page(),CosmeticMenuData.entryCount(c,p,session.state),options.pageSize()))
                .withCategoryPage(session.categoryPage);
    }
    static List<Node> categories(ContentSnapshot c, Player player, FutureUiCosmeticSession session, MenuAppearance appearance) {
        int size=options(c,session.state).profile(session.compact).categoryPageSize();
        return CosmeticMenuData.categories(c,session.state.view()).stream().skip((long)session.categoryPage*size).limit(size).map(category->{
            var item=appearance.category(player,category,category.id().equals(session.state.selectedCategory()));
            Component name=item.getItemMeta().displayName();
            return Node.of(Map.of("id",category.id(),"name",name==null?Component.text(category.id()):name,
                    "selected",category.id().equals(session.state.selectedCategory()),"weapon",session.state.view()!=MenuView.MAIN));
        }).toList();
    }
    static List<Node> entries(ContentSnapshot c, Player player, PlayerCosmeticSnapshot p, FutureUiCosmeticSession session,
                              Node options, MenuAppearance appearance) {
        int size=options(c,session.state).profile(session.compact).pageSize();
        if (session.state.legendaryOverview())
            return legendaryWeapons(c, player, p, session, appearance, options, size);
        return owned(c,p,session.state).stream().skip((long)session.state.page()*size).limit(size).map(definition->{
            boolean selected=definition.id().equals(equipped(p,definition.target()));
            boolean owned=p.ownedCosmetics().contains(definition.id());
            var row=new LinkedHashMap<String,Object>();
            row.put("id",definition.id());row.put("name",name(c,player,definition));
            row.put("selected",selected);row.put("equipped",selected);row.put("owned",owned);
            row.put("weapon-entry",false);row.put("selectable",owned);
            row.put("state-label",appearance.ownership(player,owned,selected));
            row.put("hidden",hidden(c,player,definition.target()));row.put("busy",session.busy);
            row.put("icon",options.child("icons").text(definition.id(),options.text("icon",session.state.view()==MenuView.MAIN?"golden_helmet":"iron_sword")));
            return Node.of(row);
        }).toList();
    }

    private static List<Node> legendaryWeapons(ContentSnapshot c, Player player, PlayerCosmeticSnapshot profile,
                                               FutureUiCosmeticSession session, MenuAppearance appearance, Node options, int size) {
        return CosmeticMenuData.categories(c,MenuView.LEGENDARY).stream()
                .skip((long)session.state.page()*size).limit(size).map(category -> {
                    var item=appearance.legendaryWeapon(player,category,profile);
                    var row=new LinkedHashMap<String,Object>();
                    row.put("id",category.id());row.put("name",item.getItemMeta().displayName());
                    row.put("weapon-entry",true);row.put("selectable",true);row.put("owned",false);
                    row.put("selected",false);row.put("equipped",false);row.put("hidden",false);row.put("busy",session.busy);
                    row.put("icon",options.child("icons").text(category.id(),options.text("icon","iron_sword")));
                    row.put("state-label",c.locales().component(appearance.locale(player),"skin-ownership.open",Map.of(),Map.of()));
                    row.put("thumbnail-loading",false);row.put("thumbnail-available",false);
                    return Node.of(row);
                }).toList();
    }
    static Node page(ContentSnapshot c, Player player, PlayerCosmeticSnapshot p, FutureUiCosmeticSession session) {
        var values=new LinkedHashMap<String,Object>();
        int count=CosmeticMenuData.entryCount(c,p,session.state),size=options(c,session.state).profile(session.compact).pageSize();
        values.put("legendary-overview",session.state.legendaryOverview());
        CosmeticTarget target=session.state.target(c);
        values.put("compact",session.compact);values.put("weapon",session.state.view()!=MenuView.MAIN);
        values.put("section",session.state.view().name().toLowerCase(Locale.ROOT));values.put("category",session.state.selectedCategory());
        values.put("count",count);values.put("empty",count==0);values.put("page",session.state.page()+1);
        values.put("pages",CosmeticMenuData.pages(count,size));values.put("previous",session.state.page()>0);
        values.put("next",session.state.page()+1<CosmeticMenuData.pages(count,size));values.put("busy",session.busy);
        int categorySize=options(c,session.state).profile(session.compact).categoryPageSize();
        values.put("category-previous",session.categoryPage>0);
        values.put("category-next",session.categoryPage+1<CosmeticMenuData.pages(CosmeticMenuData.categories(c,session.state.view()).size(),categorySize));
        values.put("previous-visible",c.menu().controls().previous().visible(Boolean.TRUE.equals(values.get("previous"))));
        values.put("next-visible",c.menu().controls().next().visible(Boolean.TRUE.equals(values.get("next"))));
        values.put("category-previous-visible",c.menu().navigation().previous().visible(Boolean.TRUE.equals(values.get("category-previous"))));
        values.put("category-next-visible",c.menu().navigation().next().visible(Boolean.TRUE.equals(values.get("category-next"))));
        String selected=Objects.toString(equipped(p,target),"");
        values.put("hidden",hidden(c,player,target));values.put("selected",selected);values.put("has-selection",!selected.isEmpty());
        values.put("equipped",!selected.isEmpty());values.put("can-unequip",!selected.isEmpty());
        values.put("name",c.catalog().find(selected).map(d->name(c,player,d)).orElse(Component.empty()));
        var preview=session.preview;
        values.put("preview-loading",session.previewLoading||preview==null);values.put("preview-available",preview!=null&&preview.available());
        values.put("preview-partial",preview!=null&&preview.partial());values.put("preview-fallback",preview!=null&&preview.fallbackSkin());
        if(preview!=null&&preview.image()!=null)values.put("preview",preview.image());
        return Node.of(values);
    }
    static CosmeticPreviewService.Request preview(ContentSnapshot c, Player player, PlayerCosmeticSnapshot p, FutureUiCosmeticSession session, double yaw) {
        boolean weapon=session.state.view()!=MenuView.MAIN;var ids=new ArrayList<String>();
        if(weapon) {
            CosmeticTarget target=session.state.target(c);String selected=equipped(p,target);
            if(selected!=null&&!hidden(c,player,target))ids.add(selected);
        } else for(CosmeticSlot slot:CosmeticSlot.values()) {
            if(hidden(c,player,new SlotTarget(slot)))continue;
            CosmeticSelectionResolver.resolve(p,slot,c).ifPresent(d->ids.add(d.id()));
        }
        var textures=player.getPlayerProfile().getTextures();
        return new CosmeticPreviewService.Request(textures.getSkin()==null?"":textures.getSkin().toExternalForm(),
                textures.getSkinModel()==org.bukkit.profile.PlayerTextures.SkinModel.SLIM,ids,weapon,yaw);
    }
    private static Component name(ContentSnapshot c,Player player,CosmeticDefinition definition) {
        return definition.icon().text().name(PaperTranslatorBridge.locale(player,c.settings().defaultLocale()),c.settings().defaultLocale())
                .map(c.locales()::parse).orElse(Component.text(definition.id()));
    }
}
