package gg.fotia.cosmetic.api;

import gg.fotia.cosmetic.api.model.CosmeticOperationResult;
import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.CosmeticView;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.profile.ProfileManager;
import gg.fotia.cosmetic.profile.ProfileMutationService;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class FotiaCosmeticApiImpl implements FotiaCosmeticApi {
    private final Supplier<ContentSnapshot> content;
    private final ProfileManager profiles;
    private final ProfileMutationService mutations;
    private gg.fotia.cosmetic.gui.CosmeticMenuService menus;
    private final gg.fotia.cosmetic.render.MovableHeadItems headItems;
    private final AtomicReference<Consumer<UUID>> refresher = new AtomicReference<>(ignored -> { });
    private java.util.function.BiFunction<org.bukkit.entity.Player, org.bukkit.inventory.ItemStack, org.bukkit.inventory.ItemStack> weaponApplicator = (player, item) -> item.clone();

    public FotiaCosmeticApiImpl(
            Supplier<ContentSnapshot> content,
            ProfileManager profiles,
            ProfileMutationService mutations
    ) {
        this.content = content;
        this.profiles = profiles;
        this.mutations = mutations;
        this.headItems = new gg.fotia.cosmetic.render.MovableHeadItems(content);
    }

    public void setRefresher(Consumer<UUID> refresher) {
        this.refresher.set(refresher == null ? ignored -> { } : refresher);
    }
    public void setMenus(gg.fotia.cosmetic.gui.CosmeticMenuService menus) { this.menus = menus; }
    @Override public AutoCloseable registerMenuProvider(org.bukkit.plugin.Plugin owner, gg.fotia.cosmetic.api.menu.ExternalMenuProvider provider) {
        return menus.external().register(owner, provider);
    }
    @Override public boolean openExternalMenu(org.bukkit.entity.Player player, String provider, String category) {
        return menus.openExternal(player, provider, category);
    }
    @Override public void openLegendaryMenu(org.bukkit.entity.Player player, String itemId) {
        if (!org.bukkit.Bukkit.isPrimaryThread()) throw new IllegalStateException("菜单必须在主线程打开");
        menus.openLegendary(player, itemId);
    }
    @Override public AutoCloseable registerLegendaryWeaponProvider(org.bukkit.plugin.Plugin owner, LegendaryWeaponProvider provider) {
        return menus.legendary().register(owner, provider);
    }
    @Override public Optional<org.bukkit.inventory.ItemStack> createHeadItem(org.bukkit.entity.Player owner, org.bukkit.inventory.ItemStack base, String cosmeticId, boolean followSelection) {
        if (!org.bukkit.Bukkit.isPrimaryThread()) throw new IllegalStateException("头部装备必须在主线程生成");
        return profiles.onlineSnapshot(owner.getUniqueId()).flatMap(profile -> headItems.create(owner, profile, base, cosmeticId, followSelection));
    }
    @Override public org.bukkit.inventory.ItemStack applyHeadAppearance(org.bukkit.inventory.ItemStack base, org.bukkit.inventory.ItemStack appearance, String appearanceKey) {
        if (!org.bukkit.Bukkit.isPrimaryThread()) throw new IllegalStateException("头部装备必须在主线程生成");
        return headItems.visual(base, appearance, appearanceKey);
    }

    @Override
    public Optional<org.bukkit.inventory.ItemStack> createParachuteItem(org.bukkit.entity.Player owner) {
        if (!org.bukkit.Bukkit.isPrimaryThread()) throw new IllegalStateException("降落伞必须在主线程生成");
        var current = content.get();
        var slot = CosmeticSlot.PARACHUTE;
        if (current.displayPolicy().mode(current.settings().serverId(), owner.getWorld().getName(), slot)
                == RenderMode.HIDDEN) return Optional.empty();
        return profiles.onlineSnapshot(owner.getUniqueId()).flatMap(profile -> {
            String id = profile.equippedCosmetics().get(slot);
            if (id == null || !profile.ownedCosmetics().contains(id)
                    || profile.expiresAt(id).filter(expiry -> !expiry.isAfter(Instant.now())).isPresent())
                return Optional.empty();
            return current.catalog().find(id)
                    .map(d -> gg.fotia.cosmetic.catalog.CosmeticDefinition.appearance(d, profile))
                    .filter(definition -> definition.target() instanceof SlotTarget target && target.slot() == slot)
                    .flatMap(definition -> current.itemFactory().build(definition.visualItem(), owner))
                    .filter(item -> !item.getType().isAir());
        });
    }

    public void setWeaponApplicator(java.util.function.BiFunction<org.bukkit.entity.Player, org.bukkit.inventory.ItemStack, org.bukkit.inventory.ItemStack> applicator) {
        this.weaponApplicator = java.util.Objects.requireNonNull(applicator);
    }

    @Override
    public org.bukkit.inventory.ItemStack applyWeaponSkin(org.bukkit.entity.Player owner, org.bukkit.inventory.ItemStack original) {
        if (!org.bukkit.Bukkit.isPrimaryThread()) throw new IllegalStateException("武器外观必须在主线程应用");
        return weaponApplicator.apply(owner, original);
    }

    @Override
    public Collection<CosmeticView> cosmetics() {
        return content.get().catalog().views();
    }

    @Override
    public Optional<CosmeticView> cosmetic(String cosmeticId) {
        return content.get().catalog().find(cosmeticId).map(definition -> definition.view());
    }

    @Override
    public Optional<org.bukkit.inventory.ItemStack> createIcon(String cosmeticId, org.bukkit.entity.Player viewer) {
        if (!org.bukkit.Bukkit.isPrimaryThread()) throw new IllegalStateException("菜单物品必须在主线程生成");
        var snapshot = content.get();
        var profile = viewer == null ? null : profiles.onlineSnapshot(viewer.getUniqueId()).orElse(null);
        return snapshot.catalog().find(cosmeticId)
                .map(d -> gg.fotia.cosmetic.catalog.CosmeticDefinition.appearance(d, profile)).flatMap(definition -> {
            var icon = snapshot.itemFactory().build(definition.icon(), viewer);
            if (icon.isPresent()) return icon;
            if (!(definition.target() instanceof gg.fotia.cosmetic.api.model.WeaponTarget target) || !target.itemScoped()) return Optional.empty();
            var entry = snapshot.legendaryMenu().weapons().get(target.itemId());
            if (entry == null) return Optional.empty();
            var fallback = new gg.fotia.cosmetic.gui.MenuItemFactory(content).build(viewer, entry.icon(), null, java.util.Map.of(), java.util.Map.of());
            String locale = gg.fotia.translator.bridge.PaperTranslatorBridge.locale(viewer, snapshot.settings().defaultLocale());
            fallback.ifPresent(item -> definition.icon().text().name(locale, snapshot.settings().defaultLocale())
                    .ifPresent(name -> item.editMeta(meta -> meta.displayName(snapshot.locales().parse(name)))));
            return fallback;
        });
    }

    @Override
    public Optional<PlayerCosmeticSnapshot> onlineSnapshot(UUID playerId) {
        return profiles.onlineSnapshot(playerId);
    }

    @Override
    public CompletableFuture<PlayerCosmeticSnapshot> loadSnapshot(UUID playerId) {
        return profiles.loadSnapshot(playerId);
    }

    @Override
    public CompletableFuture<CosmeticOperationResult> grant(UUID playerId, String cosmeticId) {
        return mutations.grant(playerId, cosmeticId);
    }

    @Override
    public CompletableFuture<CosmeticOperationResult> grantUntil(
            UUID playerId,
            String cosmeticId,
            Instant expiresAt
    ) {
        return mutations.grantUntil(playerId, cosmeticId, expiresAt);
    }

    @Override
    public CompletableFuture<CosmeticOperationResult> revoke(UUID playerId, String cosmeticId) {
        return mutations.revoke(playerId, cosmeticId);
    }

    @Override
    public CompletableFuture<CosmeticOperationResult> equip(UUID playerId, String cosmeticId) {
        return mutations.equip(playerId, cosmeticId);
    }

    @Override
    public CompletableFuture<CosmeticOperationResult> unequip(UUID playerId, CosmeticSlot slot) {
        return mutations.unequip(playerId, slot);
    }

    @Override
    public CompletableFuture<CosmeticOperationResult> selectWeaponSkin(
            UUID playerId,
            WeaponType weaponType,
            String cosmeticId
    ) {
        return mutations.selectWeaponSkin(playerId, weaponType, cosmeticId);
    }

    @Override
    public CompletableFuture<CosmeticOperationResult> clearWeaponSkin(UUID playerId, WeaponType weaponType) {
        return mutations.clearWeaponSkin(playerId, weaponType);
    }

    @Override
    public CompletableFuture<CosmeticOperationResult> clearWeaponSelection(UUID playerId, gg.fotia.cosmetic.api.model.WeaponTarget target) {
        return mutations.clearWeaponSelection(playerId, target);
    }

    @Override
    public RenderMode renderMode(String serverId, String worldName, CosmeticSlot slot) {
        return content.get().displayPolicy().mode(serverId, worldName, slot);
    }

    @Override
    public RenderMode weaponRenderMode(String serverId, String worldName, WeaponType weaponType) {
        return content.get().displayPolicy().weaponMode(serverId, worldName, weaponType);
    }

    @Override
    public void refresh(UUID playerId) {
        refresher.get().accept(playerId);
    }
}
