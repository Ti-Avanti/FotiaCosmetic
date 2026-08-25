package gg.fotia.cosmetic.api.event;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

public final class CosmeticProfileLoadedEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final PlayerCosmeticSnapshot snapshot;

    public CosmeticProfileLoadedEvent(Player player, PlayerCosmeticSnapshot snapshot) {
        this.player = Objects.requireNonNull(player, "player");
        this.snapshot = Objects.requireNonNull(snapshot, "snapshot");
    }

    public Player player() {
        return player;
    }

    public PlayerCosmeticSnapshot snapshot() {
        return snapshot;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
