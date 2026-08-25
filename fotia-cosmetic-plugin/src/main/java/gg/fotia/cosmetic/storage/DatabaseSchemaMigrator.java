package gg.fotia.cosmetic.storage;

import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;

final class DatabaseSchemaMigrator {
    private static final int SCHEMA_VERSION = 2;

    void migrate(HikariDataSource source) throws SQLException {
        try (Connection connection = source.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS fc_schema_meta ("
                    + "id INTEGER PRIMARY KEY, schema_version INTEGER NOT NULL)");

            int version = readSchemaVersion(connection);
            if (version > SCHEMA_VERSION) {
                throw new IllegalStateException("数据库结构版本 " + version + " 高于插件支持的 " + SCHEMA_VERSION);
            }

            createCurrentTables(statement);
            if (version < 2 && !expirationColumnExists(connection)) {
                statement.executeUpdate("ALTER TABLE fc_owned_cosmetics ADD COLUMN expires_at BIGINT NULL");
            }
            if (version < 2) {
                seedPlayerRegistry(connection);
            }
            writeSchemaVersion(connection, version);
        }
    }

    private void createCurrentTables(Statement statement) throws SQLException {
        statement.executeUpdate("CREATE TABLE IF NOT EXISTS fc_owned_cosmetics ("
                + "player_uuid VARCHAR(36) NOT NULL, "
                + "cosmetic_id VARCHAR(128) NOT NULL, "
                + "granted_at BIGINT NOT NULL, "
                + "expires_at BIGINT NULL, "
                + "PRIMARY KEY(player_uuid, cosmetic_id))");
        statement.executeUpdate("CREATE TABLE IF NOT EXISTS fc_selected_cosmetics ("
                + "player_uuid VARCHAR(36) NOT NULL, "
                + "target_key VARCHAR(64) NOT NULL, "
                + "cosmetic_id VARCHAR(128) NOT NULL, "
                + "PRIMARY KEY(player_uuid, target_key))");
        statement.executeUpdate("CREATE TABLE IF NOT EXISTS fc_players ("
                + "player_uuid VARCHAR(36) NOT NULL PRIMARY KEY, "
                + "last_seen BIGINT NOT NULL)");
    }

    private void writeSchemaVersion(Connection connection, int previousVersion) throws SQLException {
        if (previousVersion >= SCHEMA_VERSION) {
            return;
        }
        try (PreparedStatement update = connection.prepareStatement(
                "UPDATE fc_schema_meta SET schema_version = ? WHERE id = 1"
        )) {
            update.setInt(1, SCHEMA_VERSION);
            if (update.executeUpdate() > 0) {
                return;
            }
        }
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO fc_schema_meta(id, schema_version) VALUES (1, ?)"
        )) {
            insert.setInt(1, SCHEMA_VERSION);
            insert.executeUpdate();
        }
    }

    private void seedPlayerRegistry(Connection connection) throws SQLException {
        Set<String> playerIds = new HashSet<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT player_uuid FROM fc_owned_cosmetics UNION SELECT player_uuid FROM fc_selected_cosmetics"
        ); ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                playerIds.add(result.getString("player_uuid"));
            }
        }
        try (PreparedStatement exists = connection.prepareStatement(
                "SELECT player_uuid FROM fc_players WHERE player_uuid = ?"
        ); PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO fc_players(player_uuid, last_seen) VALUES (?, ?)"
        )) {
            for (String playerId : playerIds) {
                exists.setString(1, playerId);
                try (ResultSet result = exists.executeQuery()) {
                    if (result.next()) {
                        continue;
                    }
                }
                insert.setString(1, playerId);
                insert.setLong(2, 0L);
                insert.executeUpdate();
            }
        }
    }

    private boolean expirationColumnExists(Connection connection) {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT expires_at FROM fc_owned_cosmetics WHERE 1 = 0"
        )) {
            statement.executeQuery();
            return true;
        } catch (SQLException ignored) {
            return false;
        }
    }

    private int readSchemaVersion(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT schema_version FROM fc_schema_meta WHERE id = 1"
        ); ResultSet result = statement.executeQuery()) {
            return result.next() ? result.getInt(1) : 0;
        }
    }
}
