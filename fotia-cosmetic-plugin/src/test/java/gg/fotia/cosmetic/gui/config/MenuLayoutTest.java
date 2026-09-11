package gg.fotia.cosmetic.gui.config;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MenuLayoutTest {
    @Test
    void returnsRoleSlotsInVisualOrder() {
        MenuLayout layout = MenuLayout.parse(List.of(
                "T##S##T##",
                "#SSSSSSS#"
        ));

        assertEquals(List.of(0, 6), layout.slots('T'));
        assertEquals(List.of(3, 10, 11, 12, 13, 14, 15, 16), layout.slots('S'));
        assertEquals(18, layout.size());
    }

    @Test
    void rejectsRowsThatAreNotExactlyNineSlotsWide() {
        assertThrows(IllegalArgumentException.class, () -> MenuLayout.parse(List.of("########")));
        assertThrows(IllegalArgumentException.class, () -> MenuLayout.parse(List.of("##########")));
    }
}
