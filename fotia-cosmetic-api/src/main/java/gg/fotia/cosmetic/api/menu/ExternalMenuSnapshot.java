package gg.fotia.cosmetic.api.menu;

import java.util.List;

public record ExternalMenuSnapshot(boolean ready, List<ExternalMenuEntry> entries) {
    public ExternalMenuSnapshot { entries = List.copyOf(entries); }
    public static ExternalMenuSnapshot unavailable() { return new ExternalMenuSnapshot(false, List.of()); }
}
