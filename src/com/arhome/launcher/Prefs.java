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

    static int bgMode(Context c) { return sp(c).getInt("bg_mode", Backdrop.BLACK); }
    static void setBgMode(Context c, int v) { sp(c).edit().putInt("bg_mode", v).apply(); }
    static int bgColor(Context c) { return sp(c).getInt("bg_color", 0xFF4C6EF5); }
    static void setBgColor(Context c, int v) { sp(c).edit().putInt("bg_color", v).apply(); }
    /** Where the picture's name shows on the home screen: 0 bottom left, 1 bottom right, 2 off. */
    static int capPos(Context c) { return sp(c).getInt("cap_pos", 0); }
    static void setCapPos(Context c, int v) { sp(c).edit().putInt("cap_pos", v).apply(); }
    /** Short picture name (no photographer credit) for the picture modes that have one, else "". */
    static String shortCaption(Context c, int mode) {
        if (mode != Backdrop.DAILY && mode != Backdrop.ART && mode != Backdrop.PINNED) return "";
        return wallCaption(c, mode).replaceAll("\\s*\\(©.*\\)\\s*$", "").trim();
    }
    static int bgDim(Context c) { return sp(c).getInt("bg_dim", 1); }
    static void setBgDim(Context c, int v) { sp(c).edit().putInt("bg_dim", v).apply(); }
    static boolean bgMotion(Context c) { return sp(c).getBoolean("bg_motion", true); }
    static void setBgMotion(Context c, boolean v) { sp(c).edit().putBoolean("bg_motion", v).apply(); }
    static long wallDay(Context c, int mode) { return sp(c).getLong("wall_day_" + mode, -1); }
    static String wallCaption(Context c, int mode) { return sp(c).getString("wall_cap_" + mode, ""); }
    static void setWall(Context c, int mode, long day, int pick, int count, String caption) {
        sp(c).edit().putLong("wall_day_" + mode, day).putInt("wall_got_" + mode, pick)
                .putInt("wall_count_" + mode, count).putString("wall_cap_" + mode, caption).apply();
    }
    /** Which picture the user picked: 0 = today's, 1 = the next one, ... */
    static int wallPick(Context c, int mode) { return sp(c).getInt("wall_pick_" + mode, 0); }
    static void setWallPick(Context c, int mode, int v) { sp(c).edit().putInt("wall_pick_" + mode, v).apply(); }
    static int wallGot(Context c, int mode) { return sp(c).getInt("wall_got_" + mode, -1); }
    static int wallCount(Context c, int mode) { return sp(c).getInt("wall_count_" + mode, mode == Backdrop.DAILY ? 8 : 72); }
    /** Vivid colour of the picture currently in front (0 = none / greyish). */
    static int bgDominant(Context c) { return sp(c).getInt("bg_dominant", 0); }
    static void setBgDominant(Context c, int v) { sp(c).edit().putInt("bg_dominant", v).apply(); }
    static void setWallCaption(Context c, int mode, String cap) { sp(c).edit().putString("wall_cap_" + mode, cap).apply(); }
    static int accentCustom(Context c) { return sp(c).getInt("accent_custom", 0xFF5CD3F2); }
    static void setAccentCustom(Context c, int v) { sp(c).edit().putInt("accent_custom", v).apply(); }
    static boolean glow(Context c) { return sp(c).getBoolean("glow", true); }
    static void setGlow(Context c, boolean v) { sp(c).edit().putBoolean("glow", v).apply(); }
    static boolean showClock(Context c) { return sp(c).getBoolean("show_clock", true); }
    static void setShowClock(Context c, boolean v) { sp(c).edit().putBoolean("show_clock", v).apply(); }
    static boolean topNet(Context c) { return sp(c).getBoolean("top_net", true); }
    static void setTopNet(Context c, boolean v) { sp(c).edit().putBoolean("top_net", v).apply(); }
    static boolean topBattery(Context c) { return sp(c).getBoolean("top_battery", true); }
    static void setTopBattery(Context c, boolean v) { sp(c).edit().putBoolean("top_battery", v).apply(); }
    static boolean topAudio(Context c) { return sp(c).getBoolean("top_audio", true); }
    static void setTopAudio(Context c, boolean v) { sp(c).edit().putBoolean("top_audio", v).apply(); }
    static boolean topWeather(Context c) { return sp(c).getBoolean("top_weather", false); }
    static void setTopWeather(Context c, boolean v) { sp(c).edit().putBoolean("top_weather", v).apply(); }
    /** Where the app row sits: 0 centre, 1 top, 2 bottom. */
    static int appsPos(Context c) { return sp(c).getInt("apps_pos", 0); }
    static void setAppsPos(Context c, int v) { sp(c).edit().putInt("apps_pos", v).apply(); }
    /** Status bar (clock, battery, network, settings): 0 top, 1 bottom, 2 hidden. */
    static int statusPos(Context c) { return sp(c).getInt("status_pos", 0); }
    static void setStatusPos(Context c, int v) { sp(c).edit().putInt("status_pos", v).apply(); }
    static SharedPreferences prefs(Context c) { return sp(c); }
    static boolean showDate(Context c) { return sp(c).getBoolean("show_date", true); }
    static void setShowDate(Context c, boolean v) { sp(c).edit().putBoolean("show_date", v).apply(); }
    static boolean showLabels(Context c) { return sp(c).getBoolean(LABELS, true); }

    /** "Use Google TV's own Home": AR Home stops intercepting HOME until it is opened again. */
    static boolean homeAsked(Context c) { return sp(c).getBoolean("home_asked", false); }
    static void setHomeAsked(Context c, boolean v) { sp(c).edit().putBoolean("home_asked", v).apply(); }
    static boolean homePending(Context c) { return sp(c).getBoolean("home_pending", false); }
    static void setHomePending(Context c, boolean v) { sp(c).edit().putBoolean("home_pending", v).apply(); }
    static boolean stockMode(Context c) { return sp(c).getBoolean("stock_mode", false); }

    static void setStockMode(Context c, boolean v) { sp(c).edit().putBoolean("stock_mode", v).commit(); }

    static void setShowLabels(Context c, boolean v) { sp(c).edit().putBoolean(LABELS, v).apply(); }

    /** Fixed warning levels, highest first. */
    static final int[] BATT_LEVELS = {15, 5};

    static boolean lowBatteryOn(Context c) { return sp(c).getBoolean("low_batt_on", true); }

    static void setLowBatteryOn(Context c, boolean v) { sp(c).edit().putBoolean("low_batt_on", v).putInt("low_batt_warned", 0).apply(); }

    /** Levels to warn at; empty = warnings off. */
    static int[] lowBatteryLevels(Context c) { return lowBatteryOn(c) ? BATT_LEVELS : new int[0]; }

    static boolean contains(int[] a, int v) { for (int x : a) if (x == v) return true; return false; }

    static final String[] TILES = {"wifi", "audio", "bt", "timer", "idle", "saver"};

    /** Quick-panel tile order (all known keys, user order first). */
    static List<String> tileOrder(Context c) {
        List<String> out = new ArrayList<>();
        for (String k : sp(c).getString("tile_order", "").split(","))
            if (Arrays.asList(TILES).contains(k) && !out.contains(k)) out.add(k);
        for (String k : TILES) if (!out.contains(k)) out.add(k);
        return out;
    }

    static void setTileOrder(Context c, List<String> keys) {
        StringBuilder b = new StringBuilder();
        for (String k : keys) { if (b.length() > 0) b.append(','); b.append(k); }
        sp(c).edit().putString("tile_order", b.toString()).apply();
    }

    static int ringStyle(Context c) { return sp(c).getInt("ring_style", 0); }

    static void setRingStyle(Context c, int v) { sp(c).edit().putInt("ring_style", v).apply(); }
}
