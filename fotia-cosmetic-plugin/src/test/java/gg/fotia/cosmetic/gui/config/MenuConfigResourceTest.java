package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.item.ItemSource;
import gg.fotia.cosmetic.item.ItemSourceRegistry;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MenuConfigResourceTest {
    @Test
    void mainMenuUsesTheSharedCharacterLayoutConvention() throws Exception {
        MenuConfig menu = new MenuConfigLoader(resource("menus/main.yml"), sources()).load();

        assertEquals(54, menu.size());
        assertEquals(7, menu.categories().size());
        assertEquals(8, menu.weaponMenu().slot());
        assertEquals(List.of(10, 11, 12, 13, 14, 15, 16), menu.contentSlots().subList(0, 7));
        assertEquals(28, menu.contentSlots().size());
        assertEquals(45, menu.controls().previous().slot());
        assertEquals(53, menu.controls().next().slot());
    }

    @Test
    void weaponMenuPaginatesSevenTopRowTypesSeparatelyFromOwnedSkins() throws Exception {
        WeaponMenuConfig menu = new WeaponMenuConfigLoader(resource("menus/weapons.yml"), sources()).load();

        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7), menu.weaponTypeSlots());
        assertEquals(9, menu.weaponTabs().size());
        assertEquals(28, menu.contentSlots().size());
        assertEquals(0, menu.controls().weaponPrevious().slot());
        assertEquals(8, menu.controls().weaponNext().slot());
        assertEquals(45, menu.controls().previous().slot());
        assertEquals(48, menu.controls().back().slot());
        assertEquals(53, menu.controls().next().slot());
    }

    private File resource(String path) throws URISyntaxException {
        URL resource = getClass().getClassLoader().getResource(path);
        if (resource == null) {
            throw new IllegalStateException("Missing test resource: " + path);
        }
        return new File(resource.toURI());
    }

    private ItemSourceRegistry sources() {
        ItemSourceRegistry registry = mock(ItemSourceRegistry.class);
        ItemSource source = mock(ItemSource.class);
        when(source.valid(anyString())).thenReturn(true);
        when(registry.source(any())).thenReturn(Optional.of(source));
        return registry;
    }
}
