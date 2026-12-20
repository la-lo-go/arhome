package com.arhome.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.text.TextUtils;

/** Re-enables the Home-button service if Android dropped it (e.g. after a force-stop). */
public class BootReceiver extends BroadcastReceiver {
    static void ensureHomeService(Context c) {
        if (!Glasses.canWrite(c)) return;
        String me = c.getPackageName() + "/" + HomeKeyService.class.getName();
        String cur = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (cur != null && cur.contains(me)) return;
        String next = TextUtils.isEmpty(cur) ? me : cur + ":" + me;
        try {
            Settings.Secure.putString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, next);
            Settings.Secure.putInt(c.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 1);
        } catch (SecurityException ignored) {}
    }

    @Override public void onReceive(Context c, Intent i) { ensureHomeService(c); }
}
