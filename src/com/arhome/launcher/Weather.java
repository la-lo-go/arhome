package com.arhome.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.util.Locale;

/**
 * Current weather for the top bar, with nothing to set up: the approximate location comes from the
 * public IP (ipwho.is, once a day) and the weather from Open-Meteo (every 30 min). Neither needs a key.
 */
final class Weather {
    private Weather() {}

    private static final long MAX_AGE = 30 * 60_000L, LOC_AGE = 24 * 3_600_000L, SHOW_FOR = 3 * 3_600_000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean busy;

    /** WMO weather code of the last reading, or -1 when there is none (or it is too old to show). */
    static int code(Context c) {
        SharedPreferences sp = Prefs.prefs(c);
        if (System.currentTimeMillis() - sp.getLong("wx_time", 0) > SHOW_FOR) return -1;
        return sp.getInt("wx_code", -1);
    }

    static int temp(Context c) { return Prefs.prefs(c).getInt("wx_temp", 0); }

    static boolean day(Context c) { return Prefs.prefs(c).getBoolean("wx_day", true); }

    static void refresh(Context ctx, final Runnable done) {
        final Context c = ctx.getApplicationContext();
        if (!Prefs.topWeather(c) || busy) return;
        final SharedPreferences sp = Prefs.prefs(c);
        final long now = System.currentTimeMillis();
        if (now - sp.getLong("wx_try", 0) < MAX_AGE) return;     // also limits retries when offline
        busy = true;
        sp.edit().putLong("wx_try", now).apply();
        Wallpapers.IO.execute(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                try {
                    if (now - sp.getLong("wx_loc_time", 0) > LOC_AGE || !sp.contains("wx_lat")) {
                        JSONObject j = new JSONObject(new String(Wallpapers.get("https://ipwho.is/?fields=success,latitude,longitude", false), "UTF-8"));
                        if (!j.optBoolean("success")) throw new Exception("no location");
                        sp.edit().putFloat("wx_lat", (float) j.getDouble("latitude")).putFloat("wx_lon", (float) j.getDouble("longitude"))
                                .putLong("wx_loc_time", now).apply();
                    }
                    String unit = "US".equals(Locale.getDefault().getCountry()) ? "&temperature_unit=fahrenheit" : "";
                    String url = String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f&current=temperature_2m,weather_code,is_day%s",
                            sp.getFloat("wx_lat", 0), sp.getFloat("wx_lon", 0), unit);
                    JSONObject cur = new JSONObject(new String(Wallpapers.get(url, false), "UTF-8")).getJSONObject("current");
                    sp.edit().putInt("wx_temp", (int) Math.round(cur.getDouble("temperature_2m")))
                            .putInt("wx_code", cur.getInt("weather_code"))
                            .putBoolean("wx_day", cur.optInt("is_day", 1) == 1)
                            .putLong("wx_time", now).apply();
                    ok = true;
                } catch (Exception e) {
                    android.util.Log.w("ARHome", "weather: " + e);
                }
                final boolean got = ok;
                MAIN.post(new Runnable() {
                    @Override public void run() { busy = false; if (got && done != null) done.run(); }
                });
            }
        });
    }

    /** Forget the reading so the next refresh fetches straight away (used when the option is turned on). */
    static void reset(Context c) { Prefs.prefs(c).edit().remove("wx_try").apply(); }

    /** 0 clear, 1 partly cloudy, 2 cloudy, 3 fog, 4 rain, 5 snow, 6 storm. */
    static int kind(int code) {
        if (code <= 0) return 0;
        if (code <= 2) return 1;
        if (code == 3) return 2;
        if (code == 45 || code == 48) return 3;
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return 5;
        if (code >= 95) return 6;
        return 4;
    }
}
