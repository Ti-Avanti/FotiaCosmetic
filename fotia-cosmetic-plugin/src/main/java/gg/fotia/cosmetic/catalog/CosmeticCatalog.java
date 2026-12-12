package gg.fotia.cosmetic.catalog;

import gg.fotia.cosmetic.api.model.CosmeticTarget;
import gg.fotia.cosmetic.api.model.CosmeticView;

import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

public final class CosmeticCatalog {
    private final Map<String, CosmeticDefinition> definitions;
    private final Map<CosmeticTarget, List<CosmeticDefinition>> byTarget;
    private final List<CosmeticView> views;
    private final java.util.Set<String> weaponItemIds;

    public CosmeticCatalog(Collection<CosmeticDefinition> definitions) {
        LinkedHashMap<String, CosmeticDefinition> byId = new LinkedHashMap<>();
        definitions.stream()
                .sorted(Comparator.comparingInt(CosmeticDefinition::sortOrder)
                        .thenComparing(CosmeticDefinition::id))
                .forEach(definition -> {
                    if (byId.putIfAbsent(definition.id(), definition) != null) {
                        throw new IllegalArgumentException("重复的时装 id：" + definition.id());
                    }
                });
        this.definitions = Collections.unmodifiableMap(new LinkedHashMap<>(byId));
        this.byTarget = byId.values().stream()
                .collect(Collectors.groupingBy(CosmeticDefinition::target, Collectors.toUnmodifiableList()));
        this.views = byId.values().stream().map(CosmeticDefinition::view).toList();
        this.weaponItemIds = byId.values().stream().map(CosmeticDefinition::target)
                .filter(gg.fotia.cosmetic.api.model.WeaponTarget.class::isInstance)
                .map(gg.fotia.cosmetic.api.model.WeaponTarget.class::cast)
                .filter(gg.fotia.cosmetic.api.model.WeaponTarget::itemScoped)
                .map(gg.fotia.cosmetic.api.model.WeaponTarget::itemId).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    public Optional<CosmeticDefinition> find(String id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(definitions.get(id.toLowerCase(Locale.ROOT)));
    }

    public Collection<CosmeticDefinition> definitions() {
        return definitions.values();
    }

    public boolean hasWeaponItem(String itemId) { return itemId != null && weaponItemIds.contains(itemId); }

    public List<CosmeticView> views() {
        return views;
    }

    public List<CosmeticDefinition> forTarget(CosmeticTarget target) {
        return byTarget.getOrDefault(target, List.of());
    }
}
