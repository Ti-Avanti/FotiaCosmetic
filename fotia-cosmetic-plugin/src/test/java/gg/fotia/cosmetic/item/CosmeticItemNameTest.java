package gg.fotia.cosmetic.item;

import gg.fotia.cosmetic.catalog.ItemSpec;
import gg.fotia.cosmetic.catalog.LocalizedText;
import gg.fotia.cosmetic.locale.LocaleManager;
import java.util.Map;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class CosmeticItemNameTest {
    @Test
    void inheritsTheConfiguredLocalizedIconNameForAnUnnamedWearable() {
        ItemSpec spec = mock(ItemSpec.class);
        when(spec.text()).thenReturn(LocalizedText.EMPTY);
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        when(item.getItemMeta()).thenReturn(meta);
        LocaleManager locales = mock(LocaleManager.class);
        Component parsed = Component.text("星辉帽子");
        when(locales.parse("<!i>&b星辉帽子")).thenReturn(parsed);
        ItemFactory factory = spy(new ItemFactory(mock(ItemSourceRegistry.class), locales, "zh_cn"));
        doReturn(Optional.of(item)).when(factory).build(spec, null);

        factory.build(spec, null, new LocalizedText(Map.of("zh_cn", "<!i>&b星辉帽子", "en_us", "Starlight"), Map.of()));

        verify(meta).displayName(parsed);
        verify(item).setItemMeta(meta);
        verify(meta, never()).lore(anyList());
    }

    @Test
    void preservesAnExplicitWearableNameAndItemsWithoutAFallbackName() {
        ItemSpec spec = mock(ItemSpec.class);
        ItemStack item = mock(ItemStack.class);
        ItemFactory factory = spy(new ItemFactory(mock(ItemSourceRegistry.class), mock(LocaleManager.class), "zh_cn"));
        doReturn(Optional.of(item)).when(factory).build(spec, null);
        when(spec.text()).thenReturn(new LocalizedText(Map.of("default", "专用穿戴名称"), Map.of()));
        factory.build(spec, null, new LocalizedText(Map.of("zh_cn", "图标名称"), Map.of()));
        when(spec.text()).thenReturn(LocalizedText.EMPTY);
        factory.build(spec, null, LocalizedText.EMPTY);
        verify(item, never()).getItemMeta();
    }
}
