package gg.fotia.cosmetic.command;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CommandPlayerResolverTest {
    @Test
    void resolvesCachedOfflinePlayersWithoutReadingEveryPlayerFile() {
        UUID playerId = UUID.randomUUID();
        OfflinePlayer cached = mock(OfflinePlayer.class);
        when(cached.getUniqueId()).thenReturn(playerId);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("OfflinePlayer")).thenReturn(null);
            bukkit.when(() -> Bukkit.getOfflinePlayerIfCached("OfflinePlayer")).thenReturn(cached);

            Optional<CommandPlayerResolver.PlayerTarget> target = new CommandPlayerResolver()
                    .resolve("OfflinePlayer");

            assertTrue(target.isPresent());
            assertEquals(playerId, target.get().playerId());
            assertEquals("OfflinePlayer", target.get().displayName());
            verify(cached, never()).getName();
            bukkit.verify(Bukkit::getOfflinePlayers, never());
        }
    }

    @Test
    void resolvesOnlinePlayersBeforeTheOfflineCache() {
        UUID playerId = UUID.randomUUID();
        Player online = mock(Player.class);
        when(online.getUniqueId()).thenReturn(playerId);
        when(online.getName()).thenReturn("OnlinePlayer");

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("OnlinePlayer")).thenReturn(online);

            Optional<CommandPlayerResolver.PlayerTarget> target = new CommandPlayerResolver()
                    .resolve("OnlinePlayer");

            assertTrue(target.isPresent());
            assertEquals(playerId, target.get().playerId());
            assertEquals("OnlinePlayer", target.get().displayName());
            bukkit.verify(() -> Bukkit.getOfflinePlayerIfCached("OnlinePlayer"), never());
        }
    }
}
