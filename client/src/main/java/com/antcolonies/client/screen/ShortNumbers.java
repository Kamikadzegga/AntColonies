package com.antcolonies.client.screen;

import java.util.Locale;

/** Numbers short enough for the Formicarium's tiles and bars. */
public final class ShortNumbers {
    private ShortNumbers() {}

    /** A number in at most five characters, never cut: "9999", "11.1k", "117k", "1.2M"; the unit is picked after rounding. */
    public static String compact(double value) {
        if (value >= 9_950_000_000.0) {
            return String.format(Locale.ROOT, "%.0fG", value / 1_000_000_000);
        }
        if (value >= 999_500_000) {
            return String.format(Locale.ROOT, "%.1fG", value / 1_000_000_000);
        }
        if (value >= 9_950_000) {
            return String.format(Locale.ROOT, "%.0fM", value / 1_000_000);
        }
        if (value >= 999_500) {
            return String.format(Locale.ROOT, "%.1fM", value / 1_000_000);
        }
        if (value >= 99_950) {
            return String.format(Locale.ROOT, "%.0fk", value / 1000);
        }
        if (value >= 10_000) {
            return String.format(Locale.ROOT, "%.1fk", value / 1000);
        }
        return String.valueOf(Math.round(value));
    }
}
