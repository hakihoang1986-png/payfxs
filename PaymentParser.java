package com.payfx;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Plain Java: turns a chat line into a payment. */
public final class PaymentParser {
    // Change these numbers to move the tiers.
    public static final long SIDE_MIN = 10_000_000L;        // 10M
    public static final long NUKE_MIN = 1_000_000_000L;     // 1B
    public static final long VOLCANO_MIN = 10_000_000_000L; // 10B

    public enum Tier { NONE, SIDE, NUKE, VOLCANO }

    public record Payment(String name, long amount, String shown) {}

    // Must match the WHOLE line, so someone typing "Bob paid you $10B" in chat does not count.
    private static final Pattern PAID = Pattern.compile(
            "^(\\.?[A-Za-z0-9_]{1,16}) paid you \\$\\s?([0-9][0-9,]*(?:\\.[0-9]+)?)\\s?([KMBTkmbt])?\\.?$");

    private static final Pattern AMOUNT = Pattern.compile(
            "^\\$?([0-9][0-9,]*(?:\\.[0-9]+)?)([KMBTkmbt])?$");

    private PaymentParser() {}

    public static Payment parse(String line) {
        if (line == null) return null;
        String clean = line.replaceAll("\u00a7.", "").trim();
        Matcher m = PAID.matcher(clean);
        if (!m.matches()) return null;
        long amount = toNumber(m.group(2), m.group(3));
        String suffix = m.group(3) == null ? "" : m.group(3).toUpperCase(Locale.ROOT);
        return new Payment(m.group(1), amount, "$" + m.group(2) + suffix);
    }

    /** For the test command: "10m", "1b", "$10B". Returns -1 if unreadable. */
    public static long parseAmount(String text) {
        Matcher m = AMOUNT.matcher(text.trim());
        return m.matches() ? toNumber(m.group(1), m.group(2)) : -1;
    }

    private static long toNumber(String digits, String suffix) {
        BigDecimal value = new BigDecimal(digits.replace(",", ""));
        if (suffix != null) {
            int zeros = switch (suffix.toUpperCase(Locale.ROOT)) {
                case "K" -> 3;
                case "M" -> 6;
                case "B" -> 9;
                default -> 12;
            };
            value = value.movePointRight(zeros);
        }
        return value.min(BigDecimal.valueOf(Long.MAX_VALUE)).longValue();
    }

    public static Tier tierFor(long amount) {
        if (amount >= VOLCANO_MIN) return Tier.VOLCANO;
        if (amount >= NUKE_MIN) return Tier.NUKE;
        if (amount >= SIDE_MIN) return Tier.SIDE;
        return Tier.NONE;
    }
}
