package com.arhome.launcher;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Is the Home button ours, and the first-run question that makes it so. */
final class HomeButton {
    private HomeButton() {}

    static boolean on(Context c) {
        ComponentName me = new ComponentName(c, HomeKeyService.class);
        AccessibilityManager am = (AccessibilityManager) c.getSystemService(Context.ACCESSIBILITY_SERVICE);
        for (AccessibilityServiceInfo i : am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
            ComponentName cn = ComponentName.unflattenFromString(i.getId());
            if (me.equals(cn)) return true;
        }
        return false;
    }

    /** Turns it on directly when adb granted WRITE_SECURE_SETTINGS, otherwise opens the system switch. */
    static void enable(Activity a) {
        if (Glasses.canWrite(a)) {
            BootReceiver.ensureHomeService(a);
            Toast.makeText(a, R.string.home_done, Toast.LENGTH_LONG).show();
            return;
        }
        Prefs.setHomePending(a, true);
        String me = new ComponentName(a, HomeKeyService.class).flattenToString();
        try {
            a.startActivity(new Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                    .putExtra(Intent.EXTRA_COMPONENT_NAME, me).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            try {
                a.startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception ignored) { return; }
        }
        Toast.makeText(a, R.string.home_turn_on_hint, Toast.LENGTH_LONG).show();
    }

    /** Called from onResume: confirms a switch the user just made in Settings. */
    static void checkPending(Activity a) {
        if (Prefs.homePending(a) && on(a)) {
            Prefs.setHomePending(a, false);
            Toast.makeText(a, R.string.home_done, Toast.LENGTH_LONG).show();
        }
    }

    /** First-run card over Home. Returns the view so the caller can remove it on BACK. */
    static View ask(final Activity a, final ViewGroup root, final View[] blocked, final Runnable onClose) {
        final FrameLayout scrim = new FrameLayout(a);
        scrim.setBackgroundColor(0xD9000000);
        scrim.setClickable(true);
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(a, 32);
        card.setPadding(p, p, p, Ui.dp(a, 26));
        card.setBackground(Ui.round(0xFF17171E, Ui.dp(a, 24)));
        TextView t = Ui.text(a, a.getString(R.string.home_q_title), 24, Ui.TEXT, true);
        card.addView(t);
        TextView s = Ui.text(a, a.getString(R.string.home_q_sub), 16, Ui.TEXT_DIM, false);
        s.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 26));
        s.setLineSpacing(0, 1.15f);
        card.addView(s);
        LinearLayout btns = new LinearLayout(a);
        btns.setGravity(Gravity.END);
        card.addView(btns, new LinearLayout.LayoutParams(-1, -2));
        for (View v : blocked) if (v instanceof ViewGroup) ((ViewGroup) v).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        final Runnable close = new Runnable() {
            @Override public void run() {
                Prefs.setHomeAsked(a, true);
                root.removeView(scrim);
                for (View v : blocked) if (v instanceof ViewGroup) ((ViewGroup) v).setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
                onClose.run();
            }
        };
        button(a, btns, a.getString(R.string.not_now), close);
        TextView yes = button(a, btns, a.getString(R.string.home_q_yes), new Runnable() {
            @Override public void run() { close.run(); enable(a); }
        });
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(Ui.dp(a, 560), -2, Gravity.CENTER);
        scrim.addView(card, cl);
        scrim.setTag(close);
        root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
        yes.requestFocus();
        return scrim;
    }

    private static TextView button(final Context c, LinearLayout row, String text, final Runnable r) {
        final TextView t = Ui.text(c, text, 16, Ui.TEXT, true);
        t.setPadding(Ui.dp(c, 22), Ui.dp(c, 10), Ui.dp(c, 22), Ui.dp(c, 10));
        t.setBackground(Ui.round(0x14FFFFFF, Ui.dp(c, 22)));
        t.setFocusable(true);
        t.setClickable(true);
        t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean f) {
                t.setBackground(Ui.round(f ? 0xE6E8E8EC : 0x14FFFFFF, Ui.dp(c, 22)));
                t.setTextColor(f ? 0xFF0B0B10 : Ui.TEXT);
            }
        });
        t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { r.run(); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = Ui.dp(c, 12);
        row.addView(t, lp);
        return t;
    }
}
