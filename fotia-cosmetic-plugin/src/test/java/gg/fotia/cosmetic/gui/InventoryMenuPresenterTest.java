package gg.fotia.cosmetic.gui;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerOpenWindow;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class InventoryMenuPresenterTest {
    private PacketEventsAPI<?> previous;
    @BeforeEach void initializePacketCodec() {
        previous = PacketEvents.getAPI();
        var api = mock(PacketEventsAPI.class, RETURNS_DEEP_STUBS);
        when(api.getServerManager().getVersion()).thenReturn(ServerVersion.V_1_21_11);
        PacketEvents.setAPI(api);
    }
    @AfterEach void restorePacketCodec() { PacketEvents.setAPI(previous); }

    @Test void switchingSectionsPreservesTitleFontsInsideExistingWindow() {
        var id = UUID.randomUUID();
        var original = new CosmeticMenuHolder(id, MenuState.main("head"));
        var inventory = mock(Inventory.class);
        original.inventory(inventory);
        original.renderedTitle(Component.text("Wardrobe"));
        when(inventory.getHolder()).thenReturn(original);
        when(inventory.getSize()).thenReturn(54);
        var rendered = new CosmeticMenuHolder(id, MenuState.main("head").withSection(MenuView.EFFECTS));
        var next = mock(Inventory.class); rendered.inventory(next);
        when(next.getHolder()).thenReturn(rendered); when(next.getSize()).thenReturn(54);
        var title = Component.text("\uE001").font(Key.key("fotia:menu_background"))
                .color(TextColor.color(0x12ABCD))
                .append(Component.text("\uE002").font(Key.key("fotia:spacing")))
                .append(Component.text("Effects").font(Key.key("minecraft:default")));
        rendered.renderedTitle(title);
        var view = mock(InventoryView.class); when(view.getTopInventory()).thenReturn(inventory);
        var player = mock(Player.class); when(player.getUniqueId()).thenReturn(id);
        when(player.getOpenInventory()).thenReturn(view);
        var receivedTitle = new AtomicReference<Component>();
        doAnswer(call -> {
            receivedTitle.set(LegacyComponentSerializer.legacySection().deserialize(call.getArgument(0)));
            return null;
        }).when(view).setTitle(anyString());

        var sentPacket = new AtomicReference<WrapperPlayServerOpenWindow>();
        var titles = new MenuTitlePackets((viewer, packet) -> {
            receivedTitle.set(packet.getTitle()); sentPacket.set(packet);
        });
        titles.opened(id, 17, 5);
        new InventoryMenuPresenter(titles).show(player, next);

        assertNotNull(receivedTitle.get());
        assertEquals(title.font(), receivedTitle.get().font(), "刷新标题必须保留背景字体");
        assertEquals(title, receivedTitle.get(), "嵌套字体、字符与 RGB 颜色必须完整保留");
        verify(player, never()).openInventory(any(Inventory.class));
        verify(view, never()).setTitle(anyString());
        verify(player).updateInventory();
        assertEquals(17, sentPacket.get().getContainerId());
        assertEquals(5, sentPacket.get().getType());
        assertSame(inventory, original.getInventory());
    }

    @Test void fontOnlyChangeRefreshesTitleWithoutOpeningAnotherWindow() {
        var before = Component.text("\uE001").font(Key.key("fotia:old_background"));
        var after = before.font(Key.key("fotia:new_background"));
        var fixture = fixture(before, after);
        var received = new AtomicReference<Component>();
        var titles = new MenuTitlePackets((player, packet) -> received.set(packet.getTitle()));
        titles.opened(fixture.player().getUniqueId(), 8, 5);

        new InventoryMenuPresenter(titles).show(fixture.player(), fixture.next());

        assertEquals(after, received.get());
        verify(fixture.player(), never()).openInventory(any(Inventory.class));
    }

    @Test void unchangedTitleUpdatesContentsWithoutSendingAnOpenPacket() {
        var title = Component.text("\uE001").font(Key.key("fotia:background"));
        var fixture = fixture(title, title);
        var item = mock(org.bukkit.inventory.ItemStack.class);
        when(fixture.next().getItem(18)).thenReturn(item);
        var titles = new MenuTitlePackets((player, packet) -> fail("相同标题不应重发窗口包"));

        new InventoryMenuPresenter(titles).show(fixture.player(), fixture.next());

        verify(fixture.current()).setItem(18, item);
        verify(fixture.player(), never()).updateInventory();
        verify(fixture.player(), never()).openInventory(any(Inventory.class));
    }

    @Test void missingOrForgottenWindowFallsBackToOpeningTheComponentInventory() {
        var title = Component.text("\uE001").font(Key.key("fotia:background"));
        var fixture = fixture(Component.empty(), title);
        var titles = new MenuTitlePackets((player, packet) -> fail("不能使用已经关闭的窗口 ID"));
        titles.opened(fixture.player().getUniqueId(), 12, 5);
        titles.forget(fixture.player().getUniqueId());

        new InventoryMenuPresenter(titles).show(fixture.player(), fixture.next());

        verify(fixture.player()).openInventory(fixture.next());
        verify(fixture.player().getOpenInventory(), never()).setTitle(anyString());
        assertEquals(title, ((CosmeticMenuHolder) fixture.next().getHolder()).renderedTitle());
    }

    private Fixture fixture(Component before, Component after) {
        var id = UUID.randomUUID();
        var current = mock(Inventory.class);
        var original = new CosmeticMenuHolder(id, MenuState.main("head"));
        original.inventory(current); original.renderedTitle(before);
        when(current.getHolder()).thenReturn(original); when(current.getSize()).thenReturn(54);
        var next = mock(Inventory.class);
        var rendered = new CosmeticMenuHolder(id, MenuState.main("head").withSection(MenuView.EFFECTS));
        rendered.inventory(next); rendered.renderedTitle(after);
        when(next.getHolder()).thenReturn(rendered); when(next.getSize()).thenReturn(54);
        var view = mock(InventoryView.class); when(view.getTopInventory()).thenReturn(current);
        var player = mock(Player.class); when(player.getUniqueId()).thenReturn(id);
        when(player.getOpenInventory()).thenReturn(view);
        return new Fixture(player, current, next);
    }

    private record Fixture(Player player, Inventory current, Inventory next) { }
}
