package gg.fotia.cosmetic.weapon;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.profile.ProfileManager;
import org.bukkit.Server;
import org.bukkit.Warning;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPluginLoader;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SuppressWarnings({"deprecation", "removal"})
class TridentSkinManagerEventOrderTest {
    @Test
    void exposesVirtualSkinBeforeHighestPriorityProjectileConsumers() throws Exception {
        Plugin plugin = enabledPlugin();
        JavaPluginLoader loader = listenerLoader();

        UUID playerId = UUID.randomUUID();
        Player shooter = mock(Player.class);
        when(shooter.getUniqueId()).thenReturn(playerId);

        ItemStack original = mock(ItemStack.class);
        ItemStack appearance = mock(ItemStack.class);
        ItemStack projectileAppearance = mock(ItemStack.class);
        ItemStack visualProjectile = mock(ItemStack.class);
        when(original.clone()).thenReturn(original);
        when(appearance.clone()).thenReturn(appearance);
        when(projectileAppearance.clone()).thenReturn(projectileAppearance);
        AtomicReference<ItemStack> projectileItem = new AtomicReference<>(original);

        Trident trident = mock(Trident.class);
        when(trident.getShooter()).thenReturn(shooter);
        when(trident.getItem()).thenAnswer(ignored -> projectileItem.get());
        when(trident.getUniqueId()).thenReturn(UUID.randomUUID());
        doAnswer(invocation -> {
            projectileItem.set(invocation.getArgument(0));
            return null;
        }).when(trident).setItem(any(ItemStack.class));

        PlayerCosmeticSnapshot profile = mock(PlayerCosmeticSnapshot.class);
        ProfileManager profiles = mock(ProfileManager.class);
        when(profiles.onlineSnapshot(playerId)).thenReturn(Optional.of(profile));

        ContentSnapshot content = mock(ContentSnapshot.class);
        CosmeticDefinition definition = mock(CosmeticDefinition.class);
        WeaponManager weapons = mock(WeaponManager.class);
        WeaponManager.WeaponSelection selection = new WeaponManager.WeaponSelection(
                WeaponType.TRIDENT,
                definition,
                original,
                appearance,
                RenderMode.VIRTUAL
        );
        when(weapons.selection(shooter, profile, content, original)).thenReturn(Optional.of(selection));
        when(weapons.projectileAppearance(same(content), same(selection))).thenReturn(projectileAppearance);

        VirtualProjectileCodec codec = mock(VirtualProjectileCodec.class);
        when(codec.visual(same(projectileAppearance), same(original))).thenReturn(visualProjectile);

        TridentSkinManager manager = new TridentSkinManager(() -> content, profiles, weapons, codec);
        Map<Class<? extends org.bukkit.event.Event>, Set<RegisteredListener>> registrations =
                loader.createRegisteredListeners(manager, plugin);

        HandlerList handlers = new HandlerList();
        handlers.registerAll(registrations.get(ProjectileLaunchEvent.class));

        AtomicReference<ItemStack> seenByCraftEngine = new AtomicReference<>();
        handlers.register(new RegisteredListener(
                new Listener() {
                },
                (listener, event) -> seenByCraftEngine.set(((Trident) ((ProjectileLaunchEvent) event)
                        .getEntity()).getItem()),
                EventPriority.HIGHEST,
                plugin,
                true
        ));

        ProjectileLaunchEvent event = new ProjectileLaunchEvent(trident);
        for (RegisteredListener listener : handlers.getRegisteredListeners()) {
            listener.callEvent(event);
        }

        assertSame(visualProjectile, seenByCraftEngine.get());
    }

    private JavaPluginLoader listenerLoader() {
        Server server = mock(Server.class);
        PluginManager pluginManager = mock(PluginManager.class);
        when(server.getPluginManager()).thenReturn(pluginManager);
        when(server.getLogger()).thenReturn(Logger.getLogger("FotiaCosmeticServerTest"));
        when(server.getWarningState()).thenReturn(Warning.WarningState.OFF);
        when(pluginManager.useTimings()).thenReturn(false);
        return new JavaPluginLoader(server);
    }

    private Plugin enabledPlugin() {
        Plugin plugin = mock(Plugin.class);
        when(plugin.isEnabled()).thenReturn(true);
        when(plugin.getName()).thenReturn("FotiaCosmetic");
        when(plugin.getDescription()).thenReturn(new PluginDescriptionFile(
                "FotiaCosmetic",
                "1.0.2",
                "gg.fotia.cosmetic.FotiaCosmeticPlugin"
        ));
        when(plugin.getLogger()).thenReturn(Logger.getLogger("FotiaCosmeticTest"));
        return plugin;
    }
}
