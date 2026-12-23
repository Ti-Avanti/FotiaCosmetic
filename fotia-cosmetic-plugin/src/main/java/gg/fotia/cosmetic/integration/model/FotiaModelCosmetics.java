package gg.fotia.cosmetic.integration.model;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.profile.ProfileManager;
import gg.fotia.cosmetic.render.CosmeticSelectionResolver;
import gg.fotia.cosmetic.render.ViewerResolver;
import gg.fotia.fotiamodel.api.FotiaModelApi;
import gg.fotia.fotiamodel.api.ModelInstance;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** 把已有时装选择映射为具名装备实例，保持真实物品栏、拥有数据和可见性规则。 */
public final class FotiaModelCosmetics implements ModelCosmetics {
    private record Key(UUID player,CosmeticSlot slot) {}
    private record Equipped(String cosmetic,UUID world,Map<String,ModelCosmeticSettings.Part> definitions,List<ModelInstance> models) {}
    private final JavaPlugin plugin;
    private final Supplier<ContentSnapshot> content;
    private final ProfileManager profiles;
    private final ViewerResolver viewers;
    private final ExecutorService io=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon(true).name("cosmetic-model-config").factory());
    private final Map<Key,Equipped> equipped=new HashMap<>();
    private final Set<UUID> active = new HashSet<>();
    private final Set<String> warnings=new HashSet<>();
    private final BukkitTask task;
    private ModelCosmeticSettings settings;
    private FotiaModelApi api;
    private volatile boolean closed;
    private int generation,ticks;

    public FotiaModelCosmetics(JavaPlugin plugin,Supplier<ContentSnapshot> content,ProfileManager profiles,ViewerResolver viewers) {
        this.plugin=plugin;this.content=content;this.profiles=profiles;this.viewers=viewers;
        task=Bukkit.getScheduler().runTaskTimer(plugin,this::tick,1,1);reload();
    }
    @Override public void reload() {
        int request=++generation;var root=plugin.getDataFolder().toPath().toAbsolutePath().normalize();
        CompletableFuture.supplyAsync(()->{try{return ModelCosmeticSettings.load(root);}catch(Exception error){throw new java.util.concurrent.CompletionException(error);}},io)
            .whenComplete((loaded,error)->onMain(()->{
                if(request!=generation)return;
                if(error!=null){warn("reload",error.getCause()==null?error.getMessage():error.getCause().getMessage());return;}
                settings=loaded;warnings.clear();clear();
                var provider=Bukkit.getServicesManager().load(FotiaModelApi.class);
                if(loaded.enabled()&&provider!=null)provider.registerModelDirectory(plugin,loaded.directory()).whenComplete((ignored,failure)->onMain(()->{if(failure!=null)warn("resources",failure.getMessage());}));
            }));
    }
    @Override public void refresh(UUID player) {onMain(()->{var owner=Bukkit.getPlayer(player);if(owner==null)remove(player);else reconcile(owner);});}
    private void tick() {
        if(settings==null||ticks++%settings.updateTicks()!=0)return;
        var provider = Bukkit.getServicesManager().load(FotiaModelApi.class);
        if (api != provider) { clear(); api = provider; }
        if (!settings.enabled() || api == null || settings.cosmetics().isEmpty()) return;
        // 初次登录、跨服更新由资料变更通知触发。低频全量校验覆盖换世界、客户端握手和热重载。
        if (lastScan < 0 || ticks - lastScan >= settings.rescanTicks()) {
            lastScan = ticks;
            active.removeIf(id -> {
                if (Bukkit.getPlayer(id) != null) return false;
                removeModels(id);
                return true;
            });
            for (var player : Bukkit.getOnlinePlayers()) reconcile(player);
        } else {
            for (UUID id : List.copyOf(active)) {
                Player player = Bukkit.getPlayer(id);
                if (player == null) remove(id);
                else reconcile(player);
            }
        }
    }
    private int lastScan = -1;
    private void reconcile(Player player) {
        if(settings==null||!settings.enabled()||api==null||!api.isReady(player)||player.isDead()){remove(player.getUniqueId());return;}
        var profile=profiles.onlineSnapshot(player.getUniqueId());if(profile.isEmpty()){remove(player.getUniqueId());return;}
        var current = content.get();
        List<Player> audience = null;
        for(var slot:CosmeticSlot.values()) {
            var key=new Key(player.getUniqueId(),slot);
            var selected=CosmeticSelectionResolver.resolve(profile.get(),slot,current);
            if(current.displayPolicy().mode(current.settings().serverId(),player.getWorld().getName(),slot)!=RenderMode.FOTIAMODEL||selected.isEmpty()){remove(key);continue;}
            String id = gg.fotia.cosmetic.catalog.CosmeticDefinition.appearanceKey(selected.get().id(), profile.get());
            var parts=settings.cosmetics().get(id);
            if(parts==null){remove(key);warn("mapping/"+id,"Missing fotiamodel.yml mapping: "+id);continue;}
            if(parts.values().stream().anyMatch(part->!api.hasModel(part.model()))){remove(key);warn("model/"+id,"Model resources unavailable: "+id);continue;}
            if (audience == null) audience = viewers.resolve(player, current).players();
            var previous=equipped.get(key);
            if(previous==null||!previous.cosmetic().equals(id)||!previous.world().equals(player.getWorld().getUID())||!previous.definitions().equals(parts)||previous.models().stream().anyMatch(ModelInstance::closed)) {
                remove(key);var models=new ArrayList<ModelInstance>();
                try {
                    for(var entry:parts.entrySet()) {
                        var part=entry.getValue();var instance=api.equip(plugin,slot.name()+"/"+entry.getKey(),player,part.anchor(),part.model(),part.transform());models.add(instance);
                        instance.audience(audience);if(!part.animation().isBlank()&&!instance.play(part.animation(),part.loop(),part.speed()))throw new IllegalArgumentException("Unknown model animation: "+part.animation());
                    }
                    previous=new Equipped(id,player.getWorld().getUID(),parts,List.copyOf(models));equipped.put(key,previous);
                }catch(RuntimeException error){models.forEach(ModelInstance::close);warn("spawn/"+id,error.getMessage());continue;}
            }
            else for (var model : previous.models()) model.audience(audience);
        }
        if (audience == null) active.remove(player.getUniqueId());
        else active.add(player.getUniqueId());
    }
    private void onMain(Runnable action){if(closed)return;if(Bukkit.isPrimaryThread())action.run();else Bukkit.getScheduler().runTask(plugin,()->{if(!closed)action.run();});}
    private void warn(String key,String message){if(warnings.add(key))content.get().locales().send(Bukkit.getConsoleSender(),"fotiamodel.error",Map.of("reason",String.valueOf(message)));}
    private void remove(Key key){var previous=equipped.remove(key);if(previous!=null)previous.models().forEach(ModelInstance::close);}
    private void remove(UUID player){ active.remove(player); removeModels(player); }
    private void removeModels(UUID player){equipped.keySet().stream().filter(key->key.player().equals(player)).toList().forEach(this::remove);}
    private void clear(){equipped.values().forEach(value->value.models().forEach(ModelInstance::close));equipped.clear();active.clear();lastScan=-1;}
    @Override public void close(){closed=true;task.cancel();io.shutdownNow();clear();}
}
