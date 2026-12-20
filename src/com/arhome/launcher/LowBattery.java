package com.arhome.launcher;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.database.ContentObserver;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Low battery warnings for the pack, shown over any app (as an accessibility overlay, so no extra
 * permission is needed). Warns once at 15 % and once at 5 % while discharging (can be switched off); plugging in resets it.
 */
final class LowBattery {
    private static final long SHOW_MS = 7000;

    private final AccessibilityService svc;
    private final Handler h = new Handler(Looper.getMainLooper());
    private View shown;
    private final ContentObserver obs;

    LowBattery(AccessibilityService s) {
        svc = s;
        obs = new ContentObserver(h) {
            @Override public void onChange(boolean self) { check(); }
        };
    }

    void start() {
        svc.getContentResolver().registerContentObserver(Settings.Global.getUriFor("battery"), false, obs);
        svc.getContentResolver().registerContentObserver(Settings.Global.getUriFor("battery_discharging"), false, obs);
        check();
    }

    void stop() {
        svc.getContentResolver().unregisterContentObserver(obs);
        hide();
    }

    private void check() {
        int b = Glasses.battery(svc.getContentResolver());
        if (b < 0) return;                                   // no pack battery on this device
        int warned = Prefs.lowBatteryWarned(svc);
        int[] levels = Prefs.lowBatteryLevels(svc);
        if (Glasses.charging(svc.getContentResolver()) || levels.length == 0 || b > levels[0] + 3) {
            if (warned != 0) Prefs.setLowBatteryWarned(svc, 0);
            if (Glasses.charging(svc.getContentResolver())) hide();
            return;
        }
        int level = 0;
        for (int l : levels) if (b <= l) level = l;          // lowest threshold reached
        if (level == 0 || (warned != 0 && level >= warned)) return;
        Prefs.setLowBatteryWarned(svc, level);
        show(b);
    }

    void demo(int pct) { show(pct); }

    private void show(int pct) {
        hide();
        Context c = svc;
        boolean critical = pct <= 5;
        int col = critical ? 0xFFFF5A5A : 0xFFFFC145;
        // deliberately plain: one line, like a system toast
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(Ui.dp(c, 16), Ui.dp(c, 9), Ui.dp(c, 20), Ui.dp(c, 9));
        box.setBackground(Ui.round(0xF0202026, Ui.dp(c, 22)));
        IconView icon = new IconView(c, IconView.BATTERY);
        icon.setColor(col);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22));
        il.rightMargin = Ui.dp(c, 10);
        box.addView(icon, il);
        box.addView(Ui.text(c, c.getString(R.string.low_batt_title, pct), 15, Ui.TEXT, false));

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = Ui.dp(c, 40);                                 // inside the sharp area of the glasses
        try {
            ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).addView(box, lp);
        } catch (Exception e) { return; }
        shown = box;
        box.setAlpha(0f);
        box.setTranslationY(-Ui.dp(c, 16));
        box.animate().alpha(1f).translationY(0).setDuration(260).start();
        h.postDelayed(new Runnable() { @Override public void run() { fadeOut(); } }, SHOW_MS);
    }

    private void fadeOut() {
        final View v = shown;
        if (v == null) return;
        v.animate().alpha(0f).setDuration(300).withEndAction(new Runnable() {
            @Override public void run() { if (shown == v) hide(); }
        }).start();
    }

    private void hide() {
        h.removeCallbacksAndMessages(null);
        if (shown == null) return;
        try { ((WindowManager) svc.getSystemService(Context.WINDOW_SERVICE)).removeView(shown); } catch (Exception ignored) {}
        shown = null;
    }
}
