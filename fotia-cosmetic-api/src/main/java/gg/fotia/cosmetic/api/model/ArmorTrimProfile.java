package gg.fotia.cosmetic.api.model;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 纹样全身解锁，四个盔甲部位独立选择纹样和材料。零表示永久有效。 */
public record ArmorTrimProfile(Map<String, Long> patterns, Map<CosmeticSlot, Selection> selections) {
    public static final List<CosmeticSlot> SLOTS = List.of(CosmeticSlot.HEAD, CosmeticSlot.CHEST, CosmeticSlot.LEGS, CosmeticSlot.FEET);
    public static final ArmorTrimProfile EMPTY = new ArmorTrimProfile(Map.of(), Map.of());

    public record Selection(String pattern, String material) {
        public Selection {
            Objects.requireNonNull(pattern);
            Objects.requireNonNull(material);
        }
    }

    public ArmorTrimProfile {
        patterns = Map.copyOf(patterns);
        selections = Map.copyOf(selections);
        if (!SLOTS.containsAll(selections.keySet())) throw new IllegalArgumentException("无效的盔甲纹饰部位");
    }

    public boolean owns(String pattern, long now) {
        Long expiry = patterns.get(pattern);
        return expiry != null && (expiry == 0 || expiry > now);
    }

    public ArmorTrimProfile grant(String pattern, long expiry, long now) {
        boolean active = owns(pattern, now);
        if (active && (patterns.get(pattern) == 0 || expiry != 0 && patterns.get(pattern) >= expiry)) return this;
        var owned = new HashMap<>(patterns);
        owned.put(pattern, expiry);
        return new ArmorTrimProfile(owned, active ? selections : withoutPattern(pattern));
    }

    public ArmorTrimProfile revoke(String pattern) {
        if (!patterns.containsKey(pattern)) return this;
        var owned = new HashMap<>(patterns);
        owned.remove(pattern);
        return new ArmorTrimProfile(owned, withoutPattern(pattern));
    }

    private Map<CosmeticSlot, Selection> withoutPattern(String pattern) {
        var selected = new HashMap<>(selections);
        selected.values().removeIf(value -> value.pattern().equals(pattern));
        return selected;
    }

    public ArmorTrimProfile select(CosmeticSlot slot, Selection value) {
        if (!SLOTS.contains(slot)) throw new IllegalArgumentException("无效的盔甲纹饰部位");
        if (Objects.equals(selections.get(slot), value)) return this;
        var selected = new EnumMap<CosmeticSlot, Selection>(CosmeticSlot.class);
        selected.putAll(selections);
        if (value == null) selected.remove(slot);
        else selected.put(slot, value);
        return new ArmorTrimProfile(patterns, selected);
    }
}
