package com.arhome.launcher;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

/** Sleep now / sleep timer. Uses DevicePolicyManager.lockNow(), which turns the screen off. */
public class SleepReceiver extends BroadcastReceiver {
    static final int[] OPTIONS_MIN = {0, 20, 30, 45, 60, 90, 120};
    private static final String PREF = "sleep_at_elapsed";

    static boolean available(Context c) {
        DevicePolicyManager dpm = (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
        return dpm.isAdminActive(new ComponentName(c, AdminReceiver.class));
    }

    static void sleepNow(Context c) {
        cancel(c);
        if (!available(c)) return;
        ((DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE)).lockNow();
    }

    private static PendingIntent pi(Context c) {
        return PendingIntent.getBroadcast(c, 1, new Intent(c, SleepReceiver.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void schedule(Context c, int minutes) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.cancel(pi(c));
        if (minutes <= 0) { cancel(c); return; }
        long at = SystemClock.elapsedRealtime() + minutes * 60_000L;
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi(c));
        c.getSharedPreferences("arhome", 0).edit().putLong(PREF, at).apply();
    }

    static void cancel(Context c) {
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(pi(c));
        c.getSharedPreferences("arhome", 0).edit().remove(PREF).apply();
    }

    /** Minutes left on the timer, or 0 if none. */
    static int minutesLeft(Context c) {
        long at = c.getSharedPreferences("arhome", 0).getLong(PREF, 0);
        long left = at - SystemClock.elapsedRealtime();
        return left > 0 ? (int) Math.ceil(left / 60_000.0) : 0;
    }

    @Override public void onReceive(Context c, Intent i) { sleepNow(c); }
}
