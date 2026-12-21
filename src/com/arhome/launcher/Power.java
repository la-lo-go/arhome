package com.arhome.launcher;

import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.content.res.XmlResourceParser;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/**
 * Idle behaviour on Android TV:
 *  - screen_off_timeout (System): idle time before the screensaver starts, or before the screen turns off if there is none
 *  - sleep_timeout (Secure): idle time before the device turns off (-1 = never); it also caps screen_off_timeout
 * Video apps keep the screen on while playing, so none of this interrupts a film.
 */
final class Power {
    private static final String SLEEP = "sleep_timeout";
    private static final String SAVER_ON = "screensaver_enabled";
    private static final String SAVER = "screensaver_components";
    static final int NEVER = 0;

    private Power() {}

    static boolean canWrite(Context c) { return Settings.System.canWrite(c) && Glasses.canWrite(c); }

    private static int screenOffMin(ContentResolver cr) {
        int ms = Settings.System.getInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, 600000);
        return ms <= 0 || ms >= Integer.MAX_VALUE / 2 ? NEVER : Math.max(1, ms / 60000);
    }

    private static void setScreenOff(ContentResolver cr, int min) {
        Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, min == NEVER ? Integer.MAX_VALUE : min * 60000);
    }

    private static int sleepMin(ContentResolver cr) {
        int ms = Settings.Secure.getInt(cr, SLEEP, -1);
        return ms <= 0 ? NEVER : Math.max(1, ms / 60000);
    }

    /** Minutes of inactivity before the device turns off (NEVER = 0). */
    static int idleOff(Context c) {
        ContentResolver cr = c.getContentResolver();
        if (saverEnabled(c)) return sleepMin(cr);
        int a = screenOffMin(cr), b = sleepMin(cr);
        if (a == NEVER) return b;
        return b == NEVER ? a : Math.min(a, b);
    }

    static void setIdleOff(Context c, int min) {
        ContentResolver cr = c.getContentResolver();
        Settings.Secure.putInt(cr, SLEEP, min == NEVER ? -1 : min * 60000);
        if (!saverEnabled(c)) setScreenOff(cr, min);
        else if (min != NEVER && saverDelay(c) >= min) setScreenOff(cr, Math.max(1, min / 2));
    }

    // ---------- screensaver ----------

    static boolean saverEnabled(Context c) {
        return Settings.Secure.getInt(c.getContentResolver(), SAVER_ON, 0) == 1 && saver(c) != null;
    }

    static ComponentName saver(Context c) {
        String s = Settings.Secure.getString(c.getContentResolver(), SAVER);
        if (s == null || s.isEmpty()) return null;
        return ComponentName.unflattenFromString(s.split(",")[0]);
    }

    /** Minutes of inactivity before the screensaver starts. */
    static int saverDelay(Context c) { return screenOffMin(c.getContentResolver()); }

    static void setSaverDelay(Context c, int min) {
        ContentResolver cr = c.getContentResolver();
        int off = sleepMin(cr);
        if (off != NEVER && off <= min) Settings.Secure.putInt(cr, SLEEP, (min + 30) * 60000); // keep "turn off" after it
        setScreenOff(cr, min);
    }

    static void setSaver(Context c, ComponentName cn) {
        ContentResolver cr = c.getContentResolver();
        int off = idleOff(c);
        if (cn == null) {
            Settings.Secure.putInt(cr, SAVER_ON, 0);
            Settings.Secure.putInt(cr, "screensaver_activate_on_sleep", 0);
            setScreenOff(cr, off);          // no screensaver: the screen simply turns off when idle
            return;
        }
        Settings.Secure.putString(cr, SAVER, cn.flattenToString());
        Settings.Secure.putInt(cr, SAVER_ON, 1);
        // without this Android only dreams when docked: an idle timeout would just turn the screen off
        Settings.Secure.putInt(cr, "screensaver_activate_on_sleep", 1);
        int delay = off == NEVER ? 10 : Math.max(1, Math.min(10, off / 2));
        if (saverDelay(c) == NEVER || (off != NEVER && saverDelay(c) >= off)) setScreenOff(cr, delay);
        Settings.Secure.putInt(cr, SLEEP, off == NEVER ? -1 : off * 60000);
    }

    /**
     * "Start now": apps can't start a dream directly (that needs a system permission), so the idle
     * timeout is dropped to Android's minimum (~10 s) and restored as soon as the dream starts.
     */
    static void startSaverSoon(Context ctx) {
        final Context c = ctx.getApplicationContext();
        final ContentResolver cr = c.getContentResolver();
        final android.content.SharedPreferences sp = c.getSharedPreferences("arhome", Context.MODE_PRIVATE);
        if (!sp.contains("saver_restore_ms"))
            sp.edit().putInt("saver_restore_ms", Settings.System.getInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, 300000)).commit();
        Settings.Secure.putInt(cr, "screensaver_activate_on_sleep", 1);
        Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, 10000);
        final android.content.BroadcastReceiver[] rx = new android.content.BroadcastReceiver[1];
        final Runnable restore = new Runnable() {
            @Override public void run() {
                restoreAfterStart(c);
                try { c.unregisterReceiver(rx[0]); } catch (Exception ignored) {}
            }
        };
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        rx[0] = new android.content.BroadcastReceiver() {
            @Override public void onReceive(Context x, Intent i) { h.removeCallbacks(restore); restore.run(); }
        };
        c.registerReceiver(rx[0], new android.content.IntentFilter(Intent.ACTION_DREAMING_STARTED));
        h.postDelayed(restore, 40000); // the user kept using the remote: give up and restore
    }

    /** Puts back the idle timeout changed by startSaverSoon() (also called on resume, in case we were killed). */
    static void restoreAfterStart(Context c) {
        android.content.SharedPreferences sp = c.getSharedPreferences("arhome", Context.MODE_PRIVATE);
        if (!sp.contains("saver_restore_ms")) return;
        Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, sp.getInt("saver_restore_ms", 300000));
        sp.edit().remove("saver_restore_ms").commit();
    }

    /** Installed screensavers (DreamService), Google's Ambient mode first. */
    static List<ServiceInfo> savers(Context c) {
        List<ServiceInfo> out = new ArrayList<>();
        for (ResolveInfo ri : c.getPackageManager().queryIntentServices(
                new Intent("android.service.dreams.DreamService"), PackageManager.GET_META_DATA)) {
            if (ri.serviceInfo == null || !ri.serviceInfo.applicationInfo.enabled) continue;
            if ((ri.serviceInfo.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SUSPENDED) != 0) continue;
            if (ri.serviceInfo.packageName.startsWith("org.jellyfin")) continue; // needs its own server setup
            if (ri.serviceInfo.packageName.equals("com.google.android.apps.tv.dreamx")) out.add(0, ri.serviceInfo);
            else out.add(ri.serviceInfo);
        }
        return out;
    }

    static String saverName(Context c, ServiceInfo si) {
        if (si.packageName.equals("com.google.android.apps.tv.dreamx")) return c.getString(R.string.saver_ambient);
        if (si.packageName.equals(c.getPackageName())) return c.getString(R.string.saver_backdrop);
        if (si.packageName.equals("com.android.dreams.basic")) return c.getString(R.string.saver_colors);
        CharSequence app = si.applicationInfo.loadLabel(c.getPackageManager());
        return app.toString();
    }

    static String saverDesc(Context c, ServiceInfo si) {
        if (si.packageName.equals("com.google.android.apps.tv.dreamx")) return c.getString(R.string.saver_ambient_sub);
        if (si.packageName.equals(c.getPackageName())) return c.getString(R.string.saver_backdrop_sub);
        return null;
    }

    /** The screensaver's own settings screen (metadata, then known/fallback entry points). */
    static Intent saverSettings(Context c, ServiceInfo si) {
        Intent i = saverSettingsFromMeta(c, si);
        if (i != null) return i;
        Intent[] tries = {
                new Intent("dreamx.two.panel.SETTINGS").setPackage(si.packageName),   // Google Ambient
                new Intent(Intent.ACTION_APPLICATION_PREFERENCES).setPackage(si.packageName)};
        for (Intent t : tries) {
            t.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (t.resolveActivity(c.getPackageManager()) != null) return t;
        }
        return null;
    }

    private static Intent saverSettingsFromMeta(Context c, ServiceInfo si) {
        try (XmlResourceParser x = si.loadXmlMetaData(c.getPackageManager(), "android.service.dream")) {
            if (x == null) return null;
            int t;
            while ((t = x.next()) != XmlResourceParser.END_DOCUMENT) {
                if (t != XmlResourceParser.START_TAG) continue;
                String a = x.getAttributeValue("http://schemas.android.com/apk/res/android", "settingsActivity");
                if (a == null) continue;
                ComponentName cn = a.contains("/") ? ComponentName.unflattenFromString(a)
                        : new ComponentName(si.packageName, a.startsWith(".") ? si.packageName + a : a);
                Intent i = new Intent().setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                return i.resolveActivity(c.getPackageManager()) != null ? i : null;
            }
        } catch (Exception ignored) {}
        return null;
    }
}
