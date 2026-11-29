package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.gui.config.MenuConfig;
import gg.fotia.cosmetic.gui.config.TrimMenuConfig;
import java.util.*;

/** 为新增控件寻找可用槽位；保留服主现有的两级导航和操作按钮。 */
final class TrimMenuLayout {
    private final Map<String,List<Integer>> placed = new LinkedHashMap<>();
    final List<Integer> entries;

    TrimMenuLayout(MenuConfig menu, TrimMenuConfig controls, boolean trimming) {
        var occupied = new HashSet<>(menu.navigation().categorySlots());
        menu.buttons().forEach(button -> occupied.addAll(button.slots()));
        var content = new ArrayList<>(menu.contentSlots());
        for (var key : List.of("sets", "trims", "apply")) {
            if (key.equals("apply") && !trimming) continue;
            var slots = new ArrayList<Integer>();
            for (int requested : controls.buttons().get(key).slots()) {
                int actual = requested;
                if (actual < 18 || actual >= menu.size() || occupied.contains(actual)
                        || content.size() == 1 && content.contains(actual)) {
                    actual = -1;
                    for (int i = menu.size() - 1; i >= 18; i--)
                        if (!occupied.contains(i) && !content.contains(i)) { actual = i; break; }
                    if (actual < 0 && content.size() > 1) actual = content.getLast();
                }
                if (actual >= 0 && occupied.add(actual)) { slots.add(actual); content.remove(Integer.valueOf(actual)); }
            }
            placed.put(key, slots);
        }
        if (trimming) {
            var headers = new HashSet<Integer>();
            for (var key : List.of("head", "chest", "legs", "feet")) {
                var slots = new ArrayList<Integer>();
                for (int requested : controls.buttons().get(key).slots()) {
                    int actual = requested;
                    if (actual < 18 || actual >= menu.size() || occupied.contains(actual)
                            || content.size() == 1 && content.contains(actual)) {
                        actual = -1;
                        for (int i = 18; i < menu.size(); i++) {
                            if (!occupied.contains(i) && !content.contains(i)) { actual = i; break; }
                        }
                        if (actual < 0 && content.size() > 1) actual = content.getFirst();
                    }
                    if (actual < 0) break;
                    occupied.add(actual);
                    slots.add(actual);
                    content.remove(Integer.valueOf(actual));
                    headers.add(actual / 9);
                }
                placed.put(key, slots);
            }
            if (content.stream().anyMatch(slot -> !headers.contains(slot / 9)))
                content.removeIf(slot -> headers.contains(slot / 9));
        }
        entries = List.copyOf(content);
    }

    List<Integer> slots(String key) { return placed.getOrDefault(key, List.of()); }
}
