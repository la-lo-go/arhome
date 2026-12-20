package com.arhome.launcher;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Toast;

import java.util.List;

/** All TV apps. Hold OK (or press Menu) on an app for: open, add/remove from Home, app info. */
public class AppsActivity extends GridActivity {
    @Override String title() { return getString(R.string.apps_title); }
    @Override String hint() { return getString(R.string.hold_hint); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        headerButton(getString(R.string.edit_home), new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(AppsActivity.this, PickerActivity.class));
                finish();
            }
        }, true);
        refreshBadges();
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
