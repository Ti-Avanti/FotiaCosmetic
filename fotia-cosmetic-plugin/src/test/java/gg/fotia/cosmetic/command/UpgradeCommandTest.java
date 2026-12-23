package gg.fotia.cosmetic.command;

import gg.fotia.cosmetic.FotiaCosmeticPlugin;
import gg.fotia.cosmetic.catalog.*;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.config.PluginSettings;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import gg.fotia.cosmetic.locale.CosmeticFeedback;
import gg.fotia.cosmetic.locale.LocaleManager;
import gg.fotia.cosmetic.profile.ProfileMutationService;
import gg.fotia.cosmetic.upgrade.UpgradePlan;
import org.bukkit.Bukkit;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class UpgradeCommandTest {
    @Test void missingAdvancedNameUsesTheSameLocalizedBaseNameForMenusAndMessages() {
        var content = mock(ContentSnapshot.class);
        var settings = mock(PluginSettings.class);
        var locales = mock(LocaleManager.class);
        var catalog = mock(CosmeticCatalog.class);
        var base = mock(CosmeticDefinition.class);
        var advanced = mock(CosmeticDefinition.class);
        var normalIcon = mock(ItemSpec.class);
        var advancedIcon = mock(ItemSpec.class);
        when(content.locales()).thenReturn(locales);
        when(content.settings()).thenReturn(settings);
        when(settings.defaultLocale()).thenReturn("en_us");
        when(content.catalog()).thenReturn(catalog);
        when(catalog.find("wings")).thenReturn(java.util.Optional.of(base));
        when(base.advanced()).thenReturn(advanced);
        when(advanced.id()).thenReturn("wings");
        when(advanced.icon()).thenReturn(advancedIcon);
        when(advancedIcon.text()).thenReturn(LocalizedText.EMPTY);
        when(base.icon()).thenReturn(normalIcon);
        when(normalIcon.text()).thenReturn(new LocalizedText(Map.of("zh_cn", "&b飞翼"), Map.of()));
        var label = Component.text("飞翼", NamedTextColor.AQUA);
        when(locales.parse("&b飞翼")).thenReturn(label);
        org.junit.jupiter.api.Assertions.assertEquals(label, CosmeticFeedback.name(content, "zh_cn", advanced));
        org.junit.jupiter.api.Assertions.assertEquals(label, CosmeticFeedback.name(content, "zh_cn", "wings", true));
    }

    @Test void consoleCanUpgradeOfflinePlayerAndReceivesCommittedResult() {
        var plugin = mock(FotiaCosmeticPlugin.class);
        var sender = mock(ConsoleCommandSender.class);
        var content = mock(ContentSnapshot.class);
        var locales = mock(LocaleManager.class);
        var mutations = mock(ProfileMutationService.class);
        var id = UUID.randomUUID();
        var pending = new CompletableFuture<UpgradePlan>();
        when(plugin.content()).thenReturn(content);
        when(plugin.isEnabled()).thenReturn(true);
        when(content.locales()).thenReturn(locales);
        var settings = mock(PluginSettings.class);
        when(content.settings()).thenReturn(settings);
        when(settings.defaultLocale()).thenReturn("en_us");
        var catalog = mock(CosmeticCatalog.class);
        var base = mock(CosmeticDefinition.class);
        var advanced = mock(CosmeticDefinition.class);
        var icon = mock(ItemSpec.class);
        when(content.catalog()).thenReturn(catalog);
        when(catalog.find("wings")).thenReturn(java.util.Optional.of(base));
        when(base.advanced()).thenReturn(advanced);
        when(advanced.icon()).thenReturn(icon);
        when(icon.text()).thenReturn(new LocalizedText(Map.of("zh_cn", "&6飞翼·觉醒", "en_us", "Wings"), Map.of()));
        when(locales.localeOf(sender)).thenReturn("zh_cn");
        var label = Component.text("飞翼·觉醒", NamedTextColor.GOLD);
        when(locales.parse("&6飞翼·觉醒")).thenReturn(label);
        when(plugin.mutations()).thenReturn(mutations);
        when(sender.hasPermission(UpgradeCommand.PERMISSION)).thenReturn(true);
        when(mutations.upgrade(id, "dragon", true)).thenReturn(pending);
        var targets = mock(CommandPlayerResolver.class);
        when(targets.resolve(id.toString())).thenReturn(java.util.Optional.of(
                new CommandPlayerResolver.PlayerTarget(id, id.toString())));
        var scheduler = mock(BukkitScheduler.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            when(scheduler.runTask(eq(plugin), any(Runnable.class))).thenAnswer(call -> {
                call.getArgument(1, Runnable.class).run();
                return null;
            });
            var command = new UpgradeCommand(plugin, targets);
            assertTrue(command.run(sender, new String[]{"upgrade", "random", id.toString(), "dragon"}));
            verifyNoInteractions(locales);
            pending.complete(new UpgradePlan(UpgradePlan.Kind.UPGRADED, "wings"));
            verify(locales).send(sender, "upgrade.upgraded", Map.of("player", id.toString()),
                    Map.of("cosmetic", label, "id", label));
        }
    }
}
