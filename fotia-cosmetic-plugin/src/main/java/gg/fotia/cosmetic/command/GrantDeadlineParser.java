package gg.fotia.cosmetic.command;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class GrantDeadlineParser {
    private static final Pattern DURATION_SEGMENT = Pattern.compile("(\\d+)([smhdw])");

    private GrantDeadlineParser() {
    }

    public static Optional<Deadline> parse(String raw, long nowEpochMillis) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String trimmed = raw.trim();
        String normalized = trimmed.toLowerCase(Locale.ROOT);
        if (normalized.equals("permanent") || normalized.equals("forever") || normalized.equals("永久")) {
            return Optional.of(Deadline.permanent());
        }

        try {
            long epochMillis = Instant.parse(trimmed).toEpochMilli();
            return epochMillis > nowEpochMillis
                    ? Optional.of(new Deadline(epochMillis, trimmed))
                    : Optional.empty();
        } catch (DateTimeParseException | ArithmeticException ignored) {
            // 继续尝试紧凑时长格式，例如 1d12h。
        }

        Matcher matcher = DURATION_SEGMENT.matcher(normalized);
        int cursor = 0;
        long durationMillis = 0L;
        try {
            while (matcher.find()) {
                if (matcher.start() != cursor) {
                    return Optional.empty();
                }
                long amount = Long.parseLong(matcher.group(1));
                long unitMillis = switch (matcher.group(2)) {
                    case "s" -> 1_000L;
                    case "m" -> 60_000L;
                    case "h" -> 3_600_000L;
                    case "d" -> 86_400_000L;
                    case "w" -> 604_800_000L;
                    default -> throw new IllegalStateException("未知时长单位");
                };
                durationMillis = Math.addExact(durationMillis, Math.multiplyExact(amount, unitMillis));
                cursor = matcher.end();
            }
            if (cursor != normalized.length() || durationMillis <= 0L) {
                return Optional.empty();
            }
            return Optional.of(new Deadline(Math.addExact(nowEpochMillis, durationMillis), trimmed));
        } catch (ArithmeticException | NumberFormatException exception) {
            return Optional.empty();
        }
    }

    public record Deadline(long expiresAtEpochMillis, String input) {
        public Deadline {
            if (expiresAtEpochMillis < 0L) {
                throw new IllegalArgumentException("expiresAtEpochMillis 不能小于 0");
            }
        }

        public static Deadline permanent() {
            return new Deadline(0L, "permanent");
        }

        public boolean permanentGrant() {
            return expiresAtEpochMillis == 0L;
        }

        public Instant expiresAt() {
            if (permanentGrant()) {
                throw new IllegalStateException("永久所有权没有到期时间");
            }
            return Instant.ofEpochMilli(expiresAtEpochMillis);
        }
    }
}
