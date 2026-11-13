package gg.fotia.cosmetic.storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** 在调用方的事务内比较数据库原始行，保留未变化的记录与授予时间。 */
final class ProfileDeltaWriter {
    private final ProfileTables tables;

    ProfileDeltaWriter(ProfileTables tables) { this.tables = tables; }

    void write(Connection connection, ProfileData profile) throws SQLException {
        String uuid = profile.playerId().toString();
        writeOwnership(connection, uuid, profile.ownershipExpirations());
        Map<String, String> selections = new HashMap<>();
        profile.equippedCosmetics().forEach((slot, id) ->
                selections.put("slot:" + slot.name().toLowerCase(Locale.ROOT), id));
        profile.selectedWeaponSkins().forEach((type, id) ->
                selections.put("weapon:" + type.name().toLowerCase(Locale.ROOT), id));
        selections.putAll(profile.selectedItemWeaponSkins());
        writeSelections(connection, uuid, selections);
    }

    private void writeOwnership(Connection connection, String uuid, Map<String, Long> current)
            throws SQLException {
        Map<String, Long> previous = new HashMap<>();
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT cosmetic_id, expires_at FROM " + tables.name("owned_cosmetics") + " WHERE player_uuid = ?")) {
            query.setString(1, uuid);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    long expiresAt = rows.getLong("expires_at");
                    previous.put(rows.getString("cosmetic_id"), expiresAt);
                }
            }
        }
        deleteRemoved(connection, uuid, tables.name("owned_cosmetics"), "cosmetic_id", previous, current);
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO " + tables.name("owned_cosmetics") + "(expires_at, player_uuid, cosmetic_id, granted_at) VALUES (?, ?, ?, ?)");
             PreparedStatement update = connection.prepareStatement(
                     "UPDATE " + tables.name("owned_cosmetics") + " SET expires_at = ? WHERE player_uuid = ? AND cosmetic_id = ?")) {
            int inserted = 0;
            int updated = 0;
            long now = System.currentTimeMillis();
            for (var entry : current.entrySet()) {
                if (Objects.equals(previous.get(entry.getKey()), entry.getValue())) {
                    continue;
                }
                boolean existing = previous.containsKey(entry.getKey());
                PreparedStatement statement = existing ? update : insert;
                if (entry.getValue() == 0L) {
                    statement.setNull(1, Types.BIGINT);
                } else {
                    statement.setLong(1, entry.getValue());
                }
                statement.setString(2, uuid);
                statement.setString(3, entry.getKey());
                if (existing) {
                    updated++;
                } else {
                    statement.setLong(4, now);
                    inserted++;
                }
                statement.addBatch();
            }
            if (inserted > 0) {
                insert.executeBatch();
            }
            if (updated > 0) {
                update.executeBatch();
            }
        }
    }

    private void writeSelections(Connection connection, String uuid, Map<String, String> current)
            throws SQLException {
        Map<String, String> previous = new HashMap<>();
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT target_key, cosmetic_id FROM " + tables.name("selected_cosmetics") + " WHERE player_uuid = ?")) {
            query.setString(1, uuid);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    previous.put(rows.getString("target_key"), rows.getString("cosmetic_id"));
                }
            }
        }
        deleteRemoved(connection, uuid, tables.name("selected_cosmetics"), "target_key", previous, current);
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO " + tables.name("selected_cosmetics") + "(cosmetic_id, player_uuid, target_key) VALUES (?, ?, ?)");
             PreparedStatement update = connection.prepareStatement(
                     "UPDATE " + tables.name("selected_cosmetics") + " SET cosmetic_id = ? WHERE player_uuid = ? AND target_key = ?")) {
            int inserted = 0;
            int updated = 0;
            for (var entry : current.entrySet()) {
                if (Objects.equals(previous.get(entry.getKey()), entry.getValue())) {
                    continue;
                }
                boolean existing = previous.containsKey(entry.getKey());
                PreparedStatement statement = existing ? update : insert;
                statement.setString(1, entry.getValue());
                statement.setString(2, uuid);
                statement.setString(3, entry.getKey());
                statement.addBatch();
                if (existing) {
                    updated++;
                } else {
                    inserted++;
                }
            }
            if (inserted > 0) {
                insert.executeBatch();
            }
            if (updated > 0) {
                update.executeBatch();
            }
        }
    }

    private void deleteRemoved(Connection connection, String uuid, String table, String keyColumn,
                               Map<String, ?> previous, Map<String, ?> current) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM " + table + " WHERE player_uuid = ? AND " + keyColumn + " = ?")) {
            int removed = 0;
            for (String key : previous.keySet()) {
                if (!current.containsKey(key)) {
                    delete.setString(1, uuid);
                    delete.setString(2, key);
                    delete.addBatch();
                    removed++;
                }
            }
            if (removed > 0) {
                delete.executeBatch();
            }
        }
    }
}
