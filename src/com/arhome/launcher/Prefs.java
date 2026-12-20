package com.arhome.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Pinned apps (ordered) and display options. */
final class Prefs {
    private static final String FILE = "arhome";
    private static final String PINS = "pins";
    private static final String LABELS = "show_labels";

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static List<String> pins(Context c) {
        String s = sp(c).getString(PINS, "");
        List<String> out = new ArrayList<>();
        if (s.isEmpty()) return out;
        for (String p : s.split(",")) if (!p.trim().isEmpty() && !out.contains(p.trim())) out.add(p.trim());
        return out;
    }

    static void setPins(Context c, List<String> pins) {
        StringBuilder b = new StringBuilder();
        for (String p : pins) { if (b.length() > 0) b.append(','); b.append(p); }
        sp(c).edit().putString(PINS, b.toString()).apply();
    }

    static void setPins(Context c, String csv) {
        setPins(c, new ArrayList<>(Arrays.asList(csv.split(","))));
    }

    /** Lowest low-battery level already warned about (0 = none since the last charge). */
    static int lowBatteryWarned(Context c) { return sp(c).getInt("low_batt_warned", 0); }

    static void setLowBatteryWarned(Context c, int v) { sp(c).edit().putInt("low_batt_warned", v).apply(); }

    static int accent(Context c) { return sp(c).getInt("accent", Ui.DEFAULT_ACCENT); }

    static void setAccent(Context c, int i) { sp(c).edit().putInt("accent", i).apply(); }

    static boolean showLabels(Context c) { return sp(c).getBoolean(LABELS, true); }

    /** "Use Google TV's own Home": AR Home stops intercepting HOME until it is opened again. */
    static boolean stockMode(Context c) { return sp(c).getBoolean("stock_mode", false); }

    static void setStockMode(Context c, boolean v) { sp(c).edit().putBoolean("stock_mode", v).commit(); }

    static void setShowLabels(Context c, boolean v) { sp(c).edit().putBoolean(LABELS, v).apply(); }
}
