package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.*;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.MenuUiOptions;
import gg.fotia.cosmetic.gui.preview.CosmeticPreviewService;
import gg.fotia.cosmetic.render.CosmeticSelectionResolver;
import gg.fotia.futureui.config.Node;
import gg.fotia.cosmetic.locale.CosmeticFeedback;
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
    static CosmeticMenuData.Listing normalize(FutureUiCosmeticSession session, ContentSnapshot c, PlayerCosmeticSnapshot p) {
        session.state=MenuFilterController.normalize(c, CosmeticMenuData.normalize(c,session.state), c.filterMenu().futureUiPageSize());
        var options=options(c,session.state).profile(session.compact);
        session.categoryPage=CosmeticMenuData.page(session.categoryPage,CosmeticMenuData.categories(c,session.state.view()).size(),options.categoryPageSize());
        var listing = CosmeticMenuData.listing(c, p, session.state);
        session.state=session.state.withPage(CosmeticMenuData.page(session.state.page(),listing.count(),options.presentation().pageSize(session.grid)))
                .withCategoryPage(session.categoryPage);
        return listing;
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
                              Node options, MenuAppearance appearance, CosmeticMenuData.Listing listing) {
        int size=options(c,session.state).profile(session.compact).presentation().pageSize(session.grid);
        if (session.state.setOverview()) return FutureUiSetData.covers(c, player, p, session, size, listing);
        if (session.state.legendaryOverview())
            return legendaryWeapons(c, player, p, session, appearance, options, size);
        String focused = FutureUiCosmeticSelection.focused(c, p, session).map(CosmeticDefinition::id).orElse("");
        return listing.items().stream().skip((long)session.state.page()*size).limit(size).map(definition->{
            boolean owned=SetMenuData.owned(p,definition.id());
            boolean selected=owned && definition.id().equals(equipped(p,definition.target()));
            var row=new LinkedHashMap<String,Object>();
            row.put("id",definition.id());row.put("name",name(c,player,definition));
            row.put("selected",selected);row.put("equipped",selected);row.put("owned",owned);
            row.put("focused", definition.id().equals(focused));
            row.put("weapon-entry",false);row.put("selectable",owned);
            row.put("set-entry",false);row.put("set-member",session.state.setDetail());
            row.put("detail-label",session.state.setDetail() && owned ? SetMenuAppearance.remaining(c,player,p,definition.id()) : Component.empty());
            var status = appearance.ownership(player,owned,selected);
            if (MenuUpgrade.hint(c, p, definition))
                status = status.append(Component.text(" · ")).append(c.locales().component(player, "upgrade.available-lore"));
            row.put("state-label",status);
            row.put("rarity-label",MenuRarity.label(c,player,definition.rarity()));
            row.put("hidden",hidden(c,player,definition.target()));row.put("busy",session.busy);
            boolean advanced = p.upgradedCosmetics().contains(definition.id());
            row.put("advanced", advanced);
            String icons = advanced ? "advanced-icons" : "icons";
            row.put("icon",options.child(icons).text(definition.id(),options.text("icon",session.state.view()==MenuView.MAIN?"golden_helmet":"iron_sword")));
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
                    row.put("rarity-label",Component.empty());
                    row.put("weapon-entry",true);row.put("selectable",true);row.put("owned",false);
                    row.put("selected",false);row.put("equipped",false);row.put("hidden",false);row.put("busy",session.busy);
                    row.put("focused",false);row.put("detail-label",Component.empty());
                    row.put("icon",options.child("icons").text(category.id(),options.text("icon","iron_sword")));
                    row.put("state-label",c.locales().component(appearance.locale(player),"skin-ownership.open",Map.of(),Map.of()));
                    row.put("thumbnail-loading",false);row.put("thumbnail-available",false);
                    return Node.of(row);
                }).toList();
    }
    static Node page(ContentSnapshot c, Player player, PlayerCosmeticSnapshot p, FutureUiCosmeticSession session, int count) {
        var values=new LinkedHashMap<String,Object>();
        values.putAll(FutureUiFilterData.page(c,player,session.state));
        int size=options(c,session.state).profile(session.compact).presentation().pageSize(session.grid);
        values.put("legendary-overview",session.state.legendaryOverview());
        values.put("sets",session.state.sets());values.put("set-overview",session.state.setOverview());values.put("set-detail",session.state.setDetail());
        values.put("set-name",session.state.insideSet() ? c.sets().find(session.state.set().id())
                .map(d -> SetMenuAppearance.name(c,player,d)).orElse(Component.empty()) : c.locales().component(player,"set-menu.category"));
        CosmeticTarget target=session.state.target(c);
        values.put("compact",session.compact);values.put("grid",session.grid);values.put("presentation",session.grid?"grid":"cards");values.put("next-presentation",session.grid?"cards":"grid");values.put("weapon",session.state.view()!=MenuView.MAIN);
        values.put("section",session.state.view().name().toLowerCase(Locale.ROOT));values.put("category",session.state.selectedCategory());
        values.put("count",count);values.put("empty",count==0);values.put("page",session.state.page()+1);
        values.put("pages",CosmeticMenuData.pages(count,size));values.put("previous",session.state.page()>0);
        values.put("next",session.state.page()+1<CosmeticMenuData.pages(count,size));values.put("busy",session.busy);
        int categorySize=options(c,session.state).profile(session.compact).categoryPageSize();
        values.put("category-previous",session.categoryPage>0);
        values.put("category-next",session.categoryPage+1<CosmeticMenuData.pages(CosmeticMenuData.categories(c,session.state.view()).size(),categorySize));
        values.put("previous-visible",SetMenuData.layout(c,session.state).controls().previous().visible(Boolean.TRUE.equals(values.get("previous"))));
        values.put("next-visible",SetMenuData.layout(c,session.state).controls().next().visible(Boolean.TRUE.equals(values.get("next"))));
        values.put("category-previous-visible",c.menu().navigation().previous().visible(Boolean.TRUE.equals(values.get("category-previous"))));
        values.put("category-next-visible",c.menu().navigation().next().visible(Boolean.TRUE.equals(values.get("category-next"))));
        String equippedId=Objects.toString(equipped(p,target),"");
        String selected=session.state.sets() && !SetMenuData.owned(p,equippedId) ? "" : equippedId;
        values.put("hidden",hidden(c,player,target));values.put("selected",selected);values.put("has-selection",!selected.isEmpty());
        values.put("equipped",!selected.isEmpty());values.put("can-unequip",!session.state.filtering() && !selected.isEmpty() && (!session.state.sets() || selected.equals(session.state.set().focused())));
        values.put("name",c.catalog().find(selected).map(d -> CosmeticDefinition.appearance(d, p))
                .map(d->name(c,player,d)).orElse(Component.empty()));
        var focused = FutureUiCosmeticSelection.focused(c, p, session);
        values.put("focused", focused.map(CosmeticDefinition::id).orElse(""));
        values.put("has-focus", focused.isPresent());
        values.put("focus-name", focused.map(d -> name(c, player, d)).orElse(Component.empty()));
        boolean focusOwned = focused.map(d -> SetMenuData.owned(p,d.id())).orElse(false);
        boolean focusEquipped = focused.map(d -> d.id().equals(selected)).orElse(false);
        values.put("focus-owned", focusOwned);
        values.put("focus-equipped", focusEquipped);
        values.put("can-equip", !session.state.filtering() && focusOwned && !focusEquipped && !hidden(c, player, target) && !session.busy);
        values.put("trying-on", !session.focused.isEmpty() && !focusEquipped);
        values.put("ownership", session.state.ownership().name().toLowerCase(Locale.ROOT));
        values.put("ownership-available", !session.state.legendaryOverview());
        values.put("ownership-switchable", !session.state.legendaryOverview());
        values.putAll(MenuFilterText.variables(c, player, session.state));
        var preview=session.preview;
        values.put("preview-loading",session.previewLoading||preview==null);values.put("preview-available",preview!=null&&preview.available());
        values.put("preview-partial",preview!=null&&preview.partial());values.put("preview-fallback",preview!=null&&preview.fallbackSkin());
        if(preview!=null&&preview.image()!=null)values.put("preview",preview.image());
        return Node.of(values);
    }
    static CosmeticPreviewService.Request preview(ContentSnapshot c, Player player, PlayerCosmeticSnapshot p, FutureUiCosmeticSession session, double yaw) {
        var focused = FutureUiCosmeticSelection.focused(c,p,session);
        boolean weapon=focused.map(d -> d.target() instanceof WeaponTarget).orElse(session.state.view()!=MenuView.MAIN);
        var ids=new ArrayList<String>();
        if(weapon) {
            CosmeticTarget target=session.state.target(c);String selected=focused.map(CosmeticDefinition::id).orElseGet(() -> equipped(p,target));
            if(selected!=null&&!hidden(c,player,target))ids.add(selected);
        } else for(CosmeticSlot slot:CosmeticSlot.values()) {
            if(hidden(c,player,new SlotTarget(slot)))continue;
            if (!session.focused.isEmpty() && focused.isPresent() && focused.get().target().equals(new SlotTarget(slot)))
                ids.add(focused.get().id());
            else CosmeticSelectionResolver.resolve(p,slot,c).ifPresent(d->ids.add(d.id()));
        }
        ids.replaceAll(id -> CosmeticDefinition.appearanceKey(id, p));
        var textures=player.getPlayerProfile().getTextures();
        return new CosmeticPreviewService.Request(textures.getSkin()==null?"":textures.getSkin().toExternalForm(),
                textures.getSkinModel()==org.bukkit.profile.PlayerTextures.SkinModel.SLIM,ids,weapon,yaw,
                options(c,session.state).profile(session.compact).preview().width(),options(c,session.state).profile(session.compact).preview().height(),true);
    }
    static List<Node> equipment(ContentSnapshot c, Player player, PlayerCosmeticSnapshot p,
                                FutureUiCosmeticSession session, MenuAppearance appearance) {
        return CosmeticMenuData.categories(c, session.state.view()).stream().filter(category -> category.target()!=null).limit(7).map(category -> {
            String id = Objects.toString(equipped(p, category.target()), "");
            var item = appearance.category(player, category, false);
            var row = new LinkedHashMap<String, Object>();
            row.put("id", id); row.put("category", category.id());
            row.put("advanced", p.upgradedCosmetics().contains(id));
            row.put("name", item.getItemMeta().displayName());
            row.put("selected", category.id().equals(session.state.selectedCategory()));
            row.put("empty", id.isEmpty()); row.put("weapon-entry", false);row.put("detail-label",Component.empty());
            row.put("icon", session.state.view() == MenuView.MAIN ? "golden_helmet" : "iron_sword");
            return Node.of(row);
        }).toList();
    }
    private static Component name(ContentSnapshot c,Player player,CosmeticDefinition definition) {
        return CosmeticFeedback.name(c, c.locales().localeOf(player), definition);
    }
}
