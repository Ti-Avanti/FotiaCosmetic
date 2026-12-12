package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.*;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.preview.CosmeticPreviewService;
import gg.fotia.cosmetic.profile.ProfileManager;
import gg.fotia.futureui.api.*;
import gg.fotia.futureui.config.Node;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** FutureUI 提供缩略图选择和当前穿戴展示；装备仍进入原资料变更服务。 */
final class FutureUiCosmeticMenus implements AutoCloseable {
    private static final String TOKEN="fotiacosmetic.session";
    private final Plugin plugin;
    private final CosmeticMenuService menus;
    private final Supplier<ContentSnapshot> content;
    private final ProfileManager profiles;
    private final FutureUIService service;
    private final CosmeticPreviewService previews;
    private final MenuAppearance appearance;
    private final Map<UUID,FutureUiCosmeticSession> sessions=new HashMap<>();
    private final List<AutoCloseable> registrations=new ArrayList<>();
    private boolean closed;
    FutureUiCosmeticMenus(Plugin plugin,CosmeticMenuService menus,Supplier<ContentSnapshot> content,ProfileManager profiles) {
        this.plugin=plugin;this.menus=menus;this.content=content;this.profiles=profiles;
        service=Objects.requireNonNull(Bukkit.getServicesManager().load(FutureUIService.class));
        previews=new CosmeticPreviewService(plugin.getDataFolder().toPath(),plugin.getLogger());
        appearance=new MenuAppearance(content,menus.legendary());
        try {
            registrations.add(service.registerData(plugin,"fotiacosmetic:menu",this::load));
            registrations.add(service.registerAction(plugin,"fotiacosmetic:menu",this::action));
        } catch(RuntimeException error) {close();throw error;}
    }
    boolean ready() {return !closed&&Bukkit.getPluginManager().isPluginEnabled("FutureUI")&&Bukkit.getServicesManager().load(FutureUIService.class)==service;}
    boolean open(Player player,MenuState state,boolean focusCategory) {
        var options=FutureUiCosmeticData.options(content.get(),state);boolean compact=MenuLayoutPreference.compact(player,options);
        String id=options.profile(compact).menu();
        if(!ready()||!service.canRender(player,id))return false;
        FutureUiCosmeticSession active=sessions.get(player.getUniqueId());
        if(active!=null&&active.menu.equals(id)&&service.isOpen(player,id,Map.of(TOKEN,active.token))) {
            // 一级分类和返回仍在同一衣橱内；保留原生画布、预览缓存和展示方式。
            active.state=state;active.focused="";
            active.categoryPage=focusCategory?FutureUiCosmeticData.selectedCategoryPage(content.get(),state,compact):state.weaponTypePage();
            service.refresh(player);
            return true;
        }
        player.closeInventory();FutureUiCosmeticSession session=new FutureUiCosmeticSession(state,id,compact);sessions.put(player.getUniqueId(),session);
        session.grid=options.profile(compact).presentation().gridByDefault();
        session.categoryPage=focusCategory?FutureUiCosmeticData.selectedCategoryPage(content.get(),state,compact):state.weaponTypePage();
        if(!service.open(player,id,Map.of(TOKEN,session.token))&&!service.isOpen(player,id,Map.of(TOKEN,session.token)))sessions.remove(player.getUniqueId(),session);
        // 权限、条件或打开事件拒绝时不能以箱子回退绕过检查。
        return true;
    }
    void quit(UUID id) {sessions.remove(id);}
    void close(Player player) {
        FutureUiCosmeticSession session=sessions.remove(player.getUniqueId());
        if(session!=null&&ready()&&service.isOpen(player,session.menu,Map.of(TOKEN,session.token)))service.close(player);
    }
    private FutureUiCosmeticSession current(MenuContext context) {
        FutureUiCosmeticSession session=sessions.get(context.player().getUniqueId());
        return ready()&&session!=null&&session.token.equals(Objects.toString(context.variables().get(TOKEN),""))?session:null;
    }
    private CompletableFuture<List<Node>> load(MenuContext context,Node options) {
        FutureUiCosmeticSession session=current(context);Player player=context.player();
        var profile=profiles.onlineSnapshot(player.getUniqueId());
        if(session==null||profile.isEmpty()||!player.hasPermission("fotiacosmetic.use"))return CompletableFuture.completedFuture(List.of());
        ContentSnapshot c=content.get();
        session.lastProfile=profile.get();
        var listing = FutureUiCosmeticData.normalize(session, c, profile.get());
        session.nextSetExpiration=SetMenuData.nextExpiration(profile.get(),System.currentTimeMillis());
        String view=options.text("view","page");
        List<Node> rows=switch(view) {
            case "filter-ownership" -> FutureUiFilterData.ownership(c,player,session.state);
            case "filter-rarities" -> FutureUiFilterData.rarities(c,player,session.state);
            case "categories" -> FutureUiCosmeticData.categories(c,player,session,appearance);
            case "entries" -> FutureUiCosmeticData.entries(c,player,profile.get(),session,options,appearance,listing).stream().map(row->thumbnail(player,session,row,options)).toList();
            case "equipment" -> FutureUiCosmeticData.equipment(c,player,profile.get(),session,appearance).stream()
                    .map(row -> thumbnail(player,session,row,options)).toList();
            default -> {
                double yaw=-25;try{yaw=Double.parseDouble(Objects.toString(context.variables().get("wardrobe.yaw"),"-25"));}catch(NumberFormatException ignored){}
                if(!Double.isFinite(yaw))yaw=-25;
                prepare(player,session,FutureUiCosmeticData.preview(c,player,profile.get(),session,yaw%360));
                yield List.of(FutureUiCosmeticData.page(c,player,profile.get(),session,listing.count()));
            }
        };
        return CompletableFuture.completedFuture(rows);
    }
    private Node thumbnail(Player player,FutureUiCosmeticSession session,Node row,Node options){
        if (row.bool("weapon-entry",false) || row.bool("set-entry",false)) return row;
        String id=row.text("id","");var result=session.thumbnails.get(id);
        if(!id.isEmpty()&&result==null&&session.pendingThumbnails.add(id)){
            var request=new CosmeticPreviewService.Request("",false,List.of(id),true,options.number("thumbnail-yaw",-25),72,72);
            var future=previews.request(request);
            if(future.isDone()){result=future.join();session.thumbnail(id,result);session.pendingThumbnails.remove(id);}
            else future.whenComplete((image,error)->{
                if(closed||!plugin.isEnabled())return;
                Bukkit.getScheduler().runTask(plugin,()->{
                    if(!ready()||sessions.get(player.getUniqueId())!=session)return;
                    session.pendingThumbnails.remove(id);session.thumbnail(id,error==null?image:new CosmeticPreviewService.Result(null,false,true,true));
                    refreshPreview(player,session);
                });
            });
        }
        var values=new LinkedHashMap<String,Object>(row.values());values.put("thumbnail-loading",!id.isEmpty()&&result==null);values.put("thumbnail-available",result!=null&&result.available());
        if(result!=null&&result.image()!=null&&result.available())values.put("thumbnail",result.image());return Node.of(values);
    }
    private void prepare(Player player,FutureUiCosmeticSession session,CosmeticPreviewService.Request request) {
        if(request.equals(session.requestedPreview))return;
        session.requestedPreview=request;session.previewLoading=true;
        var future=previews.request(request);
        if(future.isDone()){session.preview=future.join();session.previewLoading=false;return;}
        future.whenComplete((result,error)->{
            if(closed||!plugin.isEnabled())return;
            Bukkit.getScheduler().runTask(plugin,()->{
                if(!ready()||sessions.get(player.getUniqueId())!=session||!request.equals(session.requestedPreview))return;
                session.preview=error==null?result:new CosmeticPreviewService.Result(null,false,true,true);
                session.previewLoading=false;
                refreshPreview(player,session);
            });
        });
    }
    private void refreshPreview(Player player,FutureUiCosmeticSession session) {
        // 一页多个缩略图通常在同一 tick 完成；合并重绘，避免反复生成整张画布并淘汰点击令牌。
        if(session.refreshQueued)return;
        session.refreshQueued=true;
        Bukkit.getScheduler().runTaskLater(plugin,()->{
            session.refreshQueued=false;
            if(!closed&&ready()&&sessions.get(player.getUniqueId())==session&&player.isOnline()
                    &&service.isOpen(player,session.menu,Map.of(TOKEN,session.token)))service.refresh(player);
        },2L);
    }
    private CompletableFuture<ActionResult> action(MenuContext context,Node options) {
        FutureUiCosmeticSession session=current(context);Player player=context.player();String op=options.text("operation","");
        if(op.equals("closed")){if(session!=null)sessions.remove(player.getUniqueId(),session);return ok();}
        if(session==null)return fail();
        if(op.equals("opened"))return ok();
        if(!player.hasPermission("fotiacosmetic.use")||!profiles.ready()||session.busy)return fail();
        long now=System.currentTimeMillis();if(now-session.lastClick<content.get().settings().gui().clickCooldownMillis())return fail();session.lastClick=now;
        ContentSnapshot c=content.get();var profile=profiles.onlineSnapshot(player.getUniqueId());if(profile.isEmpty())return fail();
        FutureUiCosmeticData.normalize(session,c,profile.get());
        String id=argument(context,options,"id");
        if (op.startsWith("filter-") || op.equals("ownership")) {
            var next = MenuFilterController.change(c, session.state, op.equals("ownership") ? "open" : op.substring(7), id, c.filterMenu().futureUiPageSize());
            if (next.isEmpty()) return fail();
            session.state = next.get();
            if (op.equals("filter-apply")) session.focused = "";
            return ok();
        }
        if (session.state.filtering() && !op.equals("back")) return fail();
        switch(op) {
            case "back" -> { menus.back(player,session.state); return ok(); }
            case "layout" -> {
                if(!Set.of("standard","compact").contains(id))return fail();
                MenuLayoutPreference.set(player,id.equals("compact"));menus.openFocused(player,session.state.withPage(0));return ok();
            }
            case "presentation" -> {
                if(!Set.of("cards","grid").contains(id))return fail();
                session.grid=id.equals("grid");
                session.state=session.state.withPage(0);
            }
            case "view" -> {
                MenuView view;try{view=MenuView.valueOf(id.toUpperCase(Locale.ROOT));}catch(IllegalArgumentException invalid){return fail();}
                menus.openSection(player,session.state,view);return ok();
            }
            case "category","weapon","legendary" -> {
                if(CosmeticMenuData.categories(c,session.state.view()).stream().noneMatch(entry->entry.id().equals(id)))return fail();
                session.state=CosmeticMenuData.select(session.state,id);
                session.focused="";
            }
            case "reset-preview" -> { session.focused=""; if(session.state.setDetail()) session.state=session.state.withSetFocus(""); }
            case "preview" -> {
                if(session.state.setOverview()) {
                    if(SetMenuData.covers(c,profile.get(),session.state).stream().noneMatch(d -> d.id().equals(id))) return fail();
                    session.state=session.state.withSet(id);session.focused="";
                    return ok();
                }
                if (session.state.legendaryOverview()) {
                    if (!c.legendaryMenu().weapons().containsKey(id)) return fail();
                    session.state=session.state.withLegendary(id);
                    session.categoryPage=FutureUiCosmeticData.selectedCategoryPage(c,session.state,session.compact);
                    session.focused="";
                } else {
                    if (!FutureUiCosmeticSelection.preview(c,profile.get(),session,id)) return fail();
                    if(session.state.setDetail() && SetMenuData.owned(profile.get(),id)) return apply(player,session,id,false);
                }
            }
            case "previous" -> session.state=session.state.withPage(session.state.page()-1);
            case "next" -> session.state=session.state.withPage(session.state.page()+1);
            case "categories-previous" -> session.categoryPage--;
            case "categories-next" -> session.categoryPage++;
            case "select","equip","unequip" -> {
                if(op.equals("select") && session.state.setOverview()) {
                    if(SetMenuData.covers(c,profile.get(),session.state).stream().noneMatch(d -> d.id().equals(id))) return fail();
                    session.state=session.state.withSet(id);session.focused="";return ok();
                }
                if (op.equals("select") && session.state.legendaryOverview()) {
                    if (!c.legendaryMenu().weapons().containsKey(id)) return fail();
                    session.state=session.state.withLegendary(id);
                    session.categoryPage=FutureUiCosmeticData.selectedCategoryPage(c,session.state,session.compact);
                    return ok();
                }
                if(FutureUiCosmeticData.hidden(c,player,session.state.target(c)))return CompletableFuture.completedFuture(ActionResult.fail("integrations.fotiacosmetic.hidden"));
                boolean remove=op.equals("unequip");
                if(!remove&&FutureUiCosmeticData.owned(c,profile.get(),session.state).stream().noneMatch(d->d.id().equals(id)))return fail();
                if(!remove && session.state.setDetail()) session.state=session.state.withSetFocus(id);
                return apply(player,session,id,remove);
            }
            default -> {return fail();}
        }
        return ok();
    }
    private CompletableFuture<ActionResult> apply(Player player, FutureUiCosmeticSession session, String id, boolean remove) {
                session.busy=true;var response=new CompletableFuture<ActionResult>();
                menus.futureApply(player,session.state,id,remove).whenComplete((result,error)->{
                    if(closed||!plugin.isEnabled()){response.complete(ActionResult.fail("messages.requirement-failed"));return;}
                    Bukkit.getScheduler().runTask(plugin,()->{
                        session.busy=false;
                        if(error!=null){response.complete(ActionResult.fail("integrations.fotiacosmetic.operation-failed"));return;}
                        if(player.isOnline()&&sessions.get(player.getUniqueId())==session)menus.sendResult(player,result,!remove,session.state);
                        response.complete(result.successful()||result.status()==OperationStatus.ALREADY_SELECTED?ActionResult.ok():ActionResult.fail("integrations.fotiacosmetic.operation-failed"));
                    });
                });
                return response;
    }
    void refreshSets() {
        if(!ready()) return;
        for(var entry : List.copyOf(sessions.entrySet())) {
            var session=entry.getValue();
            if(session.state.filtering() || session.busy) continue;
            var profile=profiles.onlineSnapshot(entry.getKey());
            Player player=Bukkit.getPlayer(entry.getKey());
            if(player!=null && profile.isPresent() && (!profile.get().equals(session.lastProfile) || System.currentTimeMillis()>=session.nextSetExpiration)
                    && service.isOpen(player,session.menu,Map.of(TOKEN,session.token))) service.refresh(player);
        }
    }
    private String argument(MenuContext context,Node node,String key) {
        String value=node.text(key,"");
        return value.startsWith("{")&&value.endsWith("}")?Objects.toString(context.variables().get(value.substring(1,value.length()-1)),""):value;
    }
    private static CompletableFuture<ActionResult> ok(){return CompletableFuture.completedFuture(ActionResult.ok());}
    private static CompletableFuture<ActionResult> fail(){return CompletableFuture.completedFuture(ActionResult.fail("messages.requirement-failed"));}
    @Override public void close() {
        if(closed)return;
        for(UUID id:List.copyOf(sessions.keySet())){Player player=Bukkit.getPlayer(id);if(player!=null)close(player);}
        closed=true;sessions.clear();previews.close();
        for(AutoCloseable registration:registrations)try{registration.close();}catch(Exception ignored){}registrations.clear();
    }
}
