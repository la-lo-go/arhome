package com.arhome.launcher;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Shared layout for the app drawer and the Home-apps picker: header + grid of banner cards. */
abstract class GridActivity extends Activity {
    static final int PER_ROW = 5;

    protected final List<Cell> cellList = new ArrayList<>();
    protected LinearLayout headerButtons;

    static class Cell {
        String pkg;
        ResolveInfo ri;
        FrameLayout card;
        TextView label;
        TextView badge;
        int brand;
    }

    abstract String title();
    abstract String hint();
    abstract void onCellClick(Cell c);
    void onCellLongClick(Cell c) {}
    void decorate(Cell c) {}

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));
        ScrollView sv = new SnapScrollView(this, 48, 160);
        sv.setBackgroundColor(Color.BLACK);
        sv.setClipChildren(false);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        int side = Ui.dp(this, 64);
        col.setPadding(side, Ui.dp(this, 40), side, Ui.dp(this, 48));
        sv.addView(col);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.text(this, title(), 26, Ui.TEXT, true));
        if (hint() != null) {
            TextView h = Ui.text(this, hint(), 14, Ui.TEXT_DIM, false);
            h.setPadding(0, Ui.dp(this, 4), 0, 0);
            texts.addView(h);
        }
        header.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        headerButtons = new LinearLayout(this);
        header.addView(headerButtons);
        header.setPadding(0, 0, 0, Ui.dp(this, 28));
        col.addView(header);

        final PackageManager pm = getPackageManager();
        List<ResolveInfo> apps = Ui.tvApps(this);
        Collections.sort(apps, new Comparator<ResolveInfo>() {
            @Override public int compare(ResolveInfo a, ResolveInfo c) {
                return a.loadLabel(pm).toString().compareToIgnoreCase(c.loadLabel(pm).toString());
            }
        });

        int gap = Ui.dp(this, 22);
        int w = (getResources().getDisplayMetrics().widthPixels - 2 * side - (PER_ROW - 1) * gap) / PER_ROW;
        int h = Math.round(w * 9f / 16f);
        LinearLayout row = null;
        int i = 0;
        for (final ResolveInfo ri : apps) {
            if (i % PER_ROW == 0) {
                row = new LinearLayout(this);
                row.setClipChildren(false);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
                rl.bottomMargin = Ui.dp(this, 34);
                col.addView(row, rl);
            }
            final Cell c = new Cell();
            c.ri = ri;
            c.pkg = ri.activityInfo.packageName;
            c.brand = Ui.brand(this, c.pkg);
            LinearLayout cellView = new LinearLayout(this);
            cellView.setOrientation(LinearLayout.VERTICAL);
            cellView.setClipChildren(false);
            c.card = Ui.card(this, c.pkg, w, h);
            c.card.setContentDescription(ri.loadLabel(pm));
            FrameLayout wrap = new FrameLayout(this);
            wrap.setClipChildren(false);
            wrap.addView(c.card, new FrameLayout.LayoutParams(w, h));
            c.badge = new TextView(this);   // drawn by Ui.badge(): check mark or number
            c.badge.setVisibility(View.GONE);
            c.badge.setElevation(Ui.dp(this, 30));
            // sits inside the card corner so it scales with the card instead of floating off it
            FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22), Gravity.TOP | Gravity.END);
            bl.topMargin = Ui.dp(this, 7);
            bl.rightMargin = Ui.dp(this, 7);
            wrap.addView(c.badge, bl);
            cellView.addView(wrap, new LinearLayout.LayoutParams(w, h));
            c.label = Ui.text(this, ri.loadLabel(pm), 13, Ui.TEXT_DIM, true);
            c.label.setSingleLine(true);
            c.label.setEllipsize(TextUtils.TruncateAt.END);
            c.label.setGravity(Gravity.CENTER);
            c.label.setPadding(0, Ui.dp(this, 14), 0, 0);
            cellView.addView(c.label, new LinearLayout.LayoutParams(w, -2));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(w, -2);
            if (i % PER_ROW != 0) cl.leftMargin = gap;
            row.addView(cellView, cl);

            c.card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean f) {
                    v.animate().scaleX(f ? 1.1f : 1f).scaleY(f ? 1.1f : 1f).setDuration(160)
                            .setInterpolator(new DecelerateInterpolator()).start();
                    Ui.setFocusRing(GridActivity.this, v, f, c.brand);
                    c.label.setTextColor(f ? Ui.TEXT : Ui.TEXT_DIM);
                }
            });
            c.card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { onCellClick(c); }
            });
            c.card.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) { onCellLongClick(c); return true; }
            });
            c.card.setOnKeyListener(new View.OnKeyListener() {
                @Override public boolean onKey(View v, int code, android.view.KeyEvent e) {
                    if (code == android.view.KeyEvent.KEYCODE_MENU && e.getAction() == android.view.KeyEvent.ACTION_UP) {
                        onCellLongClick(c);
                        return true;
                    }
                    return false;
                }
            });
            cellList.add(c);
            decorate(c);
            i++;
        }
        setContentView(sv);
        if (!cellList.isEmpty()) cellList.get(0).card.requestFocus();
    }

    /** Floating menu anchored under a card, styled like the quick-settings panel. */
    void showMenu(Cell c, int[] icons, String[] labels, final Runnable[] actions) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 8);
        box.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = Ui.round(0xFF17171E, Ui.dp(this, 18));
        bg.setStroke(Ui.dp(this, 1), 0x1FFFFFFF);
        box.setBackground(bg);
        final android.widget.PopupWindow pw = new android.widget.PopupWindow(box, Math.max(c.card.getWidth(), Ui.dp(this, 250)), -2, true);
        pw.setElevation(Ui.dp(this, 24));
        pw.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        View first = null;
        for (int i = 0; i < labels.length; i++) {
            final int k = i;
            final LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
            row.setFocusable(true);
            row.setClickable(true);
            final IconView iv = new IconView(this, icons[i]);
            iv.setColor(Ui.TEXT_DIM);
            row.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
            TextView t = Ui.text(this, labels[i], 15, Ui.TEXT, true);
            t.setPadding(Ui.dp(this, 14), 0, 0, 0);
            row.addView(t);
            row.setBackground(Ui.round(Color.TRANSPARENT, Ui.dp(this, 12)));
            row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean f) {
                    row.setBackground(Ui.round(f ? Ui.ROW_FOCUS : Color.TRANSPARENT, Ui.dp(GridActivity.this, 12)));
                    iv.setColor(f ? Ui.TEXT : Ui.TEXT_DIM);
                }
            });
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { pw.dismiss(); actions[k].run(); }
            });
            box.addView(row, new LinearLayout.LayoutParams(-1, -2));
            if (first == null) first = row;
        }
        pw.showAsDropDown(c.card, 0, Ui.dp(this, 12));
        if (first != null) first.requestFocus();
    }

    TextView headerButton(String text, View.OnClickListener l, boolean primary) {
        final TextView t = Ui.text(this, text, 15, Ui.TEXT, true);
        t.setPadding(Ui.dp(this, 20), Ui.dp(this, 9), Ui.dp(this, 20), Ui.dp(this, 9));
        final int idle = primary ? 0x33FFFFFF : 0x14FFFFFF;
        t.setBackground(Ui.round(idle, Ui.dp(this, 22)));
        t.setFocusable(true);
        t.setClickable(true);
        t.setOnClickListener(l);
        t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean f) {
                t.setBackground(Ui.round(f ? 0xE6E8E8EC : idle, Ui.dp(GridActivity.this, 22)));
                t.setTextColor(f ? 0xFF0B0B10 : Ui.TEXT);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = Ui.dp(this, 12);
        headerButtons.addView(t, lp);
        return t;
    }
}
