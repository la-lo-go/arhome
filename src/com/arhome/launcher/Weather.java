package com.arhome.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

import java.util.Locale;

/**
 * Current weather next to the clock, with nothing to set up: the approximate location comes from the
 * public IP (ipwho.is, once a day) unless a city was picked (Open-Meteo geocoding), and the weather from
 * Open-Meteo (every 30 min). None of them needs a key.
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
                    boolean manual = sp.getBoolean("wx_manual", false);
                    if (!manual && (now - sp.getLong("wx_loc_time", 0) > LOC_AGE || !sp.contains("wx_lat") || !sp.contains("wx_auto_city"))) {
                        JSONObject j = new JSONObject(new String(Wallpapers.get("https://ipwho.is/?fields=success,latitude,longitude,city", false), "UTF-8"));
                        if (!j.optBoolean("success")) throw new Exception("no location");
                        sp.edit().putFloat("wx_lat", (float) j.getDouble("latitude")).putFloat("wx_lon", (float) j.getDouble("longitude"))
                                .putString("wx_auto_city", j.optString("city", "")).putLong("wx_loc_time", now).apply();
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

    static boolean manual(Context c) { return Prefs.prefs(c).getBoolean("wx_manual", false); }

    static String manualCity(Context c) { return Prefs.prefs(c).getString("wx_city", ""); }

    static String autoCity(Context c) { return Prefs.prefs(c).getString("wx_auto_city", ""); }

    /** Subtitle for the Location row: the chosen city, or "Automatic · <city from the IP>". */
    static String placeLabel(Context c) {
        if (manual(c)) return manualCity(c);
        String a = autoCity(c), auto = c.getString(R.string.wx_loc_auto);
        return a.isEmpty() ? auto : auto + " \u00B7 " + a;
    }

    static final class Place {
        final String name, region;
        final double lat, lon;
        Place(String name, String region, double lat, double lon) { this.name = name; this.region = region; this.lat = lat; this.lon = lon; }
    }

    interface Results { void done(List<Place> found); }   // null on a network error

    /** City search with Open-Meteo's geocoding API (no key). */
    static void search(Context c, final String query, final Results cb) {
        final String lang = Locale.getDefault().getLanguage();
        Wallpapers.IO.execute(new Runnable() {
            @Override public void run() {
                List<Place> out = null;
                try {
                    String url = "https://geocoding-api.open-meteo.com/v1/search?count=6&format=json&language=" + lang
                            + "&name=" + URLEncoder.encode(query, "UTF-8");
                    JSONObject j = new JSONObject(new String(Wallpapers.get(url, false), "UTF-8"));
                    JSONArray a = j.optJSONArray("results");
                    out = new ArrayList<>();
                    for (int i = 0; a != null && i < a.length(); i++) {
                        JSONObject p = a.getJSONObject(i);
                        StringBuilder reg = new StringBuilder();
                        for (String k : new String[]{"admin1", "country"}) {
                            String v = p.optString(k, "");
                            if (v.isEmpty() || reg.indexOf(v) >= 0 || v.equals(p.optString("name"))) continue;
                            if (reg.length() > 0) reg.append(", ");
                            reg.append(v);
                        }
                        out.add(new Place(p.getString("name"), reg.toString(), p.getDouble("latitude"), p.getDouble("longitude")));
                    }
                } catch (Exception e) {
                    android.util.Log.w("ARHome", "geocoding: " + e);
                }
                final List<Place> res = out;
                MAIN.post(new Runnable() { @Override public void run() { cb.done(res); } });
            }
        });
    }

    static void setManual(Context c, Place p) {
        Prefs.prefs(c).edit().putBoolean("wx_manual", true).putString("wx_city", p.name)
                .putFloat("wx_lat", (float) p.lat).putFloat("wx_lon", (float) p.lon)
                .remove("wx_time").remove("wx_try").apply();
    }

    static void setAuto(Context c) {
        Prefs.prefs(c).edit().putBoolean("wx_manual", false).remove("wx_loc_time").remove("wx_lat")
                .remove("wx_time").remove("wx_try").apply();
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
