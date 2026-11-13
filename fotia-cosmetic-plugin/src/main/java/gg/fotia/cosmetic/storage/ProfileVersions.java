package gg.fotia.cosmetic.storage;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class ProfileVersions {
    private final ProfileTables tables;
    private final boolean sqlite;

    ProfileVersions(ProfileTables tables, boolean sqlite) {
        this.tables = tables;
        this.sqlite = sqlite;
    }

    void ensurePlayer(Connection connection, UUID player) throws SQLException {
        String insert = sqlite ? "INSERT OR IGNORE INTO " : "INSERT IGNORE INTO ";
        try (var statement = connection.prepareStatement(insert + tables.name("players")
                + "(player_uuid, last_seen, revision) VALUES (?, ?, 0)")) {
            statement.setString(1, player.toString());
            statement.setLong(2, System.currentTimeMillis());
            statement.executeUpdate();
        }
    }

    long read(Connection connection, UUID player) throws SQLException {
        return read(connection, Set.of(player)).getOrDefault(player, 0L);
    }

    Map<UUID, Long> read(Connection connection, Set<UUID> players) throws SQLException {
        if (players.isEmpty()) return Map.of();
        String placeholders = String.join(",", java.util.Collections.nCopies(players.size(), "?"));
        try (var statement = connection.prepareStatement("SELECT player_uuid, revision FROM "
                + tables.name("players") + " WHERE player_uuid IN (" + placeholders + ")")) {
            int index = 1;
            for (UUID player : players) statement.setString(index++, player.toString());
            Map<UUID, Long> result = new HashMap<>();
            try (var rows = statement.executeQuery()) {
                while (rows.next()) result.put(UUID.fromString(rows.getString(1)), rows.getLong(2));
            }
            return Map.copyOf(result);
        }
    }

    void advance(Connection connection, UUID player, long expected) throws SQLException {
        try (var statement = connection.prepareStatement("UPDATE " + tables.name("players")
                + " SET revision = revision + 1, last_seen = ? WHERE player_uuid = ? AND revision = ?")) {
            statement.setLong(1, System.currentTimeMillis());
            statement.setString(2, player.toString());
            statement.setLong(3, expected);
            if (statement.executeUpdate() != 1) throw new ProfileConflictException();
        }
    }

    void invalidate(Connection connection, UUID player) throws SQLException {
        try (var statement = connection.prepareStatement("UPDATE " + tables.name("players")
                + " SET revision = revision + 1 WHERE player_uuid = ?")) {
            statement.setString(1, player.toString());
            statement.executeUpdate();
        }
    }
}
