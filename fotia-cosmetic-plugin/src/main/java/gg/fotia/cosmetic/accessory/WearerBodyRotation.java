package gg.fotia.cosmetic.accessory;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 复现本机玩家的原版躯干动画。横移、倒退以及刚登录时，服务器玩家的 bodyYaw 可能不同。 */
final class WearerBodyRotation {
    private final Map<UUID, LocalBody> players = new HashMap<>();
    private final Set<UUID> sampling = new HashSet<>();

    void start() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            players.put(player.getUniqueId(), new LocalBody(player, player.getLocation(), player.getBodyYaw()));
        }
    }

    void newPlayerModel(Player player, Location spawn) {
        players.put(player.getUniqueId(), new LocalBody(player, spawn, 0F));
        sampling.add(player.getUniqueId());
    }

    private LocalBody track(Player player) {
        var id = player.getUniqueId();
        var body = players.computeIfAbsent(id, ignored -> new LocalBody(player, player.getLocation(), player.getBodyYaw()));
        sampling.add(id);
        return body;
    }

    void wearing(Player player) {
        track(player).wearing = true;
    }

    void wearingBalloon(Player player) {
        track(player).balloon = true;
    }

    void balloonRemoved(UUID id) {
        var body = players.get(id);
        if (body != null) body.balloon = false;
    }

    void removed(UUID id) {
        var body = players.get(id);
        if (body != null) body.wearing = false;
    }

    void teleport(Player player, Location destination) {
        var turn = players.computeIfAbsent(player.getUniqueId(),
                ignored -> new LocalBody(player, destination, player.getBodyYaw()));
        turn.x = destination.getX();
        turn.z = destination.getZ();
        turn.sampled = false;
        sampling.add(player.getUniqueId());
    }

    void move(Player player, Location to) {
        var body = players.get(player.getUniqueId());
        if (body != null) {
            body.advance(to.getX(), to.getZ(), to.getYaw());
            body.sampled = true;
        }
    }

    void swing(Player player) {
        var turn = players.get(player.getUniqueId());
        if (turn == null) return;
        int duration = 6;
        var haste = player.getPotionEffect(PotionEffectType.HASTE);
        var fatigue = player.getPotionEffect(PotionEffectType.MINING_FATIGUE);
        if (haste != null) duration -= haste.getAmplifier() + 1;
        else if (fatigue != null) duration += (fatigue.getAmplifier() + 1) * 2;
        turn.swingTicks = Math.max(0, duration - 1);
        sampling.add(player.getUniqueId());
    }

    void tick() {
        // 未佩戴时由移动事件维护躯干角度，仅在重建模型、传送或挥手期间补采样。
        sampling.removeIf(id -> {
            var body = players.get(id);
            body.finishTick();
            return !body.wearing && !body.balloon && body.swingTicks == 0;
        });
    }

    float yaw(Player player) {
        var turn = players.get(player.getUniqueId());
        return turn == null ? player.getBodyYaw() : turn.yaw;
    }

    void forget(UUID id) {
        sampling.remove(id);
        players.remove(id);
    }

    void close() {
        sampling.clear();
        players.clear();
    }

    private static float wrap(float angle) {
        return Location.normalizeYaw(angle);
    }

    private static final class LocalBody {
        private final Player player;
        private double x, z;
        private float yaw, lastLook = Float.NaN;
        private int swingTicks;
        private boolean sampled;
        private boolean wearing, balloon;

        LocalBody(Player player, Location position, float initialYaw) {
            this.player = player;
            x = position.getX();
            z = position.getZ();
            yaw = initialYaw;
        }

        void finishTick() {
            double nextX = player.getX();
            double nextZ = player.getZ();
            float look = player.getYaw();
            if (!sampled || nextX != x || nextZ != z || look != lastLook) advance(nextX, nextZ, look);
            sampled = false;
        }

        void advance(double nextX, double nextZ, float look) {
            if (x == nextX && z == nextZ && look == lastLook && swingTicks == 0) return;
            double dx = nextX - x;
            double dz = nextZ - z;
            x = nextX;
            z = nextZ;
            lastLook = look;
            float target = yaw;
            if (swingTicks > 0) {
                target = look;
                swingTicks--;
            } else if (dx * dx + dz * dz > 0.0025D) {
                target = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90F;
                if (Math.abs(wrap(look - target)) > 95F) target += 180F;
            }
            // 与原版 LivingEntity 的步行转身和头部活动范围相同。范围内原地转头时躯干保持不动。
            yaw = wrap(yaw + 0.3F * wrap(target - yaw));
            float difference = wrap(look - yaw);
            yaw = wrap(yaw + difference - Math.clamp(difference, -50F, 50F));
        }
    }
}
