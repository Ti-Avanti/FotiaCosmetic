package gg.fotia.cosmetic.storage;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

/** 进阶记录与授权期限无关。只在玩家资料版本校验通过的同一事务中追加。 */
final class UpgradeStore {
    private final String table;

    UpgradeStore(ProfileTables tables) {
        table = tables.name("cosmetic_upgrades");
    }

    void create(Statement statement) throws SQLException {
        statement.executeUpdate("CREATE TABLE IF NOT EXISTS " + table + " ("
                + "player_uuid VARCHAR(36) NOT NULL, cosmetic_id VARCHAR(128) NOT NULL, "
                + "upgraded_at BIGINT NOT NULL, PRIMARY KEY(player_uuid, cosmetic_id))");
    }

    Map<String, Long> load(Connection connection, String uuid) throws SQLException {
        var result = new HashMap<String, Long>();
        try (var query = connection.prepareStatement(
                "SELECT cosmetic_id, upgraded_at FROM " + table + " WHERE player_uuid = ?")) {
            query.setString(1, uuid);
            try (var rows = query.executeQuery()) {
                while (rows.next()) result.put(rows.getString(1), rows.getLong(2));
            }
        }
        return result;
    }

    void append(Connection connection, String uuid, ProfileData before, Map<String, Long> upgrades) throws SQLException {
        var old = before == null ? load(connection, uuid) : before.upgrades();
        if (old.keySet().containsAll(upgrades.keySet())) return;
        try (var insert = connection.prepareStatement(
                "INSERT INTO " + table + " (player_uuid, cosmetic_id, upgraded_at) VALUES (?, ?, ?)")) {
            for (var entry : upgrades.entrySet()) {
                if (old.containsKey(entry.getKey())) continue;
                insert.setString(1, uuid);
                insert.setString(2, entry.getKey());
                insert.setLong(3, entry.getValue());
                insert.addBatch();
            }
            insert.executeBatch();
        }
    }
}
