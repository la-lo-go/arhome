package com.arhome.launcher;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Google TV forces its own launcher (launcherx) as HOME and some vendor firmwares block
 * `pm disable-user`, so we redirect instead: swallow the HOME key, and if the stock
 * launcher ever reaches the foreground (boot, apps firing a HOME intent) jump to ours.
 */
public class HomeKeyService extends AccessibilityService {
    private long lastLaunch;
    private LowBattery lowBattery;
    private static HomeKeyService instance;

    /** Testing only: show the low battery warning now. */
    static void demoLowBattery(int pct) {
        if (instance != null && instance.lowBattery != null) instance.lowBattery.demo(pct);
    }

    private void goHome() {
        long now = SystemClock.uptimeMillis();
        if (now - lastLaunch < 400) return;
        lastLaunch = now;
        Intent i = new Intent(this, HomeActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        try { startActivity(i); } catch (Exception ignored) {}
    }

    @Override protected boolean onKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_HOME && !Prefs.stockMode(this)) {
            if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) goHome();
            return true; // consume both down and up so launcherx never sees it
        }
        return false;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent ev) {
        if (Prefs.stockMode(this)) return;
        if (ev.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && ev.getPackageName() != null && Ui.stockHome(this).contentEquals(ev.getPackageName()) && !Ui.stockHome(this).isEmpty()) {
            goHome();
        }
    }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        if (lowBattery == null) { lowBattery = new LowBattery(this); lowBattery.start(); }
        if (!Prefs.stockMode(this)) goHome(); // at boot the stock launcher comes up first
    }

    /** Switch to the stock Google TV Home; opening AR Home again switches back. */
    static void openStock(android.content.Context c) {
        Prefs.setStockMode(c, true);
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(Ui.stockHome(c))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(i); } catch (Exception e) {
            Prefs.setStockMode(c, false);
        }
    }

    @Override public void onDestroy() {
        if (lowBattery != null) lowBattery.stop();
        instance = null;
        super.onDestroy();
    }

    @Override public void onInterrupt() {}
}
