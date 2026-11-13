package gg.fotia.cosmetic.gui.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MenuUiOptionsTest {
    @Test
    void presentationIsIndependentFromWindowSizeAndHasNativeResolutionDefaults() {
        var ui=MenuUiOptions.parse(new YamlConfiguration(),"fotiacosmetic/wardrobe");
        assertEquals(12,ui.standard().presentation().pageSize(false));
        assertEquals(24,ui.standard().presentation().pageSize(true));
        assertEquals(6,ui.compact().presentation().pageSize(false));
        assertEquals(24,ui.compact().presentation().pageSize(true));
        assertEquals(new MenuUiOptions.PreviewSize(192,189),ui.standard().preview());
        assertEquals(new MenuUiOptions.PreviewSize(144,180),ui.compact().preview());
    }

    @Test
    void capacitiesViewAndResolutionReadConfiguration() throws Exception {
        var yaml=new YamlConfiguration();
        yaml.loadFromString("futureui:\n  page-size: 9\n  default-view: grid\n  grid-page-size: 18\n  preview-width: 180\n  preview-height: 180\n  compact:\n    cards-page-size: 3\n    default-view: cards\n");
        var ui=MenuUiOptions.parse(yaml,"wardrobe");
        assertEquals(9,ui.standard().presentation().pageSize(false));
        assertEquals(18,ui.standard().presentation().pageSize(true));
        assertTrue(ui.standard().presentation().gridByDefault());
        assertEquals(3,ui.compact().presentation().pageSize(false));
        assertFalse(ui.compact().presentation().gridByDefault());
        assertEquals(new MenuUiOptions.PreviewSize(180,180),ui.standard().preview());
    }

    @Test
    void rejectsResolutionBeyondRasterBudget() {
        var yaml=new YamlConfiguration();yaml.set("futureui.preview-width",193);
        assertThrows(IllegalArgumentException.class,()->MenuUiOptions.parse(yaml,"wardrobe"));
    }
}
