package gg.fotia.cosmetic.item;

import gg.fotia.cosmetic.catalog.ItemSourceType;
import gg.fotia.cosmetic.catalog.ItemSpec;
import gg.fotia.cosmetic.locale.LocaleManager;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ItemFactoryServerCarrierTest {
    @Test
    void preservesSourceSpecificServerIdentityForActualWeaponCarrier() {
        ItemStack visual = mock(ItemStack.class);
        ItemStack serverCarrier = mock(ItemStack.class);
        ItemSource source = new ItemSource() {
            @Override
            public boolean valid(String id) {
                return true;
            }

            @Override
            public Optional<ItemStack> build(String id, @Nullable Player player) {
                return Optional.empty();
            }

            @Override
            public ItemStack prepareServerCarrier(String id, ItemStack rendered) {
                return id.equals("weapons:poseidon") && rendered == visual ? serverCarrier : rendered;
            }
        };

        ItemSourceRegistry sources = mock(ItemSourceRegistry.class);
        when(sources.source(ItemSourceType.CRAFTENGINE)).thenReturn(Optional.of(source));
        ItemSpec spec = mock(ItemSpec.class);
        when(spec.source()).thenReturn(ItemSourceType.CRAFTENGINE);
        when(spec.id()).thenReturn("weapons:poseidon");

        ItemFactory factory = new ItemFactory(sources, mock(LocaleManager.class), "zh_cn");

        assertSame(serverCarrier, factory.prepareServerCarrier(spec, visual));
    }
}
