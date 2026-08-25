package gg.fotia.cosmetic.api.event;

import gg.fotia.cosmetic.api.model.CosmeticTarget;
import gg.fotia.cosmetic.api.model.CosmeticView;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

public final class CosmeticSelectionChangeEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID playerId;
    private final Player player;
    private final CosmeticTarget target;
    private final CosmeticView previousCosmetic;
    private final CosmeticView nextCosmetic;
    private final SelectionAction action;
    private boolean cancelled;

    public CosmeticSelectionChangeEvent(
            UUID playerId,
            @Nullable Player player,
            CosmeticTarget target,
            @Nullable CosmeticView previousCosmetic,
            @Nullable CosmeticView nextCosmetic,
            SelectionAction action
    ) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.player = player;
        this.target = Objects.requireNonNull(target, "target");
        this.previousCosmetic = previousCosmetic;
        this.nextCosmetic = nextCosmetic;
        this.action = Objects.requireNonNull(action, "action");
    }

    public UUID playerId() {
        return playerId;
    }

    @Nullable
    public Player player() {
        return player;
    }

    public CosmeticTarget target() {
        return target;
    }

    @Nullable
    public CosmeticView previousCosmetic() {
        return previousCosmetic;
    }

    @Nullable
    public CosmeticView nextCosmetic() {
        return nextCosmetic;
    }

    public SelectionAction action() {
        return action;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
