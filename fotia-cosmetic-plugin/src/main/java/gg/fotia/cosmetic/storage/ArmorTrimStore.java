package gg.fotia.cosmetic.storage;

import gg.fotia.cosmetic.api.model.ArmorTrimProfile;
import gg.fotia.cosmetic.api.model.CosmeticSlot;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** 随玩家资料在同一事务内读写，沿用玩家 revision 和数据组。 */
final class ArmorTrimStore {
    private final String owned;
    private final String selected;

    ArmorTrimStore(ProfileTables tables) {
        owned = tables.name("owned_trims");
        selected = tables.name("selected_trims");
    }

    void create(Statement sql) throws SQLException {
        sql.executeUpdate("CREATE TABLE IF NOT EXISTS " + owned + " (player_uuid VARCHAR(36) NOT NULL,"
                + " pattern_id VARCHAR(128) NOT NULL, expires_at BIGINT NOT NULL, PRIMARY KEY(player_uuid, pattern_id))");
        sql.executeUpdate("CREATE TABLE IF NOT EXISTS " + selected + " (player_uuid VARCHAR(36) NOT NULL,"
                + " slot_key VARCHAR(8) NOT NULL, pattern_id VARCHAR(128) NOT NULL, material_id VARCHAR(128) NOT NULL,"
                + " PRIMARY KEY(player_uuid, slot_key))");
    }

    ArmorTrimProfile load(Connection connection, String uuid) throws SQLException {
        var patterns = new HashMap<String, Long>();
        var slots = new EnumMap<CosmeticSlot, ArmorTrimProfile.Selection>(CosmeticSlot.class);
        try (var query = connection.prepareStatement("SELECT pattern_id, expires_at FROM " + owned + " WHERE player_uuid=?")) {
            query.setString(1, uuid);
            try (var rows = query.executeQuery()) {
                while (rows.next()) patterns.put(rows.getString(1), rows.getLong(2));
            }
        }
        try (var query = connection.prepareStatement("SELECT slot_key, pattern_id, material_id FROM " + selected + " WHERE player_uuid=?")) {
            query.setString(1, uuid);
            try (var rows = query.executeQuery()) {
                while (rows.next()) slots.put(CosmeticSlot.valueOf(rows.getString(1)),
                        new ArmorTrimProfile.Selection(rows.getString(2), rows.getString(3)));
            }
        }
        return new ArmorTrimProfile(patterns, slots);
    }

    void save(Connection connection, String uuid, ArmorTrimProfile next) throws SQLException {
        var previous = load(connection, uuid);
        if (previous.equals(next)) return;
        deleteChanged(connection, uuid, owned, "pattern_id", previous.patterns(), next.patterns());
        deleteChanged(connection, uuid, selected, "slot_key", previous.selections(), next.selections());
        try (var insert = connection.prepareStatement("INSERT INTO " + owned + " (player_uuid, pattern_id, expires_at) VALUES (?,?,?)")) {
            for (var entry : next.patterns().entrySet()) {
                if (Objects.equals(previous.patterns().get(entry.getKey()), entry.getValue())) continue;
                insert.setString(1, uuid);
                insert.setString(2, entry.getKey());
                insert.setLong(3, entry.getValue());
                insert.executeUpdate();
            }
        }
        try (var insert = connection.prepareStatement("INSERT INTO " + selected + " (player_uuid, slot_key, pattern_id, material_id) VALUES (?,?,?,?)")) {
            for (var entry : next.selections().entrySet()) {
                if (Objects.equals(previous.selections().get(entry.getKey()), entry.getValue())) continue;
                insert.setString(1, uuid);
                insert.setString(2, entry.getKey().name());
                insert.setString(3, entry.getValue().pattern());
                insert.setString(4, entry.getValue().material());
                insert.executeUpdate();
            }
        }
    }

    private <K,V> void deleteChanged(Connection connection, String uuid, String table, String key,
                                      Map<K,V> previous, Map<K,V> next) throws SQLException {
        try (var delete = connection.prepareStatement("DELETE FROM " + table + " WHERE player_uuid=? AND " + key + "=?")) {
            for (var entry : previous.entrySet()) {
                if (Objects.equals(entry.getValue(), next.get(entry.getKey()))) continue;
                delete.setString(1, uuid);
                delete.setString(2, entry.getKey().toString());
                delete.executeUpdate();
            }
        }
    }
}
