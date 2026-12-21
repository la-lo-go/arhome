package com.arhome.launcher;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** All TV apps. Hold OK (or press Menu) on an app for: open, add/remove from Home, app info. */
public class AppsActivity extends GridActivity {
    @Override String title() { return getString(R.string.apps_title); }
    @Override String hint() { return getString(R.string.hold_hint); }

    private TextView editBtn;
    private View upBtn, lastTop;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout.LayoutParams ul = new FrameLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 26), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        ul.topMargin = Ui.dp(this, 56);   // centred on the header, between the title and Edit
        ((ViewGroup) findViewById(android.R.id.content)).addView(upArrow(), ul);
        editBtn = headerButton(getString(R.string.edit_home), new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(AppsActivity.this, PickerActivity.class));
                finish();
            }
        }, true);
        refreshBadges();
    }

    /** Small up chevron at the top centre: back to Home (mirror of Home's "All apps" arrow). */
    private View upArrow() {
        final FrameLayout b = new FrameLayout(this);
        upBtn = b;
        final IconView ic = new IconView(this, IconView.UP);
        ic.setColor(Ui.TEXT_DIM);
        b.addView(ic, new FrameLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24), Gravity.CENTER));
        b.setBackground(Ui.round(0x14FFFFFF, Ui.dp(this, 17)));
        b.setFocusable(true);
        b.setClickable(true);
        b.setContentDescription(getString(R.string.back_home));
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        b.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int code, KeyEvent e) {
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT && editBtn != null) {
                    if (e.getAction() == KeyEvent.ACTION_DOWN) editBtn.requestFocus();
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && lastTop != null) {
                    if (e.getAction() == KeyEvent.ACTION_DOWN) lastTop.requestFocus();   // back to the app you left
                    return true;
                }
                if (code != KeyEvent.KEYCODE_DPAD_UP) return false;
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) finish();
                return true;
            }
        });
        b.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean f) {
                b.setBackground(Ui.round(f ? 0xE6E8E8EC : 0x14FFFFFF, Ui.dp(AppsActivity.this, 17)));
                ic.setColor(f ? 0xFF0B0B10 : Ui.TEXT_DIM);
            }
        });
        return b;
    }

    /** UP on the top row goes Home; RIGHT from the top-right app reaches "Edit Home apps". */
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        View f = getCurrentFocus();
        int idx = -1;
        for (int i = 0; i < cellList.size() && i < PER_ROW; i++) if (cellList.get(i).card == f) idx = i;
        if (idx >= 0) {
            int code = e.getKeyCode();
            boolean last = idx == PER_ROW - 1 || idx == cellList.size() - 1;
            if (code == KeyEvent.KEYCODE_DPAD_UP) {   // like Home: first the arrow, UP again closes
                if (e.getAction() == KeyEvent.ACTION_DOWN && upBtn != null) { lastTop = f; upBtn.requestFocus(); }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT && last && editBtn != null) {
                if (e.getAction() == KeyEvent.ACTION_DOWN) editBtn.requestFocus();
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    @Override protected void onResume() {
        super.onResume();
        refreshBadges();
    }

    /** Small dot on apps that are already on Home. */
    private void refreshBadges() {
        List<String> pins = Prefs.pins(this);
        for (Cell c : cellList) {
            boolean on = pins.contains(c.pkg);
            c.badge.setVisibility(on ? View.VISIBLE : View.GONE);
            c.badge.setBackground(Ui.badge(this, null));
        }
    }

    private void launch(Cell c) {
        Intent it = Ui.launchIntent(this, c.pkg);
        if (it == null && Ui.SAVER.equals(c.pkg)) return;
        if (it == null) it = new Intent(Intent.ACTION_MAIN).setComponent(Ui.cn(c.ri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(it); } catch (Exception ignored) {}
    }

    @Override void onCellClick(Cell c) { launch(c); }

    @Override void onCellLongClick(final Cell c) {
        final List<String> pins = Prefs.pins(this);
        final boolean onHome = pins.contains(c.pkg);
        showMenu(c, new int[]{IconView.OPEN, onHome ? IconView.MINUS : IconView.PLUS, IconView.INFO}, new String[]{
                getString(R.string.open),
                getString(onHome ? R.string.remove : R.string.add_to_home),
                getString(R.string.app_info)
        }, new Runnable[]{
                new Runnable() { @Override public void run() { launch(c); } },
                new Runnable() {
                    @Override public void run() {
                        if (onHome) pins.remove(c.pkg); else pins.add(c.pkg);
                        Prefs.setPins(AppsActivity.this, pins);
                        refreshBadges();
                        Toast.makeText(AppsActivity.this, onHome ? R.string.removed : R.string.added, Toast.LENGTH_SHORT).show();
                    }
                },
                new Runnable() {
                    @Override public void run() {
                        try {
                            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.pkg)));
                        } catch (Exception ignored) {}
                    }
                }
        });
    }
}
