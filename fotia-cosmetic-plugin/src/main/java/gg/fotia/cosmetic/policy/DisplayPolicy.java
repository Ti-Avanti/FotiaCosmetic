package gg.fotia.cosmetic.policy;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.WeaponType;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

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
