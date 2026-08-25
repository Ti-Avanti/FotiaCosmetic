package gg.fotia.cosmetic.api.event;

import gg.fotia.cosmetic.api.model.CosmeticView;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class CosmeticOwnershipChangedEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID playerId;
    private final Player player;
    private final CosmeticView cosmetic;
    private final OwnershipAction action;
    private final Instant expiresAt;

    public CosmeticOwnershipChangedEvent(
            UUID playerId,
            @Nullable Player player,
            CosmeticView cosmetic,
            OwnershipAction action
    ) {
        this(playerId, player, cosmetic, action, null);
    }

    public CosmeticOwnershipChangedEvent(
            UUID playerId,
            @Nullable Player player,
            CosmeticView cosmetic,
            OwnershipAction action,
            @Nullable Instant expiresAt
    ) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.player = player;
        this.cosmetic = Objects.requireNonNull(cosmetic, "cosmetic");
        this.action = Objects.requireNonNull(action, "action");
        this.expiresAt = expiresAt;
    }

    public UUID playerId() {
        return playerId;
    }

    @Nullable
    public Player player() {
        return player;
    }

    public CosmeticView cosmetic() {
        return cosmetic;
    }

    public OwnershipAction action() {
        return action;
    }

    @Nullable
    public Instant expiresAt() {
        return expiresAt;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
