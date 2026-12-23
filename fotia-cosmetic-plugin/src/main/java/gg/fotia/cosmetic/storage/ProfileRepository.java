package gg.fotia.cosmetic.storage;

import java.util.UUID;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public interface ProfileRepository {
    default CompletableFuture<Void> applyLevelReward(UUID player, String source, String resource, long expires, long version, boolean revoke) { return CompletableFuture.failedFuture(new UnsupportedOperationException()); }
    default CompletableFuture<java.util.Map<String, Long>> levelRewards(UUID player) { return CompletableFuture.completedFuture(java.util.Map.of()); }

    CompletableFuture<Void> initialize();

    CompletableFuture<ProfileData> load(UUID playerId);

    /** 仅在 revision 仍匹配时提交，成功后数据库版本加一；冲突时不写入任何资料。 */
    CompletableFuture<Void> save(ProfileData profile);

    /** 调用方持有同版本的变更前快照时，允许数据库仅写入本次新增的进阶记录。 */
    default CompletableFuture<Void> saveChanges(ProfileData before, ProfileData after) {
        return save(after);
    }

    CompletableFuture<java.util.Map<UUID, Long>> revisions(Set<UUID> players);

    CompletableFuture<Set<UUID>> knownPlayerIds();

    CompletableFuture<Void> close();
}
