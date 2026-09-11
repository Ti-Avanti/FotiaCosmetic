package gg.fotia.cosmetic.command;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.Optional;
import java.util.UUID;

final class CommandPlayerResolver {
    Optional<PlayerTarget> resolve(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }

        Player online = Bukkit.getPlayerExact(raw);
        if (online != null) {
            return Optional.of(new PlayerTarget(online.getUniqueId(), online.getName()));
        }

        try {
            UUID playerId = UUID.fromString(raw);
            return Optional.of(new PlayerTarget(playerId, raw));
        } catch (IllegalArgumentException ignored) {
            // 名称继续走 Paper 用户缓存，禁止扫描并读取全部离线玩家 NBT。
        }

        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(raw);
        return cached == null
                ? Optional.empty()
                : Optional.of(new PlayerTarget(cached.getUniqueId(), raw));
    }

    record PlayerTarget(UUID playerId, String displayName) {
    }
}
