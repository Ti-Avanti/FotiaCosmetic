package gg.fotia.cosmetic.policy;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.api.model.WeaponType;
import org.bukkit.Material;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class DisplayPolicy {
    private final PolicyLayer global;
    private final Map<String, ServerPolicy> servers;

    public DisplayPolicy(PolicyLayer global, Map<String, ServerPolicy> servers) {
        this.global = global;
        LinkedHashMap<String, ServerPolicy> normalized = new LinkedHashMap<>();
        servers.forEach((name, policy) -> normalized.put(name.toLowerCase(Locale.ROOT), policy));
        this.servers = Map.copyOf(normalized);
    }

    public RenderMode mode(String serverId, String worldName, CosmeticSlot slot) {
        RenderMode resolved = global.slots().get(slot);
        ServerPolicy server = servers.get(normalize(serverId));
        if (server == null) {
            return resolved;
        }
        resolved = server.layer().slots().getOrDefault(slot, resolved);
        PolicyLayer world = server.worlds().get(normalize(worldName));
        return world == null ? resolved : world.slots().getOrDefault(slot, resolved);
    }

    public RenderMode weaponMode(String serverId, String worldName, WeaponType weaponType) {
        RenderMode resolved = global.weapons().get(weaponType);
        ServerPolicy server = servers.get(normalize(serverId));
        if (server == null) {
            return resolved;
        }
        resolved = server.layer().weapons().getOrDefault(weaponType, resolved);
        PolicyLayer world = server.worlds().get(normalize(worldName));
        return world == null ? resolved : world.weapons().getOrDefault(weaponType, resolved);
    }

    /** 传奇专属皮肤在武器交付时绑定，普通武器的渲染模式仅用于材质分类。 */
    public RenderMode weaponMode(String serverId, String worldName, WeaponTarget target) {
        return target.itemScoped() ? RenderMode.ACTUAL : weaponMode(serverId, worldName, target.weaponType());
    }

    /** 未配置表示仅沿用皮肤本身的兼容材质；显式空列表表示该类型全部隐藏。 */
    public Optional<Set<Material>> weaponMaterials(String serverId, String worldName, WeaponType type) {
        Set<Material> allowed = global.weaponMaterials().get(type);
        ServerPolicy server = servers.get(normalize(serverId));
        if (server != null) {
            allowed = server.layer().weaponMaterials().getOrDefault(type, allowed);
            PolicyLayer world = server.worlds().get(normalize(worldName));
            if (world != null) allowed = world.weaponMaterials().getOrDefault(type, allowed);
        }
        return Optional.ofNullable(allowed);
    }

    public boolean mayUseActual(CosmeticSlot slot) {
        if (global.slots().get(slot) == RenderMode.ACTUAL) {
            return true;
        }
        for (ServerPolicy server : servers.values()) {
            if (server.layer().slots().get(slot) == RenderMode.ACTUAL) {
                return true;
            }
            for (PolicyLayer world : server.worlds().values()) {
                if (world.slots().get(slot) == RenderMode.ACTUAL) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean mayUseActual(WeaponType weaponType) {
        if (global.weapons().get(weaponType) == RenderMode.ACTUAL) {
            return true;
        }
        for (ServerPolicy server : servers.values()) {
            if (server.layer().weapons().get(weaponType) == RenderMode.ACTUAL) {
                return true;
            }
            for (PolicyLayer world : server.worlds().values()) {
                if (world.weapons().get(weaponType) == RenderMode.ACTUAL) {
                    return true;
                }
            }
        }
        return false;
    }

    public PolicyLayer global() {
        return global;
    }

    private String normalize(String input) {
        return input == null ? "" : input.toLowerCase(Locale.ROOT);
    }
}
