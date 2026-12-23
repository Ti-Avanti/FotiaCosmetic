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
    private final ProfileTables tables;

    DatabaseSchemaMigrator(ProfileTables tables) { this.tables = tables; }

    private static final int SCHEMA_VERSION = 3;

    void migrate(HikariDataSource source) throws SQLException {
        try (Connection connection = source.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS " + tables.name("schema_meta") + " ("
                    + "id INTEGER PRIMARY KEY, schema_version INTEGER NOT NULL)");

            int version = readSchemaVersion(connection);
            if (version > SCHEMA_VERSION) {
                throw new IllegalStateException("数据库结构版本 " + version + " 高于插件支持的 " + SCHEMA_VERSION);
            }

            createCurrentTables(statement);
            new ArmorTrimStore(tables).create(statement);
            new UpgradeStore(tables).create(statement);
            if (version < 2 && !expirationColumnExists(connection)) {
                try { statement.executeUpdate("ALTER TABLE " + tables.name("owned_cosmetics") + " ADD COLUMN expires_at BIGINT NULL"); }
                catch (SQLException error) { if (!expirationColumnExists(connection)) throw error; }
            }
            if (version < 2) {
                seedPlayerRegistry(connection);
            }
            if (!revisionColumnExists(connection)) {
                try { statement.executeUpdate("ALTER TABLE " + tables.name("players") + " ADD COLUMN revision BIGINT NOT NULL DEFAULT 0"); }
                catch (SQLException error) { if (!revisionColumnExists(connection)) throw error; }
            }
            writeSchemaVersion(connection, version);
        }
    }

    private void createCurrentTables(Statement statement) throws SQLException {
        statement.executeUpdate("CREATE TABLE IF NOT EXISTS " + tables.name("owned_cosmetics") + " ("
                + "player_uuid VARCHAR(36) NOT NULL, "
                + "cosmetic_id VARCHAR(128) NOT NULL, "
                + "granted_at BIGINT NOT NULL, "
                + "expires_at BIGINT NULL, "
                + "PRIMARY KEY(player_uuid, cosmetic_id))");
        statement.executeUpdate("CREATE TABLE IF NOT EXISTS " + tables.name("selected_cosmetics") + " ("
                + "player_uuid VARCHAR(36) NOT NULL, "
                + "target_key VARCHAR(64) NOT NULL, "
                + "cosmetic_id VARCHAR(128) NOT NULL, "
                + "PRIMARY KEY(player_uuid, target_key))");
        statement.executeUpdate("CREATE TABLE IF NOT EXISTS " + tables.name("players") + " ("
                + "player_uuid VARCHAR(36) NOT NULL PRIMARY KEY, "
                + "last_seen BIGINT NOT NULL, revision BIGINT NOT NULL DEFAULT 0)");
    }

    private void writeSchemaVersion(Connection connection, int previousVersion) throws SQLException {
        if (previousVersion >= SCHEMA_VERSION) {
            return;
        }
        try (PreparedStatement update = connection.prepareStatement(
                "UPDATE " + tables.name("schema_meta") + " SET schema_version = ? WHERE id = 1"
        )) {
            update.setInt(1, SCHEMA_VERSION);
            if (update.executeUpdate() > 0) {
                return;
            }
        }
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO " + tables.name("schema_meta") + "(id, schema_version) VALUES (1, ?)"
        )) {
            insert.setInt(1, SCHEMA_VERSION);
            try { insert.executeUpdate(); }
            catch (SQLException error) { if (readSchemaVersion(connection) < SCHEMA_VERSION) throw error; }
        }
    }

    private void seedPlayerRegistry(Connection connection) throws SQLException {
        Set<String> playerIds = new HashSet<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT player_uuid FROM " + tables.name("owned_cosmetics") + " UNION SELECT player_uuid FROM " + tables.name("selected_cosmetics")
        ); ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                playerIds.add(result.getString("player_uuid"));
            }
        }
        try (PreparedStatement exists = connection.prepareStatement(
                "SELECT player_uuid FROM " + tables.name("players") + " WHERE player_uuid = ?"
        ); PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO " + tables.name("players") + "(player_uuid, last_seen) VALUES (?, ?)"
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
                try { insert.executeUpdate(); }
                catch (SQLException error) {
                    exists.setString(1, playerId);
                    try (ResultSet found = exists.executeQuery()) { if (!found.next()) throw error; }
                }
            }
        }
    }

    private boolean revisionColumnExists(Connection connection) {
        try (var query = connection.prepareStatement("SELECT revision FROM " + tables.name("players") + " WHERE 1 = 0")) {
            query.executeQuery();
            return true;
        } catch (SQLException ignored) { return false; }
    }

    private boolean expirationColumnExists(Connection connection) {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT expires_at FROM " + tables.name("owned_cosmetics") + " WHERE 1 = 0"
        )) {
            statement.executeQuery();
            return true;
        } catch (SQLException ignored) {
            return false;
        }
    }

    private int readSchemaVersion(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT schema_version FROM " + tables.name("schema_meta") + " WHERE id = 1"
        ); ResultSet result = statement.executeQuery()) {
            return result.next() ? result.getInt(1) : 0;
        }
    }
}
