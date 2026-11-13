package gg.fotia.cosmetic.gui.config;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FutureUiFilterTemplatesTest {
    @Test void upgradePreservesCustomDimensionsAndOriginalControlsAndIsIdempotent() {
        var original = new ArrayList<Map<String, Object>>();
        for (String id : List.of("category_navigation", "toolbar", "selection_items", "paging")) original.add(new LinkedHashMap<>(Map.of("id", id)));
        var panel = new LinkedHashMap<String, Object>(Map.of("id", "selection_panel", "width", 414, "min-height", 387, "gap", 9, "children", original));
        assertTrue(FutureUiFilterTemplates.upgradePage(List.of(panel)));
        assertEquals(414, panel.get("width")); assertEquals(387, panel.get("min-height"));
        var children = (List<?>) panel.get("children");
        assertSame(original, ((Map<?, ?>) children.getFirst()).get("children"));
        assertEquals(9, ((Map<?, ?>) children.getFirst()).get("gap"));
        assertFalse(FutureUiFilterTemplates.upgradePage(List.of(panel)));
    }
    @Test void unknownCustomPanelIsLeftIntact() {
        var panel = new LinkedHashMap<String, Object>(Map.of("id", "selection_panel", "children", List.of(Map.of("id", "custom"))));
        var before = new LinkedHashMap<>(panel);
        assertFalse(FutureUiFilterTemplates.upgradePage(List.of(panel))); assertEquals(before, panel);
    }
}
