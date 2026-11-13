package gg.fotia.cosmetic.api.menu;

import java.util.List;

public record ExternalMenuSnapshot(boolean ready, List<ExternalMenuEntry> entries, boolean ownedOnly) {
    public ExternalMenuSnapshot { entries = List.copyOf(entries); }
    public ExternalMenuSnapshot(boolean ready, List<ExternalMenuEntry> entries) { this(ready, entries, false); }
    public static ExternalMenuSnapshot unavailable() { return new ExternalMenuSnapshot(false, List.of()); }
}
