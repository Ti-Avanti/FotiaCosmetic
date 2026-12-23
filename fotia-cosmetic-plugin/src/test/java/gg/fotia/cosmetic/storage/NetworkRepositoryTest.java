package gg.fotia.cosmetic.storage;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.config.PluginSettings;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NetworkRepositoryTest {
    @TempDir Path directory;

    static Stream<PluginSettings.DatabaseType> databases() {
        var types = new java.util.ArrayList<PluginSettings.DatabaseType>();
        types.add(PluginSettings.DatabaseType.SQLITE);
        if (System.getenv("FOTIA_QA_MYSQL_PORT") != null) types.add(PluginSettings.DatabaseType.MYSQL);
        if (System.getenv("FOTIA_QA_MARIADB_PORT") != null) types.add(PluginSettings.DatabaseType.MARIADB);
        return types.stream();
    }

    private JdbcProfileRepository repository(PluginSettings.DatabaseType type, String group) {
        Plugin plugin = mock(Plugin.class);
        when(plugin.getLogger()).thenReturn(Logger.getLogger("network-test"));
        var config = new PluginSettings.Database(type, directory.resolve("network.db"),
                new PluginSettings.Mysql("127.0.0.1", Integer.parseInt(System.getenv().getOrDefault(
                        type == PluginSettings.DatabaseType.MARIADB ? "FOTIA_QA_MARIADB_PORT" : "FOTIA_QA_MYSQL_PORT", "3306")),
                        "fc_network_qa", "root", "", false),
                new PluginSettings.Pool(4, 1, Duration.ofSeconds(5)));
        return new JdbcProfileRepository(plugin, config, group);
    }

    @ParameterizedTest @MethodSource("databases")
    void rejectsStaleSnapshotsAndIsolatesIndependentNetworks(PluginSettings.DatabaseType type) {
        String group = "qa_" + UUID.randomUUID().toString().substring(0, 8);
        var first = repository(type, group);
        var second = repository(type, group);
        var isolated = repository(type, group + "_other");
        try {
            first.initialize().join(); second.initialize().join(); isolated.initialize().join();
            UUID player = UUID.randomUUID();
            var stale = second.load(player).join();
            var initial = first.load(player).join();
            first.save(withOwned(initial, Map.of("hat", 0L))).join();
            var conflict = assertThrows(java.util.concurrent.CompletionException.class,
                    () -> second.save(withOwned(stale, Map.of("sword", 0L))).join());
            assertTrue(ProfileConflictException.causedBy(conflict));
            assertEquals(Set.of("hat"), second.load(player).join().ownedCosmetics());
            assertEquals(1L, second.revisions(Set.of(player)).join().get(player));
            assertTrue(isolated.load(player).join().ownedCosmetics().isEmpty());
            var fresh = second.load(player).join();
            second.save(new ProfileData(player, fresh.ownershipExpirations(), Map.of(CosmeticSlot.HEAD, "hat"),
                    Map.of(), Map.of(), fresh.externalOwnership(), fresh.revision())).join();
            assertEquals("hat", first.load(player).join().equippedCosmetics().get(CosmeticSlot.HEAD));
            assertTrue(isolated.load(player).join().equippedCosmetics().isEmpty());
            var oldSelection = second.load(player).join();
            first.save(withOwned(first.load(player).join(), Map.of())).join();
            assertThrows(java.util.concurrent.CompletionException.class, () -> second.save(oldSelection).join());
            assertTrue(first.load(player).join().equippedCosmetics().isEmpty());
            assertTrue(first.load(player).join().ownedCosmetics().isEmpty());
            first.applyLevelReward(player, "qa", "reward", 0, 1, false).join();
            assertTrue(second.load(player).join().ownedCosmetics().contains("reward"));
            assertTrue(isolated.levelRewards(player).join().isEmpty());
        } finally { first.close().join(); second.close().join(); isolated.close().join(); }
    }

    @ParameterizedTest @MethodSource("databases")
    void trimSelectionsCommitWithOrdinaryCosmeticsAndRejectStaleWrites(PluginSettings.DatabaseType type) {
        String group = "trim_" + UUID.randomUUID().toString().substring(0, 8);
        var repo = repository(type, group);
        var other = repository(type, group + "_other");
        try {
            repo.initialize().join(); other.initialize().join();
            UUID id = UUID.randomUUID();
            var stale = repo.load(id).join();
            var choice = new gg.fotia.cosmetic.api.model.ArmorTrimProfile.Selection("minecraft:sentry", "minecraft:resin");
            var trims = stale.armorTrims().grant(choice.pattern(), 0, 100).select(CosmeticSlot.CHEST, choice);
            var profile = new ProfileData(id, Map.of("hat", 0L), Map.of(CosmeticSlot.HEAD, "hat"), Map.of(),
                    Map.of(), Map.of(), stale.revision(), trims);
            repo.save(profile).join();
            assertThrows(java.util.concurrent.CompletionException.class, () -> repo.save(stale).join());
            var loaded = repo.load(id).join();
            assertEquals(trims, loaded.armorTrims());
            assertEquals(trims, loaded.snapshot().armorTrims());
            assertEquals("hat", loaded.equippedCosmetics().get(CosmeticSlot.HEAD));
            assertTrue(other.load(id).join().armorTrims().patterns().isEmpty());
        } finally { repo.close().join(); other.close().join(); }
    }

    @Test void expiredRecordsRemainAvailableForCleanupButCannotBeEquipped() {
        UUID player = UUID.randomUUID();
        var data = new ProfileData(player, Map.of("expired", 1L), Map.of(CosmeticSlot.HEAD, "expired"), Map.of());
        assertTrue(data.ownedCosmetics().isEmpty());
        assertTrue(data.equippedCosmetics().isEmpty());
        var profile = new gg.fotia.cosmetic.profile.PlayerProfile(data);
        assertEquals(java.util.List.of("expired"), profile.expiredCosmetics(System.currentTimeMillis()));
        assertTrue(profile.revoke("expired"));
        assertTrue(profile.data().ownershipExpirations().isEmpty());
    }

    @ParameterizedTest @MethodSource("databases")
    void concurrentWritersRebaseWithoutLosingGrants(PluginSettings.DatabaseType type) {
        String group = "qa_" + UUID.randomUUID().toString().substring(0, 8);
        var first = repository(type, group); var second = repository(type, group);
        try {
            first.initialize().join(); second.initialize().join();
            UUID player = UUID.randomUUID(); first.load(player).join();
            var a = CompletableFuture.runAsync(() -> grantLoop(first, player, "a"));
            var b = CompletableFuture.runAsync(() -> grantLoop(second, player, "b"));
            CompletableFuture.allOf(a, b).join();
            var result = first.load(player).join();
            assertEquals(20, result.ownedCosmetics().size());
            assertEquals(20L, result.revision());
        } finally { first.close().join(); second.close().join(); }
    }

    @ParameterizedTest @MethodSource("databases")
    void upgradesSurviveRevocationAndStayWithinDataGroup(PluginSettings.DatabaseType type) {
        String group = "u_" + UUID.randomUUID().toString().substring(0, 8);
        var first = repository(type, group);
        var second = repository(type, group);
        var isolated = repository(type, group + "_other");
        try {
            first.initialize().join(); second.initialize().join(); isolated.initialize().join();
            UUID player = UUID.randomUUID();
            var old = second.load(player).join();
            var expiry = System.currentTimeMillis() + 60000;
            var advanced = new ProfileData(player, Map.of("hat", expiry), Map.of(CosmeticSlot.HEAD, "hat"),
                    Map.of(), Map.of(), Map.of(), old.revision(), old.armorTrims(), Map.of("hat", 120L));
            first.saveChanges(old, advanced).join();
            var remote = second.load(player).join();
            assertEquals(advanced.withRevision(1), remote);
            assertThrows(java.util.concurrent.CompletionException.class, () -> second.save(old).join());
            assertTrue(isolated.load(player).join().upgrades().isEmpty());
            var profile = new gg.fotia.cosmetic.profile.PlayerProfile(remote);
            profile.revoke("hat");
            second.saveChanges(remote, profile.data()).join();
            var fresh = new gg.fotia.cosmetic.profile.PlayerProfile(first.load(player).join());
            assertFalse(fresh.owns("hat"));
            assertNull(fresh.equipped(CosmeticSlot.HEAD));
            assertTrue(fresh.grant("hat", 0));
            assertEquals(Set.of("hat"), fresh.snapshot().upgradedCosmetics());
            assertEquals(Map.of("hat", 120L), fresh.data().upgrades());
        } finally { first.close().join(); second.close().join(); isolated.close().join(); }
    }

    @Test void legacySqliteTablesUpgradeWithoutLosingOwnership() throws Exception {
        UUID player = UUID.randomUUID();
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + directory.resolve("network.db"));
             var sql = connection.createStatement()) {
            sql.executeUpdate("CREATE TABLE fc_schema_meta(id INTEGER PRIMARY KEY, schema_version INTEGER NOT NULL)");
            sql.executeUpdate("INSERT INTO fc_schema_meta VALUES(1,2)");
            sql.executeUpdate("CREATE TABLE fc_players(player_uuid VARCHAR(36) PRIMARY KEY,last_seen BIGINT NOT NULL)");
            sql.executeUpdate("CREATE TABLE fc_owned_cosmetics(player_uuid VARCHAR(36),cosmetic_id VARCHAR(128),granted_at BIGINT,expires_at BIGINT,PRIMARY KEY(player_uuid,cosmetic_id))");
            sql.executeUpdate("INSERT INTO fc_owned_cosmetics VALUES('" + player + "','legacy_hat',1,NULL)");
        }
        var repository = repository(PluginSettings.DatabaseType.SQLITE, "default");
        try {
            repository.initialize().join();
            var loaded = repository.load(player).join();
            assertEquals(Set.of("legacy_hat"), loaded.ownedCosmetics());
            assertEquals(0L, loaded.revision());
            repository.save(loaded).join();
            assertEquals(1L, repository.load(player).join().revision());
        } finally { repository.close().join(); }
    }

    private void grantLoop(JdbcProfileRepository repository, UUID player, String prefix) {
        for (int i = 0; i < 10; i++) {
            for (int retry = 0; ; retry++) {
                var data = repository.load(player).join();
                var owned = new HashMap<>(data.ownershipExpirations()); owned.put(prefix + i, 0L);
                try { repository.save(withOwned(data, owned)).join(); break; }
                catch (java.util.concurrent.CompletionException error) {
                    if (!ProfileConflictException.causedBy(error) || retry >= 40) throw error;
                }
            }
        }
    }

    private ProfileData withOwned(ProfileData original, Map<String, Long> owned) {
        return new ProfileData(original.playerId(), owned, original.equippedCosmetics(), original.selectedWeaponSkins(),
                original.selectedItemWeaponSkins(), original.externalOwnership(), original.revision());
    }
}
