package gg.fotia.cosmetic;

import gg.fotia.cosmetic.api.FotiaCosmeticApi;
import gg.fotia.cosmetic.api.FotiaCosmeticApiImpl;
import gg.fotia.cosmetic.api.TemporaryCosmeticService;
import gg.fotia.cosmetic.render.TemporaryHeadCosmetics;
import gg.fotia.cosmetic.config.DefaultResourceInstaller;
import gg.fotia.cosmetic.config.ContentLoader;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.config.PluginSettings;
import gg.fotia.cosmetic.profile.ProfileListener;
import gg.fotia.cosmetic.profile.ProfileManager;
import gg.fotia.cosmetic.profile.ProfileMutationService;
import gg.fotia.cosmetic.gui.CosmeticMenuListener;
import gg.fotia.cosmetic.gui.CosmeticMenuService;
import gg.fotia.cosmetic.integration.craftengine.CraftEngineLifecycleListener;
import gg.fotia.cosmetic.command.CosmeticCommand;
import gg.fotia.cosmetic.render.ActualEquipmentManager;
import gg.fotia.cosmetic.render.ActualEquipmentProtectionListener;
import gg.fotia.cosmetic.render.ActualItemCodec;
import gg.fotia.cosmetic.render.PacketEquipmentAdapter;
import gg.fotia.cosmetic.render.RenderCoordinator;
import gg.fotia.cosmetic.render.RenderEventListener;
import gg.fotia.cosmetic.render.ViewerResolver;
import gg.fotia.cosmetic.weapon.TridentSkinManager;
import gg.fotia.cosmetic.weapon.VirtualProjectileCodec;
import gg.fotia.cosmetic.weapon.WeaponAppearanceApplier;
import gg.fotia.cosmetic.weapon.WeaponItemCodec;
import gg.fotia.cosmetic.weapon.WeaponManager;
import gg.fotia.cosmetic.weapon.WeaponResolver;
import gg.fotia.cosmetic.accessory.AccessoryEventListener;
import gg.fotia.cosmetic.accessory.AccessoryManager;
import gg.fotia.cosmetic.accessory.ActualAccessoryRenderer;
import gg.fotia.cosmetic.accessory.VirtualAccessoryRenderer;
import gg.fotia.cosmetic.storage.JdbcProfileRepository;
import gg.fotia.cosmetic.storage.ProfileRepository;
import gg.fotia.cosmetic.util.MainThreadExecutor;
import gg.fotia.cosmetic.util.PluginKeys;
import gg.fotia.cosmetic.util.RuntimeState;
import org.bukkit.Bukkit;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.command.PluginCommand;

import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class FotiaCosmeticPlugin extends JavaPlugin {
    private AutoCloseable levelRewards;

    private final RuntimeState runtimeState = new RuntimeState();

    private volatile PluginSettings settings;
    private PluginKeys keys;
    private volatile ContentSnapshot content;
    private ProfileRepository repository;
    private ProfileManager profiles;
    private ProfileMutationService mutations;
    private FotiaCosmeticApiImpl api;
    private CosmeticMenuService menus;
    private ActualEquipmentManager actualEquipment;
    private RenderCoordinator renders;
    private AutoCloseable nickChanges;
    private TemporaryHeadCosmetics temporaryHeads;
    private WeaponManager weapons;
    private TridentSkinManager tridents;
    private AccessoryManager accessories;
    private gg.fotia.cosmetic.integration.model.ModelCosmetics modelCosmetics;

    @Override
    public void onEnable() {
        try {
            new DefaultResourceInstaller(this).install();
            settings = PluginSettings.load(this);
            keys = PluginKeys.create(this);
            content = new ContentLoader(this).load(settings);
            gg.fotia.cosmetic.gui.config.FutureUiFilterTemplates.installAsync(this, content.filterMenu().installFutureUiTemplates());
            registerCraftEngineLifecycle();

            MainThreadExecutor mainThread = new MainThreadExecutor(this);
            repository = new JdbcProfileRepository(this, settings.database(), settings.network().dataGroup());
            profiles = new ProfileManager(
                    this,
                    repository,
                    mainThread,
                    () -> content.locales(),
                    settings.profile(),
                    settings.network()
            );
            mutations = new ProfileMutationService(profiles, mainThread, () -> content.catalog(), () -> content.armorTrims());
            profiles.setTrimExpirationListener((id, pattern) -> mutations.trims().revoke(id, pattern, true)
                    .exceptionally(error -> { getLogger().warning("清理到期纹饰失败 " + rootMessage(error)); return null; }));
            profiles.setExpirationListener((playerId, cosmeticId) ->
                    mutations.expire(playerId, cosmeticId).whenComplete((result, throwable) ->
                            mainThread.run(() -> {
                                if (throwable != null) {
                                    getLogger().severe("处理玩家 " + playerId + " 的限时时装到期失败："
                                            + rootMessage(throwable));
                                    return;
                                }
                                if (result.successful()) {
                                    org.bukkit.entity.Player player = Bukkit.getPlayer(playerId);
                                    if (player != null) {
                                        content.locales().send(
                                                player,
                                                "feedback.expired",
                                                Map.of("cosmetic", cosmeticId)
                                        );
                                    }
                                }
                            })
                    )
            );
            api = new FotiaCosmeticApiImpl(() -> content, profiles, mutations);
            if (getServer().getPluginManager().isPluginEnabled("BasicTool")) levelRewards = gg.fotia.cosmetic.integration.LevelRewards.register(api, profiles);
            actualEquipment = new ActualEquipmentManager(new ActualItemCodec(keys));
            ViewerResolver viewerResolver = new ViewerResolver();
            renders = new RenderCoordinator(
                    this,
                    () -> content,
                    profiles,
                    actualEquipment,
                    new PacketEquipmentAdapter((item, viewer) -> content.itemSources().forClient(item, viewer), this),
                    viewerResolver
            );
            renders.start();
            nickChanges = gg.fotia.basictool.bridge.PaperNickBridge.onChange(this, id ->
                    getServer().getScheduler().runTaskLater(this, () -> renders.refresh(id), 2L));
            VirtualProjectileCodec projectileCodec = new VirtualProjectileCodec(keys);
            menus = new CosmeticMenuService(this, () -> content, profiles, mutations);
            api.setMenus(menus);
            weapons = new WeaponManager(
                    new WeaponItemCodec(keys),
                    new WeaponAppearanceApplier(),
                    new WeaponResolver(menus.legendary()::allowsOrdinarySkin),
                    actualEquipment,
                    projectileCodec
            );
            renders.registerContributor(weapons);
            api.setWeaponApplicator((player, item) ->
                    weapons.applyActualSkin(player, profiles.onlineSnapshot(player.getUniqueId()), content, item));
            temporaryHeads = new TemporaryHeadCosmetics(() -> content, renders);
            renders.temporaryHeads(temporaryHeads);
            renders.registerContributor(temporaryHeads);
            getServer().getPluginManager().registerEvents(temporaryHeads, this);
            tridents = new TridentSkinManager(() -> content, profiles, weapons, projectileCodec);
            accessories = new AccessoryManager(
                    this,
                    () -> content,
                    profiles,
                    new ActualAccessoryRenderer(this, keys, viewerResolver),
                    new VirtualAccessoryRenderer(viewerResolver)
            );
            accessories.start();
            if (getServer().getPluginManager().isPluginEnabled("FotiaModel")) {
                modelCosmetics = new gg.fotia.cosmetic.integration.model.FotiaModelCosmetics(this, () -> content, profiles, viewerResolver);
            }
            java.util.function.Consumer<java.util.UUID> fullRefresh = playerId -> {
                renders.refresh(playerId);
                accessories.refresh(playerId);
                if (modelCosmetics != null) modelCosmetics.refresh(playerId);
                if (menus != null) menus.refresh(playerId);
            };
            profiles.setChangeListener(fullRefresh);
            api.setRefresher(fullRefresh);
            getServer().getPluginManager().registerEvents(new ProfileListener(profiles), this);
            getServer().getPluginManager().registerEvents(
                    new CosmeticMenuListener(menus, () -> content.settings().gui().clickCooldownMillis()),
                    this
            );
            getServer().getPluginManager().registerEvents(
                    new ActualEquipmentProtectionListener(actualEquipment, () -> content, this),
                    this
            );
            getServer().getPluginManager().registerEvents(new RenderEventListener(renders), this);
            getServer().getPluginManager().registerEvents(
                    new gg.fotia.cosmetic.render.MovableHeadRepairListener(this, () -> content), this);
            getServer().getPluginManager().registerEvents(tridents, this);
            getServer().getPluginManager().registerEvents(new AccessoryEventListener(this, accessories), this);
            tridents.recoverLoadedProjectiles();
            PluginCommand command = getCommand("fotiacosmetic");
            if (command == null) {
                throw new IllegalStateException("plugin.yml 未注册 fotiacosmetic 命令");
            }
            CosmeticCommand commandHandler = new CosmeticCommand(this, menus);
            command.setExecutor(commandHandler);
            command.setTabCompleter(commandHandler);

            profiles.initialize().whenComplete((ignored, throwable) -> mainThread.run(() -> {
                if (throwable != null) {
                    runtimeState.failed();
                    getLogger().severe("数据库初始化失败：" + rootMessage(throwable));
                    Bukkit.getPluginManager().disablePlugin(this);
                    return;
                }
                Bukkit.getServicesManager().register(
                        FotiaCosmeticApi.class,
                        api,
                        this,
                        ServicePriority.Normal
                );
                runtimeState.readyState();
                Bukkit.getServicesManager().register(TemporaryCosmeticService.class, temporaryHeads, this, ServicePriority.Normal);
                getLogger().info("FotiaCosmetic 已启用，服务器标识：" + settings.serverId()
                        + "，有效时装：" + content.catalog().definitions().size());
            }));
        } catch (Exception exception) {
            runtimeState.failed();
            getLogger().severe("FotiaCosmetic 初始化失败：" + exception.getMessage());
            exception.printStackTrace();
            Bukkit.getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        if (modelCosmetics != null) modelCosmetics.close();
        if (levelRewards != null) try { levelRewards.close(); } catch (Exception error) { getLogger().warning(error.getClass().getSimpleName()); }
        if (menus != null) menus.close();
        if (nickChanges != null) {
            try { nickChanges.close(); } catch (Exception error) { getLogger().warning("取消昵称外观监听失败: " + error.getMessage()); }
            nickChanges = null;
        }
        runtimeState.stopping();
        Bukkit.getServicesManager().unregisterAll(this);
        if (accessories != null) {
            accessories.shutdown();
        }
        if (tridents != null) {
            tridents.shutdown();
        }
        if (renders != null) {
            renders.shutdown();
        }
        if (profiles != null) {
            try {
                profiles.shutdown().get(10L, TimeUnit.SECONDS);
            } catch (Exception exception) {
                getLogger().severe("关闭数据库前未能完成全部资料保存：" + rootMessage(exception));
            }
        } else if (repository != null) {
            repository.close();
        }
    }

    public RuntimeState runtimeState() {
        return runtimeState;
    }

    public PluginSettings settings() {
        return settings;
    }

    public PluginKeys keys() {
        return keys;
    }

    public ContentSnapshot content() {
        return content;
    }

    public ProfileManager profiles() {
        return profiles;
    }

    public ProfileMutationService mutations() {
        return mutations;
    }

    public FotiaCosmeticApiImpl api() {
        return api;
    }

    public CosmeticMenuService menus() {
        return menus;
    }

    public RenderCoordinator renders() {
        return renders;
    }

    public synchronized void reloadRuntimeContent() {
        PluginSettings reloadedSettings = PluginSettings.load(this);
        if (!reloadedSettings.database().equals(settings.database())) {
            throw new IllegalArgumentException("数据库配置已变化，需要重启服务器后生效");
        }
        if (!reloadedSettings.network().equals(settings.network())) {
            throw new IllegalArgumentException("network 数据组或同步配置已变化，需要重启服务器后生效");
        }
        if (!reloadedSettings.profile().equals(settings.profile())) {
            throw new IllegalArgumentException("profile 加载/自动保存/到期检查配置已变化，需要重启服务器后生效");
        }
        ContentSnapshot reloadedContent = new ContentLoader(this).load(reloadedSettings);
        settings = reloadedSettings;
        content = reloadedContent;
        if (modelCosmetics != null) modelCosmetics.reload();
        if (menus != null) menus.resetViews();
        for (org.bukkit.entity.Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder()
                    instanceof gg.fotia.cosmetic.gui.CosmeticMenuHolder) {
                player.closeInventory();
            }
            api.refresh(player.getUniqueId());
        }
    }

    private void registerCraftEngineLifecycle() {
        if (Bukkit.getPluginManager().isPluginEnabled("CraftEngine")) {
            Bukkit.getPluginManager().registerEvents(new CraftEngineLifecycleListener(this), this);
        }
    }

    private String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }
}
