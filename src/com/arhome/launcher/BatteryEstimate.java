package com.arhome.launcher;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Rough time-left estimate for the pack. Anchors at the level when discharging started and
 * extrapolates the observed drain; until there's enough data it assumes the spec's ~5 h 15 min.
 */
final class BatteryEstimate {
    private static final long MIN_SPAN_MS = 6 * 60_000L;
    private static final int FULL_MINUTES = 315;

    private BatteryEstimate() {}

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("arhome", 0); }

    static void sample(Context c, int level, boolean charging) {
        SharedPreferences s = sp(c);
        if (charging) {
            if (s.contains("est_t")) s.edit().remove("est_t").remove("est_l").apply();
            return;
        }
        long now = System.currentTimeMillis();
        int anchorL = s.getInt("est_l", -1);
        long anchorT = s.getLong("est_t", 0);
        // (re)anchor on first sample, after charging, or if the anchor is stale (device was off)
        if (anchorT == 0 || level > anchorL || now - anchorT > 12 * 3600_000L) {
            s.edit().putLong("est_t", now).putInt("est_l", level).apply();
        }
    }

    static int minutesLeft(Context c, int level) {
        SharedPreferences s = sp(c);
        int anchorL = s.getInt("est_l", -1);
        long anchorT = s.getLong("est_t", 0);
        long span = System.currentTimeMillis() - anchorT;
        int drop = anchorL - level;
        if (anchorT > 0 && drop >= 2 && span >= MIN_SPAN_MS) {
            double perMin = drop / (span / 60_000.0);
            return (int) Math.round(level / perMin);
        }
        return Math.round(FULL_MINUTES * level / 100f);
    }
}
