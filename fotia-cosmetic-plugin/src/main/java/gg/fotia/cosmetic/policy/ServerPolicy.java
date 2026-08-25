package gg.fotia.cosmetic.policy;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public record ServerPolicy(PolicyLayer layer, Map<String, PolicyLayer> worlds) {
    public ServerPolicy {
        LinkedHashMap<String, PolicyLayer> normalized = new LinkedHashMap<>();
        worlds.forEach((name, value) -> normalized.put(name.toLowerCase(Locale.ROOT), value));
        worlds = Map.copyOf(normalized);
    }
}
