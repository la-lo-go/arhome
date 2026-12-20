package com.arhome.launcher;

import android.os.Bundle;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Multi-select of installed apps for the Home row; selection order = display order. */
public class PickerActivity extends GridActivity {
    private final List<String> selected = new ArrayList<>();

    @Override String title() { return getString(R.string.picker_title); }
    @Override String hint() { return getString(R.string.picker_hint); }

    @Override protected void onCreate(Bundle b) {
        for (String p : Prefs.pins(this)) if (Ui.usable(this, p)) selected.add(p);
        super.onCreate(b);
        headerButton(getString(R.string.cancel), new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        }, false);
        headerButton(getString(R.string.save), new View.OnClickListener() {
            @Override public void onClick(View v) {
                Prefs.setPins(PickerActivity.this, selected);
                finish();
            }
        }, true);
        refreshBadges();
    }

    @Override void decorate(Cell c) { /* badges drawn once all cells exist */ }

    @Override void onCellClick(Cell c) {
        if (selected.contains(c.pkg)) selected.remove(c.pkg); else selected.add(c.pkg);
        refreshBadges();
    }

    private void refreshBadges() {
        for (Cell c : cellList) {
            int idx = selected.indexOf(c.pkg);
            c.badge.setVisibility(idx >= 0 ? View.VISIBLE : View.GONE);
            if (idx >= 0) c.badge.setBackground(Ui.badge(this, String.valueOf(idx + 1)));
            c.card.setAlpha(idx >= 0 ? 1f : 0.5f);
        }
    }
}
