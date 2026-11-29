package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.LegendaryWeaponProvider;
import java.util.Optional;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/** 只保留可注销的增强提供器；基础菜单始终来自本地配置。 */
public final class LegendaryWeaponIntegration {
    private Registration registration;
    public AutoCloseable register(Plugin owner, LegendaryWeaponProvider provider) {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("传奇物品提供器必须在主线程注册");
        var next = new Registration(java.util.Objects.requireNonNull(owner), java.util.Objects.requireNonNull(provider));
        registration = next;
        return () -> { if (registration == next) registration = null; };
    }
    public Optional<ItemStack> icon(Player player, String id) {
        var current = active();
        if (current == null) return Optional.empty();
        try { return current.provider().icon(player, id).map(ItemStack::clone); }
        catch (RuntimeException error) { return Optional.empty(); }
    }
    public boolean canSelect(Player player) {
        var current = active();
        return current == null || current.provider().canSelect(player);
    }
    /** 仅对带自定义物品 ID 且未列入本地目录的武器询问提供器；无提供器时保留物品自身外观。 */
    public boolean allowsOrdinarySkin(Player player, String id) {
        var current = active();
        if (current == null) return false;
        try { return current.provider().icon(player, id).isEmpty(); }
        catch (RuntimeException error) { return false; }
    }
    public void clear() { registration = null; }
    private Registration active() {
        return registration != null && registration.owner().isEnabled() ? registration : null;
    }
    private record Registration(Plugin owner, LegendaryWeaponProvider provider) {}
}
