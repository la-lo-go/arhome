package com.arhome.launcher;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;

/**
 * RayNeo glasses on the SEI/RayNeo Pocket TV: the vendor serial service mirrors the glasses
 * (over USB) into Settings.Global and applies any change written back to these keys.
 * Writing requires WRITE_SECURE_SETTINGS, granted once over ADB.
 */
final class Glasses {
    static final String BRIGHTNESS = "glass_luminance";
    static final String BRIGHTNESS_MAX = "glass_luminance_lv_num";
    static final String VOLUME = "glass_volume";
    static final String VOLUME_MAX = "glass_volume_lv_num";
    static final String EYE = "glass_eye_protection_enabled";
    static final String EYE_SUPPORTED = "glass_eye_protection_supported";
    static final String QUIET = "glass_quiet_mode_enabled";
    static final String QUIET_SUPPORTED = "glass_quiet_mode_supported";

    private Glasses() {}

    static boolean present(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), "rayneo_is_rayneo_glass", 0) == 1;
    }

    static String model(Context c) {
        String m = Settings.Global.getString(c.getContentResolver(), "glass_model");
        return m == null || m.isEmpty() ? "RayNeo" : "RayNeo " + m;
    }

    static boolean canWrite(Context c) {
        return c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED;
    }

    static int get(Context c, String key, int def) {
        return Settings.Global.getInt(c.getContentResolver(), key, def);
    }

    static boolean set(Context c, String key, int v) {
        try {
            return Settings.Global.putInt(c.getContentResolver(), key, v);
        } catch (SecurityException e) {
            return false;
        }
    }

    /** Pocket TV pack battery, from its MCU. Returns -1 if not available. */
    static int battery(ContentResolver cr) { return Settings.Global.getInt(cr, "battery", -1); }

    static boolean charging(ContentResolver cr) { return Settings.Global.getInt(cr, "battery_discharging", 1) == 0; }
}
