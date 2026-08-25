package gg.fotia.cosmetic.profile;

import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

public record ProfileHandle(PlayerProfile profile, @Nullable Player player, boolean cachedOnline) {
}
