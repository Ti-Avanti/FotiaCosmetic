package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.*;
import gg.fotia.cosmetic.catalog.CosmeticCatalog;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.MenuConfig;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FutureUiCosmeticSelectionTest {
    private final ContentSnapshot content = mock(ContentSnapshot.class);
    private final CosmeticCatalog catalog = mock(CosmeticCatalog.class);
    private final MenuConfig menu = mock(MenuConfig.class);
    private final SlotTarget head = new SlotTarget(CosmeticSlot.HEAD);
    private final PlayerCosmeticSnapshot profile = new PlayerCosmeticSnapshot(UUID.randomUUID(),
            Set.of("worn"), Map.of(), Map.of(CosmeticSlot.HEAD, "worn"), Map.of());
    private final FutureUiCosmeticSession session = new FutureUiCosmeticSession(
            MenuState.main("head").withOwnership(OwnershipFilter.ALL), "wardrobe", false);

    @BeforeEach
    void setup() {
        when(content.menu()).thenReturn(menu);
        when(content.catalog()).thenReturn(catalog);
        when(menu.showUnowned()).thenReturn(true);
        when(menu.categories()).thenReturn(Map.of("head", new MenuConfig.Category("head", 0, "slot:head", null, null)));
        var worn = definition("worn", head, true);
        var locked = definition("locked", head, true);
        var removed = definition("removed", head, false);
        definition("other", new SlotTarget(CosmeticSlot.CHEST), true);
        when(catalog.forTarget(head)).thenReturn(List.of(worn, locked, removed));
    }

    @Test
    void unownedTryOnDoesNotChangeEquipmentOrOwnershipAndCanBeReset() {
        assertEquals("worn", FutureUiCosmeticSelection.focused(content, profile, session).orElseThrow().id());
        assertTrue(FutureUiCosmeticSelection.preview(content, profile, session, "locked"));
        assertEquals("locked", FutureUiCosmeticSelection.focused(content, profile, session).orElseThrow().id());
        assertEquals(Set.of("worn"), profile.ownedCosmetics());
        assertEquals("worn", CosmeticMenuData.selected(profile, head));
        session.focused = "";
        assertEquals("worn", FutureUiCosmeticSelection.focused(content, profile, session).orElseThrow().id());
    }

    @Test
    void rejectsUnavailableOtherCategoryAndFilteredOutItems() {
        for (String id : List.of("removed", "other", "missing"))
            assertFalse(FutureUiCosmeticSelection.preview(content, profile, session, id));
        session.state = session.state.withOwnership(OwnershipFilter.OWNED);
        assertFalse(FutureUiCosmeticSelection.preview(content, profile, session, "locked"));
        when(menu.showUnowned()).thenReturn(false);
        session.state = session.state.withOwnership(OwnershipFilter.ALL);
        assertFalse(FutureUiCosmeticSelection.preview(content, profile, session, "locked"));
        assertEquals("", session.focused);
    }

    @Test
    void staleFocusFromAnotherCategoryDoesNotLeakIntoPreview() {
        session.focused = "other";
        assertTrue(FutureUiCosmeticSelection.focused(content, profile, session).isEmpty());
        session.focused = "removed";
        assertTrue(FutureUiCosmeticSelection.focused(content, profile, session).isEmpty());
    }

    private CosmeticDefinition definition(String id, CosmeticTarget target, boolean obtainable) {
        var definition = mock(CosmeticDefinition.class);
        when(definition.id()).thenReturn(id);
        when(definition.target()).thenReturn(target);
        when(definition.obtainable()).thenReturn(obtainable);
        when(catalog.find(id)).thenReturn(Optional.of(definition));
        return definition;
    }
}
