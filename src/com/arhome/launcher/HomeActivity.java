package com.arhome.launcher;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.*;
import android.database.ContentObserver;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class HomeActivity extends Activity {
    private static final float FOCUS_SCALE = 1.15f;
    private static final float MOVE_SCALE = 1.24f;

    private final Handler h = new Handler(Looper.getMainLooper());
    private FrameLayout main;
    private TextView clock, date, emptyHint, moveHint;
    private LinearLayout moveActions, bottomBar;
    private TextView caption;                       // name of the background picture, bottom corner
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener capListener =
            new android.content.SharedPreferences.OnSharedPreferenceChangeListener() {
        @Override public void onSharedPreferenceChanged(android.content.SharedPreferences p, String key) {
            if (key != null && (key.startsWith("wall_cap_") || key.equals("bg_mode") || key.equals("cap_pos")))
                runOnUiThread(new Runnable() { @Override public void run() { updateCaption(); } });
        }
    };
    private ArrowsView arrows;
    private View movingCell;   // non-null while a Home card is being moved
    private StatusView status;
    private GlowView glow;
    private HorizontalScrollView scroller;
    private LinearLayout row;
    private QuickPanel panel;
    private View scrim;
    private final List<View> cells = new ArrayList<>();
    private String lastFocusedPkg;
    private String builtSignature = "";

    // last status, for the panel's summaries
    private int lastBatt = -1, lastWifi = -1;
    private boolean lastCharging, lastEth;

    private final Runnable poll = new Runnable() {
        @Override public void run() { refreshStatus(); h.postDelayed(this, 5000); }
    };
    private final BroadcastReceiver tick = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (Intent.ACTION_TIME_TICK.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a) || Intent.ACTION_TIMEZONE_CHANGED.equals(a)) refreshClock();
            else refreshStatus();
        }
    };
    private final BroadcastReceiver pkgs = new BroadcastReceiver() {
        // some TVs send PACKAGE_CHANGED for their own apps every minute: only rebuild for a pinned app,
        // otherwise rebuilding the row makes it lose focus for a moment
        @Override public void onReceive(Context c, Intent i) {
            String pkg = i.getData() == null ? null : i.getData().getSchemeSpecificPart();
            boolean pinned = pkg != null && Prefs.pins(c).contains(pkg);
            boolean hadFocus = row.hasFocus();
            buildCards(pinned && !Intent.ACTION_PACKAGE_CHANGED.equals(i.getAction()));
            if (hadFocus && !row.hasFocus()) restoreFocus();
        }
    };
    private ContentObserver battObs;

    // ------------------------------------------------------------------ layout

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Window w = getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.BLACK));
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK); // black = transparent on birdbath glasses
        backdrop = new Backdrop(this);
        root.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
        backdrop.onAccent = new Runnable() { @Override public void run() { onAccentChanged(); } };
        main = new FrameLayout(this);
        main.setClipChildren(false);
        root.addView(main, new FrameLayout.LayoutParams(-1, -1));

        glow = new GlowView(this);
        main.addView(glow, new FrameLayout.LayoutParams(-1, -1));

        // top bar: clock/date + status button (opens the quick panel)
        int side = Ui.dp(this, 56);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(side, Ui.dp(this, 36), side - Ui.dp(this, 6), 0);
        timeBox = new LinearLayout(this);
        timeBox.setOrientation(LinearLayout.VERTICAL);
        clock = Ui.text(this, "", 40, Ui.TEXT, true);
        clock.setIncludeFontPadding(false);
        clock.setFontFeatureSettings("tnum");
        date = Ui.text(this, "", 15, Ui.TEXT_DIM, true);
        date.setPadding(Ui.dp(this, 2), Ui.dp(this, 4), 0, 0);
        date.setVisibility(Prefs.showDate(this) ? View.VISIBLE : View.GONE);
        LinearLayout clockRow = new LinearLayout(this);
        clockRow.setOrientation(LinearLayout.HORIZONTAL);
        clockRow.setBaselineAligned(true);   // weather sits on the clock's baseline
        clockRow.addView(clock);
        wxView = new WeatherView(this);
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-2, -2);
        wl.leftMargin = Ui.dp(this, 14);
        clockRow.addView(wxView, wl);
        timeBox.addView(clockRow);
        timeBox.addView(date);
        top.addView(timeBox, new LinearLayout.LayoutParams(0, -2, 1));
        status = new StatusView(this);
        status.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPanel(); }
        });
        status.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean f) {
                if (f) glow.fadeOut();
                dimCells();
            }
        });
        status.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int code, KeyEvent e) {
                // nothing to its sides: left/right must not jump to some app
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_LEFT) return true;
                int toward = Prefs.statusPos(HomeActivity.this) == 1 ? KeyEvent.KEYCODE_DPAD_UP : KeyEvent.KEYCODE_DPAD_DOWN;
                if (code != toward || cells.isEmpty() || content.getVisibility() == View.VISIBLE) return false;
                if (e.getAction() == KeyEvent.ACTION_DOWN) restoreFocus();   // back to the app you were on
                return true;
            }
        });
        top.addView(status, new LinearLayout.LayoutParams(-2, -2));
        topBar = top;
        main.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        // centre: horizontally scrolling row of app cards
        LinearLayout centre = centreBox = new LinearLayout(this);
        centre.setOrientation(LinearLayout.VERTICAL);
        centre.setGravity(Gravity.CENTER_HORIZONTAL);
        centre.setClipChildren(false);
        scroller = new HorizontalScrollView(this) {
            // when the row is wider than the screen, keep the focused app centred (the sharpest part of
            // the glasses' image) instead of letting it slide to the soft edge
            @Override public void requestChildFocus(View child, View focused) {
                super.requestChildFocus(child, focused);
                centreOn(focused);
            }
            @Override public boolean requestChildRectangleOnScreen(View child, android.graphics.Rect r, boolean immediate) {
                return false; // scrolling is handled by centreOn()
            }
        };
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setHorizontalFadingEdgeEnabled(true);   // hints at more apps off-screen
        scroller.setFadingEdgeLength(Ui.dp(this, 48));
        scroller.setFillViewport(true);
        scroller.setClipChildren(false);
        scroller.setClipToPadding(false);
        scroller.setOverScrollMode(View.OVER_SCROLL_NEVER);
        row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        row.setPadding(Ui.dp(this, 60), Ui.dp(this, 26), Ui.dp(this, 60), Ui.dp(this, 10));
        row.setBackground(new HaloLayer());
        scroller.addView(row, new FrameLayout.LayoutParams(-1, -2));
        row.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (rowFits()) scroller.scrollTo(Math.max(0, row.getWidth() - scroller.getWidth()) / 2, 0);
            }
        });
        centre.addView(scroller, new LinearLayout.LayoutParams(-1, -2));
        emptyHint = Ui.text(this, getString(R.string.empty_hint), 16, Ui.TEXT_DIM, false);
        emptyHint.setGravity(Gravity.CENTER);
        emptyHint.setPadding(0, Ui.dp(this, 18), 0, 0);
        centre.addView(emptyHint, new LinearLayout.LayoutParams(-1, -2));

        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        cl.topMargin = Ui.dp(this, 24);
        main.addView(centre, cl);

        // "Continue watching" row: opened with UP while holding an app; sits above the app row
        content = new ContentRow(this, new ContentRow.Host() {
            @Override public void onClosed() { hideContent(); }
        });
        content.setVisibility(View.GONE);
        main.addView(content, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        // bottom: all apps
        LinearLayout bottom = bottomBar = new LinearLayout(this);
        bottom.setGravity(Gravity.CENTER);
        allAppsArrow = arrowButton();
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        bl.bottomMargin = Ui.dp(this, 20);
        main.addView(bottom, bl);
        caption = Ui.text(this, "", 12, Ui.TEXT_DIM, false);
        caption.setSingleLine(true);
        caption.setEllipsize(android.text.TextUtils.TruncateAt.END);
        // stop short of the centred All apps chevron on any screen size
        caption.setMaxWidth(Math.min(getResources().getDisplayMetrics().widthPixels * 2 / 5,
                getResources().getDisplayMetrics().widthPixels / 2 - Ui.dp(this, 56) - Ui.dp(this, 44)));
        caption.setVisibility(View.GONE);
        main.addView(caption, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START));
        Prefs.prefs(this).registerOnSharedPreferenceChangeListener(capListener);
        // move-mode controls live at the bottom (in place of "All apps") so the row doesn't shift
        LinearLayout moveBox = this.moveBox = new LinearLayout(this);
        moveBox.setOrientation(LinearLayout.VERTICAL);
        moveHint = Ui.text(this, getString(R.string.move_hint), 15, Ui.TEXT_DIM, true);
        moveHint.setGravity(Gravity.CENTER);
        moveHint.setVisibility(View.GONE);
        moveBox.addView(moveHint, new LinearLayout.LayoutParams(-1, -2));
        moveActions = new LinearLayout(this);
        moveActions.setGravity(Gravity.CENTER);
        moveActions.setPadding(0, Ui.dp(this, 14), 0, 0);
        moveActions.setVisibility(View.GONE);
        moveBox.addView(moveActions, new LinearLayout.LayoutParams(-1, -2));
        FrameLayout.LayoutParams mb = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        mb.bottomMargin = Ui.dp(this, 36);
        main.addView(moveBox, mb);
        arrows = new ArrowsView(this);
        main.addView(arrows, new FrameLayout.LayoutParams(-1, -1));

        // quick panel overlay
        scrim = new View(this);
        scrim.setBackgroundColor(0x99000000);
        scrim.setAlpha(0f);
        scrim.setVisibility(View.GONE);
        root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
        panel = new QuickPanel(this);
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(panel.panelWidth(), -2, Gravity.END | Gravity.TOP);
        int pm = QuickPanel.margin(this);   // floating, away from the soft edges of the glasses' image
        pl.setMargins(0, pm, pm + Ui.dp(this, 12), pm);
        root.addView(panel, pl);

        setContentView(root);
        lastCfg = new android.content.res.Configuration(getResources().getConfiguration());
        applyLook();
        handleIntent(getIntent());
        buildCards(true);
    }

    private LinearLayout centreBox;
    private View allAppsArrow;

    /** With the apps at the bottom, "All apps" becomes a small arrow under them. */
    private View arrowButton() {
        final FrameLayout b = new FrameLayout(this);
        final IconView ic = new IconView(this, IconView.DOWN);
        ic.setColor(0x59E8E8EC);   // bare chevron at 35%: the pill only shows with focus
        b.addView(ic, new FrameLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20), Gravity.CENTER));
        b.setBackground(null);
        b.setFocusable(true);
        b.setClickable(true);
        b.setContentDescription(getString(R.string.all_apps));
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(HomeActivity.this, AppsActivity.class)); }
        });
        b.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int code, KeyEvent e) {
                if (code == KeyEvent.KEYCODE_DPAD_UP && !cells.isEmpty()) {
                    if (e.getAction() == KeyEvent.ACTION_DOWN) restoreFocus();   // back to the app you were on
                    return true;
                }
                if (code != KeyEvent.KEYCODE_DPAD_DOWN) return false;
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) v.performClick();
                return true;   // DOWN again opens All apps
            }
        });
        b.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean f) {
                b.setBackground(f ? Ui.round(0xE6E8E8EC, Ui.dp(HomeActivity.this, 13)) : null);
                ic.setColor(f ? 0xFF0B0B10 : 0x59E8E8EC);
                if (f) glow.fadeOut();
                dimCells();
            }
        });
        return b;
    }

    private LinearLayout topBar, moveBox;
    private WeatherView wxView;

    /** Status bar items and position, and where the app row sits (Customize settings). */
    private void applyLook() {
        boolean clk = Prefs.showClock(this), dt = Prefs.showDate(this);
        clock.setVisibility(clk ? View.VISIBLE : View.GONE);
        date.setVisibility(dt ? View.VISIBLE : View.GONE);
        date.setPadding(Ui.dp(this, 2), clk ? Ui.dp(this, 4) : 0, 0, 0);
        status.setItems(Prefs.topNet(this), Prefs.topBattery(this), Prefs.topAudio(this));

        int sp = Prefs.statusPos(this), ap = Prefs.appsPos(this);
        boolean sTop = sp == 0, sBottom = sp == 1;
        int barH = Ui.dp(this, 96);                      // room the status bar takes at its edge
        topBar.setVisibility(sp == 2 ? View.GONE : View.VISIBLE);
        FrameLayout.LayoutParams tl = (FrameLayout.LayoutParams) topBar.getLayoutParams();
        tl.gravity = sBottom ? Gravity.BOTTOM : Gravity.TOP;
        topBar.setLayoutParams(tl);
        int side = Ui.dp(this, 56);
        topBar.setPadding(side, sBottom ? 0 : Ui.dp(this, 36), side - Ui.dp(this, 6), sBottom ? Ui.dp(this, 32) : 0);

        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) centreBox.getLayoutParams();
        lp.gravity = ap == 1 ? (Gravity.TOP | Gravity.CENTER_HORIZONTAL) : ap == 2 ? (Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL) : Gravity.CENTER;
        lp.topMargin = ap == 1 ? (sTop ? barH + Ui.dp(this, 16) : Ui.dp(this, 40)) : ap == 0 ? Ui.dp(this, 24) : 0;
        lp.bottomMargin = ap == 2 ? (sBottom ? barH : 0) + Ui.dp(this, 20 + 26 + 16) : 0;   // above the arrow
        centreBox.setLayoutParams(lp);

        // "All apps": a pill at the bottom when the apps are centred, an arrow right under them otherwise
        // "All apps" is always a small arrow at the bottom of the screen
        if (allAppsArrow.getParent() == null) bottomBar.addView(allAppsArrow, new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 26)));
        FrameLayout.LayoutParams bl = (FrameLayout.LayoutParams) bottomBar.getLayoutParams();
        bl.bottomMargin = Ui.dp(this, 20);   // same spot whichever edge the status bar is on
        bottomBar.setLayoutParams(bl);
        // move-mode controls: at the bottom, or above the row when the row is down there
        FrameLayout.LayoutParams ml = (FrameLayout.LayoutParams) moveBox.getLayoutParams();
        ml.gravity = ap == 2 ? Gravity.TOP : Gravity.BOTTOM;
        ml.topMargin = ap == 2 ? (sTop ? barH + Ui.dp(this, 24) : Ui.dp(this, 48)) : 0;
        ml.bottomMargin = ap == 2 ? 0 : Ui.dp(this, 36) + (sBottom ? barH : 0);
        moveBox.setLayoutParams(ml);
        updateCaption();
    }

    /** The picture's name, level with the All apps arrow; above the status bar when that is at the bottom. */
    private void updateCaption() {
        if (caption == null) return;
        int pos = Prefs.capPos(this);
        String t = pos == 2 ? "" : Prefs.shortCaption(this, Prefs.bgMode(this));
        caption.setText(t);
        caption.setVisibility(t.isEmpty() ? View.GONE : View.VISIBLE);
        FrameLayout.LayoutParams cl = (FrameLayout.LayoutParams) caption.getLayoutParams();
        cl.gravity = Gravity.BOTTOM | (pos == 1 ? Gravity.END : Gravity.START);
        int side = Ui.dp(this, 56);
        cl.leftMargin = pos == 1 ? 0 : side;
        cl.rightMargin = pos == 1 ? side : 0;
        // arrow is 26 dp high, 20 dp from the bottom: centre the text on it
        cl.bottomMargin = Ui.dp(this, 25) + (Prefs.statusPos(this) == 1 ? Ui.dp(this, 96) : 0);
        caption.setLayoutParams(cl);
    }

    boolean hasBattery() { return lastBatt >= 0; }

    private TextView pill(String text, View.OnClickListener l) {
        final TextView t = Ui.text(this, text, 14, Ui.TEXT_DIM, true);
        t.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 8));
        t.setBackground(Ui.round(0x14FFFFFF, Ui.dp(this, 20)));
        t.setFocusable(true);
        t.setClickable(true);
        t.setOnClickListener(l);
        t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean f) {
                t.setBackground(Ui.round(f ? 0xE6E8E8EC : 0x14FFFFFF, Ui.dp(HomeActivity.this, 20)));
                t.setTextColor(f ? 0xFF0B0B10 : Ui.TEXT_DIM);
                if (f) glow.fadeOut();
                dimCells();
            }
        });
        return t;
    }

    // ------------------------------------------------------------------ cards

    private int cardWidth() {
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int gap = Ui.dp(this, 30);
        // five cards fit inside the central area; the edges of the glasses' image are soft
        return (screenW - 2 * Ui.dp(this, 60) - 4 * gap) / 5;
    }

    void buildCards(boolean force) {
        List<String> pins = new ArrayList<>();
        for (String p : Prefs.pins(this)) if (Ui.usable(this, p)) pins.add(p);
        String sig = TextUtils.join(",", pins) + "|" + Prefs.showLabels(this) + "|" + Prefs.glow(this);
        if (!force && sig.equals(builtSignature)) return;
        builtSignature = sig;

        row.removeAllViews();
        cells.clear();
        halos.clear();
        final boolean labels = Prefs.showLabels(this);
        int w = cardWidth(), hgt = Math.round(w * 9f / 16f), gap = Ui.dp(this, 30);

        for (final String pkg : pins) {
            final int brand = Ui.brand(this, pkg);
            final View card = Ui.card(this, pkg, w, hgt);
            addCell(card, Ui.label(this, pkg), pkg, brand, w, hgt, gap, labels);
            card.setId(View.generateViewId());
            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (movingCell != null) { exitMove(); return; }
                    Intent i = Ui.launchIntent(HomeActivity.this, pkg);
                    if (i != null) startActivity(i);
                }
            });
            card.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    if (movingCell == null) enterMove((View) v.getParent());
                    return true;
                }
            });
            card.setOnKeyListener(new View.OnKeyListener() {
                @Override public boolean onKey(View v, int code, KeyEvent e) {
                    if (code == KeyEvent.KEYCODE_MENU && e.getAction() == KeyEvent.ACTION_UP) {
                        if (movingCell == null) enterMove((View) v.getParent()); else exitMove();
                        return true;
                    }
                    if (movingCell != null && movingCell == v.getParent() && e.getAction() == KeyEvent.ACTION_DOWN) {
                        if (code == KeyEvent.KEYCODE_DPAD_LEFT) { moveBy(-1); return true; }
                        if (code == KeyEvent.KEYCODE_DPAD_RIGHT) { moveBy(1); return true; }
                        if (code == KeyEvent.KEYCODE_DPAD_UP) {          // up = what this app has to continue
                            if (contentAvailable) showContent(pkg);
                            return true;
                        }
                    }
                    if (movingCell == null && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                        boolean left = code == KeyEvent.KEYCODE_DPAD_LEFT;
                        int at = cells.indexOf(v.getParent());
                        if (left ? at == 0 : at == cells.size() - 1) {   // nothing further: stay and nudge
                            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) nudge(v, left ? -1 : 1);
                            return true;
                        }
                    }
                    return false;
                }
            });
        }

        // "+" card only on an empty Home; afterwards apps are added from "All apps"
        if (!pins.isEmpty()) { finishBuild(pins); return; }
        FrameLayout add = new FrameLayout(this);
        float r = Ui.dp(this, 14);
        GradientDrawable dash = new GradientDrawable();
        dash.setCornerRadius(r);
        dash.setColor(0xFF111116); // opaque: a translucent fill shows the focus shadow through it
        dash.setStroke(Ui.dp(this, 2), 0x55FFFFFF, Ui.dp(this, 8), Ui.dp(this, 6));
        add.setBackground(dash);
        Ui.clipRound(add, r);
        IconView plus = new IconView(this, IconView.PLUS);
        plus.setColor(Ui.TEXT_DIM);
        int ps = Math.round(hgt * 0.42f);
        add.addView(plus, new FrameLayout.LayoutParams(ps, ps, Gravity.CENTER));
        Ui.attachRing(add, r);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPicker(); }
        });
        addCell(add, getString(R.string.add_apps), null, 0, w, hgt, gap, true);
        finishBuild(pins);
    }

    private void finishBuild(List<String> pins) {
        emptyHint.setVisibility(pins.isEmpty() ? View.VISIBLE : View.GONE);
        restoreFocus();
    }

    private void addCell(final View card, String name, final String pkg, final int brand, int w, int hgt, int gap, boolean showLabel) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setClipChildren(false);
        cell.setTag(pkg);
        cell.addView(card, new LinearLayout.LayoutParams(w, hgt));
        card.setContentDescription(name);
        // no elevation shadow (it is lit from the top of the screen, so it falls down and sideways);
        // translationZ is kept only for z-order and the halo below is drawn evenly instead
        card.setOutlineSpotShadowColor(Color.TRANSPARENT);
        card.setOutlineAmbientShadowColor(Color.TRANSPARENT);
        final boolean glowOn = Prefs.glow(this);
        final CardGlow halo = new CardGlow(card, glowOn ? brand : 0);
        halos.put(cell, halo);
        final TextView label = Ui.text(this, name, 15, Ui.TEXT_DIM, true);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(w + Ui.dp(this, 20), -2);
        ll.topMargin = Ui.dp(this, 10);
        label.setVisibility(showLabel ? View.VISIBLE : View.GONE);
        cell.addView(label, ll);
        // fixed cell width (card + label overhang) so spacing is identical with or without names
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w + Ui.dp(this, 20), -2);
        if (!cells.isEmpty()) lp.leftMargin = gap - Ui.dp(this, 20);
        row.addView(cell, lp);
        cells.add(cell);

        card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean f) {
                boolean moving = movingCell != null && movingCell == v.getParent();
                float sc = moving ? MOVE_SCALE : (f ? FOCUS_SCALE : 1f);
                if (movingCell != null && !moving && f) exitMove();   // focus wandered to another card
                v.animate().scaleX(sc).scaleY(sc)
                        .translationZ((f || moving) && brand != 0 ? Ui.dp(HomeActivity.this, 14) : 0)
                        .setDuration(170).setInterpolator(new DecelerateInterpolator()).start();
                Ui.setFocusRing(HomeActivity.this, v, f || moving, brand == 0 ? Ui.TEXT : brand);
                boolean rowOpen = content != null && content.getVisibility() == View.VISIBLE;
                halo.animateTo(!rowOpen && (f || moving) ? 1f : 0f);
                label.setTextColor(f ? Ui.TEXT : Ui.TEXT_DIM);
                // keep the same small gap under the scaled-up card
                label.animate().translationY(f ? hgt * (FOCUS_SCALE - 1f) / 2f : 0).setDuration(170).start();
                if (f) {
                    backdrop.setAppColor(brand);
                    lastFocusedPkg = pkg == null ? "+" : pkg;
                    if (rowOpen || brand == 0 || !glowOn) glow.fadeOut(); else placeGlow(v, brand);
                }
                dimCells();
            }
        });
    }

    private void centreOn(View focused) {
        View cell = focused;
        while (cell != null && cell.getParent() != row) cell = cell.getParent() instanceof View ? (View) cell.getParent() : null;
        if (cell == null) return;
        int target = cell.getLeft() + cell.getWidth() / 2 - scroller.getWidth() / 2;
        int max = Math.max(0, row.getWidth() - scroller.getWidth());
        if (rowFits()) target = max / 2;   // all apps visible: keep the row still and centred
        else {
            // near either end, stick to the edge: the first and last few apps never nudge the row
            int half = cell.getWidth() / 2;
            if (target < half) target = 0;
            else if (target > max - half) target = max;
        }
        scroller.smoothScrollTo(Math.max(0, Math.min(max, target)), 0);
    }

    /** The apps fit on screen and only the row's side padding overflows. */
    private boolean rowFits() {
        int over = row.getWidth() - scroller.getWidth();
        return over <= row.getPaddingLeft() + row.getPaddingRight();
    }

    /** Unfocused cards fade back so only the focused one stands out. */
    /** Halos of all cards, drawn behind the whole row so a halo never covers a neighbouring app. */
    private final java.util.Map<View, CardGlow> halos = new java.util.HashMap<>();

    private final class HaloLayer extends android.graphics.drawable.Drawable {
        @Override public void draw(Canvas c) {
            for (View cell : cells) {
                CardGlow h = halos.get(cell);
                if (h == null || cell.getParent() != row) continue;
                c.save();
                c.translate(cell.getLeft() + cell.getTranslationX(), cell.getTop() + cell.getTranslationY());
                h.draw(c);
                c.restore();
            }
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(android.graphics.ColorFilter f) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    private void dimCells() {
        View focused = null;
        for (View c : cells) if (c.hasFocus()) focused = c;
        if (movingCell != null) focused = movingCell;
        float other = movingCell != null ? 0.4f : 0.25f;   // black overlay on unfocused cards, never see-through
        for (View c : cells) {
            Object t = ((ViewGroup) c).getChildAt(0).getTag();
            if (t instanceof FocusRing) ((FocusRing) t).dimTo(focused == null ? 0.12f : (c == focused ? 0f : other));
        }
    }

    /** Small sideways bump (a few dp and back) to show there is nothing more in that direction. */
    private void nudge(final View card, int dir) {
        final float d = Ui.dp(this, 10) * dir;
        card.animate().cancel();
        card.animate().translationX(d).setDuration(70).setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        card.animate().translationX(0).setDuration(140).setInterpolator(new android.view.animation.OvershootInterpolator(2f)).start();
                    }
                }).start();
    }

    private void restoreFocus() {
        if (panel != null && panel.isOpen()) return;
        View target = null;
        for (View c : cells) {
            Object t = c.getTag();
            if (lastFocusedPkg != null && (lastFocusedPkg.equals(t) || ("+".equals(lastFocusedPkg) && t == null))) target = c;
        }
        if (target == null && !cells.isEmpty()) target = cells.get(0);
        if (target != null) {
            final View card = ((ViewGroup) target).getChildAt(0);
            card.post(new Runnable() { @Override public void run() { card.requestFocus(); } });
        }
    }

    private void placeGlow(final View v, final int brand) {
        if (v.getWidth() == 0) {
            v.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                @Override public void onGlobalLayout() {
                    v.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                    if (v.isFocused()) placeGlow(v, brand);
                }
            });
            return;
        }
        // wait for the scroll that brings the card into view
        v.postDelayed(new Runnable() {
            @Override public void run() {
                if (!v.isFocused()) return;
                int[] a = new int[2], b = new int[2];
                v.getLocationInWindow(a);
                glow.getLocationInWindow(b);
                glow.moveTo(a[0] - b[0] + v.getWidth() * v.getScaleX() / 2f, a[1] - b[1] + v.getHeight() * v.getScaleY() / 2f, brand);
            }
        }, 60);
    }

    // ------------------------------------------------------------------ move mode (hold OK on a card)

    private void enterMove(View cell) {
        movingCell = cell;
        final View card = ((ViewGroup) cell).getChildAt(0);
        final String pkg = (String) cell.getTag();
        moveActions.removeAllViews();
        contentAvailable = TvContent.has(this, pkg);   // the app publishes Watch next / channels
        arrows.upLabel = getString(R.string.continue_watching);
        moveHint.setText(contentAvailable ? R.string.move_hint_content : R.string.move_hint);
        moveActions.addView(chip(getString(R.string.remove_short), card, new Runnable() {
            @Override public void run() {
                List<String> pins = Prefs.pins(HomeActivity.this);
                pins.remove(pkg);
                Prefs.setPins(HomeActivity.this, pins);
                exitMove();
                lastFocusedPkg = null;
                buildCards(true);
            }
        }));
        moveActions.addView(chip(getString(R.string.app_info), card, new Runnable() {
            @Override public void run() {
                exitMove();
                try {
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + pkg))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception ignored) {}
            }
        }));
        moveActions.addView(chip(getString(R.string.done), card, new Runnable() {
            @Override public void run() { exitMove(); }
        }));
        moveHint.setVisibility(View.VISIBLE);
        moveActions.setVisibility(View.VISIBLE);
        bottomBar.setVisibility(View.GONE);
        card.animate().scaleX(MOVE_SCALE).scaleY(MOVE_SCALE).setDuration(160).start();
        Ui.setFocusRing(this, card, true, Ui.brand(this, pkg));
        dimCells();
        updateArrows();
    }

    private void exitMove() {
        if (movingCell == null) return;
        View cell = movingCell;
        movingCell = null;
        View card = ((ViewGroup) cell).getChildAt(0);
        moveHint.setVisibility(View.GONE);
        moveActions.setVisibility(View.GONE);
        bottomBar.setVisibility(View.VISIBLE);
        arrows.hide();
        card.requestFocus();
        card.animate().scaleX(FOCUS_SCALE).scaleY(FOCUS_SCALE).setDuration(160).start();
        dimCells();
    }

    private void moveBy(int d) {
        int idx = cells.indexOf(movingCell), n = idx + d;
        if (idx < 0 || n < 0 || n >= cells.size()) return;
        arrows.hide();                 // old arrows would point the wrong way at the new position
        cells.remove(idx);
        cells.add(n, movingCell);
        row.removeView(movingCell);
        row.addView(movingCell, n);
        int gap = Ui.dp(this, 30) - Ui.dp(this, 20);
        List<String> pins = new ArrayList<>();
        for (int i = 0; i < cells.size(); i++) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) cells.get(i).getLayoutParams();
            lp.leftMargin = i == 0 ? 0 : gap;
            cells.get(i).setLayoutParams(lp);
            pins.add((String) cells.get(i).getTag());
        }
        Prefs.setPins(this, pins);
        builtSignature = TextUtils.join(",", pins) + "|" + Prefs.showLabels(this) + "|" + Prefs.glow(this);
        final View card = ((ViewGroup) movingCell).getChildAt(0);
        card.requestFocus();
        card.post(new Runnable() {
            @Override public void run() {
                card.requestRectangleOnScreen(new Rect(0, 0, card.getWidth(), card.getHeight()));
                updateArrows();
                placeGlow(card, Ui.brand(HomeActivity.this, (String) movingCell.getTag()));
            }
        });
    }

    private void updateArrows() {
        if (movingCell == null) return;
        final View card = ((ViewGroup) movingCell).getChildAt(0);
        h.removeCallbacks(arrowsJob);
        arrowsJob = new Runnable() {
            @Override public void run() {
                if (movingCell == null) return;
                int[] a = new int[2], b = new int[2];
                card.getLocationInWindow(a);
                arrows.getLocationInWindow(b);
                int idx = cells.indexOf(movingCell);
                arrows.show(a[0] - b[0], a[1] - b[1], card.getWidth() * card.getScaleX(), card.getHeight() * card.getScaleY(),
                        idx > 0, idx < cells.size() - 1, contentAvailable);
            }
        };
        h.postDelayed(arrowsJob, 180);
    }

    private Runnable arrowsJob;

    private TextView chip(String text, final View upTarget, final Runnable r) {
        final TextView t = Ui.text(this, text, 14, Ui.TEXT, true);
        t.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 8));
        t.setBackground(Ui.round(0x1FFFFFFF, Ui.dp(this, 20)));
        t.setFocusable(true);
        t.setClickable(true);
        t.setNextFocusUpId(upTarget.getId());
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { r.run(); }
        });
        t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean f) {
                t.setBackground(Ui.round(f ? 0xE6E8E8EC : 0x1FFFFFFF, Ui.dp(HomeActivity.this, 20)));
                t.setTextColor(f ? 0xFF0B0B10 : Ui.TEXT);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = lp.rightMargin = Ui.dp(this, 6);
        t.setLayoutParams(lp);
        return t;
    }

    /** Chevrons either side of the card being moved. */
    static class ArrowsView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private float x, y, w, h;
        private boolean left, right, up, visible;
        String upLabel = "";
        private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG), bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF pill = new android.graphics.RectF();
        {
            tp.setColor(Ui.TEXT);
            tp.setTextAlign(Paint.Align.CENTER);
            tp.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        }

        ArrowsView(Context c) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(Ui.TEXT);
        }

        void show(float x, float y, float w, float h, boolean left, boolean right, boolean up) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.left = left; this.right = right; this.up = up;
            visible = true;
            invalidate();
        }

        void hide() { visible = false; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            if (!visible) return;
            float d = getResources().getDisplayMetrics().density, s = 9 * d, cy = y + h / 2, off = 18 * d;
            p.setStrokeWidth(3 * d);
            if (left) {
                path.reset();
                path.moveTo(x - off, cy - s); path.lineTo(x - off - s, cy); path.lineTo(x - off, cy + s);
                c.drawPath(path, p);
            }
            if (right) {
                path.reset();
                path.moveTo(x + w + off, cy - s); path.lineTo(x + w + off + s, cy); path.lineTo(x + w + off, cy + s);
                c.drawPath(path, p);
            }
            if (up) {
                // a label, not an arrow: arrows here mean "move"; this says what UP opens
                float d2 = getResources().getDisplayMetrics().density;
                tp.setTextSize(12.5f * d2);
                float tw = tp.measureText(upLabel), ph = 26 * d2, pw = tw + 24 * d2, cx = x + w / 2, bottom = y - 12 * d2;
                pill.set(cx - pw / 2, bottom - ph, cx + pw / 2, bottom);
                bg.setColor(0x33FFFFFF);
                c.drawRoundRect(pill, ph / 2, ph / 2, bg);
                Paint.FontMetrics fm = tp.getFontMetrics();
                c.drawText(upLabel, cx, pill.centerY() - (fm.ascent + fm.descent) / 2, tp);
            }
        }
    }

    void openPicker() {
        if (panel.isOpen()) panel.close();
        startActivity(new Intent(this, PickerActivity.class));
    }

    // ------------------------------------------------------------------ quick panel

    private void openPanel() {
        main.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        scrim.setVisibility(View.VISIBLE);
        scrim.animate().alpha(1f).setDuration(200).start();
        panel.open();
    }

    void openPanelForPage() { openPanel(); }

    /** Shows the app's Watch next / channel programmes above the app row. */
    private void showContent(String pkg) {
        final View source = movingCell;
        exitMove();
        if (!content.show(pkg)) return;
        lastFocusedPkg = pkg;
        content.setVisibility(View.VISIBLE);
        content.setAlpha(0f);
        caption.animate().alpha(0f).setDuration(150).start();
        bottomBar.animate().alpha(0f).setDuration(150).start();   // no All apps arrow while browsing posters
        allAppsArrow.setFocusable(false);
        timeBox.animate().alpha(0f).setDuration(150).start();          // room for the row on small screens
        status.animate().alpha(0f).setDuration(150).start();
        status.setFocusable(false);
        scroller.animate().alpha(0.35f).setDuration(150).start();
        scroller.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        glow.fadeOut();
        for (CardGlow h : halos.values()) h.animateTo(0f);
        content.post(new Runnable() {
            @Override public void run() {
                // bottom of the row 24 dp above the app cards
                int[] a = new int[2], m = new int[2];
                View ref = source != null ? source : scroller;
                ref.getLocationInWindow(a);
                main.getLocationInWindow(m);
                float y = a[1] - m[1] - content.getHeight() - Ui.dp(HomeActivity.this, 24);
                if (Prefs.appsPos(HomeActivity.this) == 1)       // apps at the top: open the row below them
                    y = a[1] - m[1] + ref.getHeight() * ref.getScaleY() + Ui.dp(HomeActivity.this, 24);
                content.setTranslationY(Math.max(Ui.dp(HomeActivity.this, 24), y));
                content.animate().alpha(1f).setDuration(170).start();
                content.focusFirst();
            }
        });
    }

    private void hideContent() {
        if (content.getVisibility() != View.VISIBLE) return;
        content.setVisibility(View.GONE);
        content.clear();
        timeBox.animate().alpha(1f).setDuration(150).start();
        status.animate().alpha(1f).setDuration(150).start();
        status.setFocusable(true);
        caption.animate().alpha(1f).setDuration(150).start();
        bottomBar.animate().alpha(1f).setDuration(150).start();
        allAppsArrow.setFocusable(true);
        scroller.animate().alpha(1f).setDuration(150).start();
        scroller.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        restoreFocus();
    }

    private LinearLayout timeBox;
    private ContentRow content;
    private boolean contentAvailable;

    void onPanelClosed() {
        scrim.animate().alpha(0f).setDuration(180).withEndAction(new Runnable() {
            @Override public void run() { scrim.setVisibility(View.GONE); }
        }).start();
        if (ambient) return;                    // closed to start the screensaver: apps stay unfocusable until it ends
        main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        if (!cells.isEmpty()) restoreFocus();   // back to the app you were on before opening it
        else if (status.isShown()) status.requestFocus();
    }

    void onLabelsChanged() { buildCards(true); }

    void onAccentChanged() { status.invalidate(); }

    void onBackdropChanged() { backdrop.apply(); glowForBackground(); }

    /** Over a picture or a coloured background the light behind the apps competes with it: keep it faint. */
    static float ambientK = 1f, haloK = 1f;

    private void glowForBackground() {
        int m = Prefs.bgMode(this);
        boolean photo = Backdrop.isPhoto(m), aurora = m == Backdrop.APP || m == Backdrop.COLOR;
        ambientK = photo ? 0.2f : aurora ? 0.5f : 1f;
        haloK = photo ? 0.45f : aurora ? 0.7f : 1f;
        glow.invalidate();
        row.invalidate();
        for (int i = 0; i < row.getChildCount(); i++) row.getChildAt(i).invalidate();
    }

    void openPhotos() { startActivity(new Intent(this, PhotosActivity.class)); }

    void onLookChanged() {
        applyLook();
        refreshStatus();
        if (!Prefs.glow(this)) glow.fadeOut();
        buildCards(true);
    }

    String wifiSummary() {
        if (lastEth) return getString(R.string.ethernet);
        if (lastWifi < 0) return getString(R.string.disconnected);
        int[] q = {R.string.signal_weak, R.string.signal_weak, R.string.signal_fair, R.string.signal_good, R.string.signal_excellent};
        return getString(R.string.connected) + "  ·  " + getString(q[Math.min(4, lastWifi)]);
    }

    boolean wifiOn() { return lastEth || lastWifi >= 0; }

    boolean onEthernet() { return lastEth; }

    String wifiShort() {
        if (lastEth) return getString(R.string.ethernet);
        if (lastWifi < 0) return getString(R.string.disconnected);
        int[] q = {R.string.signal_weak, R.string.signal_weak, R.string.signal_fair, R.string.signal_good, R.string.signal_excellent};
        return getString(q[Math.min(4, lastWifi)]);
    }

    static String duration(Context c, int minutes) {
        if (minutes < 60) return c.getString(R.string.minutes, minutes);
        return minutes % 60 == 0 ? c.getString(R.string.hours, minutes / 60) : c.getString(R.string.hours_minutes, minutes / 60, minutes % 60);
    }

    // ------------------------------------------------------------------ status

    private void refreshClock() {
        Date now = new Date();
        boolean h12 = !DateFormat.is24HourFormat(this);
        String ct = DateFormat.format(h12 ? "h:mm a" : "HH:mm", now).toString();
        if (!ct.contentEquals(clock.getText())) {
            pinClockSize(h12);
            clock.setText(ct);
        }
        Locale l = getResources().getConfiguration().getLocales().get(0);
        String d = new java.text.SimpleDateFormat(DateFormat.getBestDateTimePattern(l, "EEEEdMMMM"), l).format(now);
        setTextIfChanged(date, d.isEmpty() ? d : Character.toUpperCase(d.charAt(0)) + d.substring(1));
    }

    /** Fixed size for the clock: a changing minute must not trigger a new layout pass of the whole screen. */
    private void pinClockSize(boolean h12) {
        if (clock.getVisibility() != View.VISIBLE || clock.getMeasuredHeight() == 0) return;
        int w = (int) Math.ceil(clock.getPaint().measureText(h12 ? "00:00 PM" : "00:00")) + clock.getPaddingLeft() + clock.getPaddingRight();
        ViewGroup.LayoutParams lp = clock.getLayoutParams();
        if (lp.width == w && lp.height == clock.getMeasuredHeight()) return;
        lp.width = w;
        lp.height = clock.getMeasuredHeight();
        clock.setLayoutParams(lp);
    }

    /** setText always asks for a new layout pass; skip it when the text is the same. */
    private static void setTextIfChanged(TextView t, String s) {
        if (!s.contentEquals(t.getText())) t.setText(s);
    }

    private void refreshStatus() {
        ContentResolver cr = getContentResolver();
        // Pocket TV: the pack battery comes from its MCU via Settings.Global (BatteryManager reports a fake 50%)
        int batt = Glasses.battery(cr);
        boolean charging;
        if (batt >= 0) {
            charging = Glasses.charging(cr);
        } else {
            Intent bi = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            boolean present = bi != null && bi.getBooleanExtra(BatteryManager.EXTRA_PRESENT, false);
            if (present) {
                batt = bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / Math.max(1, bi.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
                int st = bi.getIntExtra(BatteryManager.EXTRA_STATUS, 0);
                charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
            } else charging = false;
        }
        if (System.currentTimeMillis() < demoChargingUntil) charging = true;
        if (System.currentTimeMillis() < demoBattUntil) { batt = demoBatt; charging = demoBattCharging; }

        int wifi = -1;
        boolean eth = false;
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) eth = true;
            else if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
                wifi = Math.max(1, WifiManager.calculateSignalLevel(wm.getConnectionInfo().getRssi(), 5));
            }
        } catch (Exception ignored) {}
        lastBatt = batt; lastCharging = charging; lastWifi = wifi; lastEth = eth;
        status.set(wifi, eth, batt, charging);
        refreshAudio();
        boolean wx = Prefs.topWeather(this);
        wxView.set(wx ? Weather.code(this) : -1, Weather.temp(this), Weather.day(this));
        if (wx) Weather.refresh(this, new Runnable() { @Override public void run() { refreshStatus(); } });
    }

    private long demoChargingUntil = 0, demoBattUntil = 0;
    private int demoBatt, demoAudio;
    private long demoAudioUntil;
    private boolean demoBattCharging;

    // ------------------------------------------------------------------ lifecycle

    private void handleIntent(Intent i) {
        if (i == null) return;
        String pins = i.getStringExtra("set_pins");             // scripted setup: --es set_pins "a,b,c"
        if (pins != null) { Prefs.setPins(this, pins); lastFocusedPkg = null; }
        if (i.hasExtra("show_labels")) Prefs.setShowLabels(this, i.getBooleanExtra("show_labels", true));
        if (i.getBooleanExtra("demo_charging", false)) demoChargingUntil = System.currentTimeMillis() + 15000;
        if (i.hasExtra("demo_battery")) {                         // testing: --ei demo_battery 1 [--ez demo_battery_charging true]
            demoBatt = i.getIntExtra("demo_battery", 50);
            demoBattCharging = i.getBooleanExtra("demo_battery_charging", false);
            demoBattUntil = System.currentTimeMillis() + 15000;
            refreshStatus();
        }
        if (i.hasExtra("ring_style")) {          // dev/demo: try the focus border styles
            Prefs.setRingStyle(this, i.getIntExtra("ring_style", 0));
            Ui.refreshAccent(this);
            builtSignature = null;
        }
        if (i.hasExtra("demo_audio")) {                           // testing: --ei demo_audio 0|1|2
            demoAudio = i.getIntExtra("demo_audio", 0);
            demoAudioUntil = System.currentTimeMillis() + 15000;
            status.setAudio(demoAudio);
        }
        if (i.getBooleanExtra("bg_reset", false)) {               // testing: forget downloaded pictures
            Wallpapers.file(this, Backdrop.DAILY).delete();
            Wallpapers.file(this, Backdrop.ART).delete();
            Wallpapers.file(this, Backdrop.PHOTO).delete();
        }
        if (i.hasExtra("bg_mode")) {                              // testing: --ei bg_mode 0..5
            Prefs.setBgMode(this, i.getIntExtra("bg_mode", 0));
            if (backdrop != null) backdrop.apply();
        }
        if (i.getBooleanExtra("remove_admin", false)) {          // restore.sh: an active admin can't be uninstalled
            ((android.app.admin.DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE))
                    .removeActiveAdmin(new android.content.ComponentName(this, AdminReceiver.class));
        }
        if (i.hasExtra("demo_low_battery")) HomeKeyService.demoLowBattery(i.getIntExtra("demo_low_battery", 15));
        if (i.getBooleanExtra("start_saver", false)) {
            i.removeExtra("start_saver");
            h.postDelayed(new Runnable() {
                @Override public void run() { startSaver(); }
            }, 450);   // let the entrance animation settle first
        }
        if (i.getBooleanExtra("ambient", false)) h.postDelayed(new Runnable() {   // testing: in-app screensaver
            @Override public void run() { startAmbient(); }
        }, 800);
        if (i.getBooleanExtra("open_panel", false)) h.postDelayed(new Runnable() {
            @Override public void run() { openPanel(); }
        }, 300);
    }

    private FrameLayout root;
    private View homeAsk;
    Backdrop backdrop;

    /** First run without the Home-button service: ask once. */
    private void maybeAskHome() {
        if (homeAsk != null || Prefs.homeAsked(this) || HomeButton.on(this)) return;
        homeAsk = HomeButton.ask(this, root, new View[] { main, panel }, new Runnable() {
            @Override public void run() { homeAsk = null; buildCards(false); }
        });
    }

    private android.content.res.Configuration lastCfg;

    /** Layout sizes are fixed at build time, so rebuild when the screen metrics or text settings change. */
    @Override public void onConfigurationChanged(android.content.res.Configuration nc) {
        super.onConfigurationChanged(nc);
        android.content.res.Configuration o = lastCfg;
        lastCfg = new android.content.res.Configuration(nc);
        if (o == null) return;
        if (o.densityDpi != nc.densityDpi || o.screenWidthDp != nc.screenWidthDp || o.screenHeightDp != nc.screenHeightDp
                || o.fontScale != nc.fontScale || !o.getLocales().equals(nc.getLocales())) recreate();
    }

    @Override protected void onResume() {
        Ui.refreshAccent(this);
        super.onResume();
        playEntrance();
        if (Prefs.stockMode(this)) {   // opened from Google TV's app list: AR Home is Home again
            Prefs.setStockMode(this, false);
            android.widget.Toast.makeText(this, R.string.back_to_arhome, android.widget.Toast.LENGTH_LONG).show();
        }
        BootReceiver.ensureHomeService(this);
        HomeButton.checkPending(this);
        backdrop.apply();
        backdrop.resume();
        glowForBackground();
        Power.restoreAfterStart(this);
        buildCards(false);
        refreshClock();
        refreshStatus();
        maybeAskHome();
        h.removeCallbacks(poll);
        h.postDelayed(poll, 5000);
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction(WifiManager.RSSI_CHANGED_ACTION);
        f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        f.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
        registerReceiver(tick, f);
        IntentFilter pf = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        registerReceiver(pkgs, pf);
        battObs = new ContentObserver(h) {
            @Override public void onChange(boolean self) { refreshStatus(); }
        };
        ContentResolver cr = getContentResolver();
        cr.registerContentObserver(Settings.Global.getUriFor("battery"), false, battObs);
        cr.registerContentObserver(Settings.Global.getUriFor("battery_discharging"), false, battObs);
        ((android.media.AudioManager) getSystemService(AUDIO_SERVICE)).registerAudioDeviceCallback(audioCb, h);
        if (panel.isOpen()) panel.build();
        else restoreFocus();
    }

    /** Headphones connected/disconnected: update the status icon right away. */
    private final android.media.AudioDeviceCallback audioCb = new android.media.AudioDeviceCallback() {
        @Override public void onAudioDevicesAdded(android.media.AudioDeviceInfo[] a) { refreshAudio(); }
        @Override public void onAudioDevicesRemoved(android.media.AudioDeviceInfo[] a) { refreshAudio(); }
    };

    private void refreshAudio() {
        status.setAudio(System.currentTimeMillis() < demoAudioUntil ? demoAudio : Audio.route(this));
    }

    @Override protected void onPause() {
        stopAmbient(false);
        hideCountdown(false);
        super.onPause();
        exitMove();
        backdrop.pause();
        panel.cancelMove();       // a rebuild in onResume must not come back half-moved
        hideContent();
        panel.stopMedia();        // no 1 s progress ticks while another app is in front
        h.removeCallbacks(poll);
        try { unregisterReceiver(tick); } catch (Exception ignored) {}
        try { unregisterReceiver(pkgs); } catch (Exception ignored) {}
        if (battObs != null) getContentResolver().unregisterContentObserver(battObs);
        ((android.media.AudioManager) getSystemService(AUDIO_SERVICE)).unregisterAudioDeviceCallback(audioCb);
    }

    /** Each time the home screen comes back, its items rise and fade in (the background stays put). */
    private void playEntrance() {
        if (root == null) return;
        for (int i = 0; i < root.getChildCount(); i++) {
            final View v = root.getChildAt(i);
            if (v == backdrop || v.getVisibility() != View.VISIBLE || v == panel) continue;
            final float a = v.getAlpha();
            if (a == 0f) continue;
            v.animate().cancel();
            v.setAlpha(0f);
            v.setTranslationY(Ui.dp(this, 10));
            v.animate().alpha(a).translationY(0).setDuration(420)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
    }

    // ---------- in-app screensaver (AR Home background) ----------

    private boolean ambient, swallowKeys;
    private final java.util.HashMap<View, Float> ambientAlpha = new java.util.HashMap<>();

    /** Fades everything but the background away; any key brings it back. Instant, unlike a system screensaver. */
    void startAmbient() {
        if (ambient) return;
        ambient = true;
        ambientAlpha.clear();
        for (int i = 0; i < root.getChildCount(); i++) {
            View v = root.getChildAt(i);
            if (v == backdrop || v == panel || v == scrim || v.getVisibility() != View.VISIBLE) continue;
            ambientAlpha.put(v, v.getAlpha());
            v.animate().cancel();
            v.animate().alpha(0f).translationY(Ui.dp(this, 10)).setDuration(700)
                    .setInterpolator(new android.view.animation.AccelerateInterpolator()).start();
        }
        backdrop.setBare(true);
    }

    private void stopAmbient(boolean animate) {
        if (!ambient) return;
        ambient = false;
        for (java.util.Map.Entry<View, Float> en : ambientAlpha.entrySet()) {
            View v = en.getKey();
            v.animate().cancel();
            if (animate) v.animate().alpha(en.getValue()).translationY(0).setDuration(450)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
            else { v.setAlpha(en.getValue()); v.setTranslationY(0); }
        }
        ambientAlpha.clear();
        backdrop.setBare(false);
        if (main.getDescendantFocusability() == ViewGroup.FOCUS_BLOCK_DESCENDANTS && !panel.isOpen()) {
            main.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            if (!cells.isEmpty()) restoreFocus(); else if (status.isShown()) status.requestFocus();
        }
    }

    // ------------------------------------------------------------------ screensaver countdown

    private TextView countdown;
    private int countLeft;
    private final Runnable countTick = new Runnable() {
        @Override public void run() {
            if (countdown == null) return;
            if (--countLeft <= 0) { hideCountdown(false); return; }
            countdown.setText(getString(R.string.saver_in, countLeft));
            h.postDelayed(this, 1000);
        }
    };

    /** "Screensaver" app / Start now: ours starts at once, any other one after Android's minimum idle time. */
    void startSaver() {
        ComponentName now = Power.saver(this);
        if (now != null && now.getPackageName().equals(getPackageName())) startAmbient();
        else saverCountdown();
    }

    /** Small pill at the bottom counting down until the system screensaver kicks in; any key cancels it. */
    void saverCountdown() {
        if (!Power.canWrite(this)) {
            try { startActivity(new Intent(android.provider.Settings.ACTION_DREAM_SETTINGS)); } catch (Exception ignored) {}
            return;
        }
        Power.startSaverSoon(this);
        if (countdown == null) {
            countdown = Ui.text(this, "", 14, Ui.TEXT_DIM, false);
            countdown.setBackground(Ui.round(0xCC15151C, Ui.dp(this, 18)));
            countdown.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 8));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            lp.bottomMargin = Ui.dp(this, 56);
            root.addView(countdown, lp);
        }
        countLeft = 10;
        countdown.setText(getString(R.string.saver_in, countLeft));
        countdown.setAlpha(0f);
        countdown.animate().alpha(1f).setDuration(250).start();
        h.removeCallbacks(countTick);
        h.postDelayed(countTick, 1000);
    }

    private void hideCountdown(boolean cancelled) {
        h.removeCallbacks(countTick);
        if (countdown == null) return;
        final View v = countdown;
        countdown = null;
        v.animate().alpha(0f).setDuration(200).withEndAction(new Runnable() {
            @Override public void run() { root.removeView(v); }
        }).start();
        if (cancelled) Power.restoreAfterStart(this);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (countdown != null && e.getAction() == KeyEvent.ACTION_DOWN) {
            hideCountdown(true);
            swallowKeys = true;
            return true;
        }
        if (ambient && e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getKeyCode() == KeyEvent.KEYCODE_VOLUME_UP || e.getKeyCode() == KeyEvent.KEYCODE_VOLUME_DOWN
                    || e.getKeyCode() == KeyEvent.KEYCODE_VOLUME_MUTE) return super.dispatchKeyEvent(e);
            stopAmbient(true);
            swallowKeys = true;
            return true;
        }
        if (swallowKeys) {                            // the key that woke it must not also act
            if (e.getAction() == KeyEvent.ACTION_UP) swallowKeys = false;
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        // status bar hidden: "up" past the top of the screen opens the quick panel instead
        if (code == KeyEvent.KEYCODE_DPAD_UP && Prefs.statusPos(this) == 2 && !panel.isOpen()
                && movingCell == null && content.getVisibility() != View.VISIBLE && homeAsk == null) {
            openPanel();
            return true;
        }
        return super.onKeyDown(code, e);
    }

    @Override public void onBackPressed() {
        if (homeAsk != null) { ((Runnable) homeAsk.getTag()).run(); return; }
        if (content.getVisibility() == View.VISIBLE) { hideContent(); return; }
        if (movingCell != null) { exitMove(); return; }
        if (panel.isOpen() && !panel.back()) panel.close();
        // home screen: nothing to go back to
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i.getBooleanExtra("start_saver", false)) { if (panel.isOpen()) panel.close(); handleIntent(i); return; }
        boolean scripted = i.hasExtra("set_pins") || i.hasExtra("show_labels") || i.hasExtra("demo_charging") || i.hasExtra("open_panel") || i.hasExtra("ring_style") || i.hasExtra("bg_mode") || i.hasExtra("bg_reset");
        handleIntent(i);
        if (scripted) { buildCards(true); refreshStatus(); return; }
        // Home pressed while already home: close panel and go back to the first card
        if (panel.isOpen()) panel.close();
        lastFocusedPkg = null;
        scroller.smoothScrollTo(0, 0);
        restoreFocus();
    }

    // ------------------------------------------------------------------ glow

    /** Soft brand-coloured light behind the focused card. Kept dim: on AR optics it is emitted light. */
    static class GlowView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float cx = -1, cy = -1;
        private int color = 0;
        private ValueAnimator anim;

        GlowView(Context c) { super(c); }

        void fadeOut() { moveTo(cx, cy, color & 0x00FFFFFF); }

        void moveTo(final float x, final float y, final int c) {
            if (anim != null) anim.cancel();
            final float sx = cx < 0 ? x : cx, sy = cy < 0 ? y : cy;
            final int sc = cx < 0 ? (c & 0x00FFFFFF) : color;
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(260);
            anim.setInterpolator(new DecelerateInterpolator());
            final ArgbEvaluator ev = new ArgbEvaluator();
            anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator a) {
                    float t = (float) a.getAnimatedValue();
                    cx = sx + (x - sx) * t;
                    cy = sy + (y - sy) * t;
                    color = (int) ev.evaluate(t, sc, c);
                    invalidate();
                }
            });
            anim.start();
        }

        @Override protected void onDraw(Canvas canvas) {
            if (cx < 0 || Color.alpha(color) == 0) return;
            // a wide, soft ellipse that fades out slowly (a plain circle looked like a disc)
            float rad = getWidth() * 0.30f;
            int a = Math.round(Color.alpha(color) / 255f * 56 * ambientK);
            int r = Color.red(color), g = Color.green(color), b = Color.blue(color);
            p.setShader(new RadialGradient(0, 0, rad, new int[]{Color.argb(a, r, g, b), Color.argb(a * 6 / 10, r, g, b),
                    Color.argb(a * 22 / 100, r, g, b), Color.argb(a * 5 / 100, r, g, b), Color.argb(0, r, g, b)},
                    new float[]{0f, 0.28f, 0.58f, 0.82f, 1f}, Shader.TileMode.CLAMP));
            canvas.save();
            canvas.translate(cx, cy);
            canvas.scale(1.9f, 0.8f);
            canvas.drawCircle(0, 0, rad, p);
            canvas.restore();
        }
    }

    /** Even brand-coloured halo drawn behind a card (as its cell's background), following the card's scale. */
    static final class CardGlow extends android.graphics.drawable.Drawable {
        private final View card;
        private final int color;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private Bitmap bmp;
        private int margin;
        private float level;
        private android.animation.ValueAnimator anim;

        CardGlow(View card, int brand) {
            this.card = card;
            this.color = brand == 0 ? 0 : (brand & 0x00FFFFFF) | 0xA6000000;
        }

        void animateTo(float target) {
            if (color == 0) return;
            if (anim != null) anim.cancel();
            anim = android.animation.ValueAnimator.ofFloat(level, target);
            anim.setDuration(200);
            anim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(android.animation.ValueAnimator a) {
                    level = (float) a.getAnimatedValue();
                    View cell = (View) card.getParent();
                    if (cell != null && cell.getParent() instanceof View) ((View) cell.getParent()).invalidate();
                }
            });
            anim.start();
        }

        @Override public void draw(Canvas c) {
            if (level <= 0.01f || card.getWidth() == 0) return;
            if (bmp == null) {
                margin = Ui.dp(card.getContext(), 22);
                bmp = Ui.glowBitmap(card.getContext(), card.getWidth(), card.getHeight(), Ui.dp(card.getContext(), 14), margin, color);
            }
            float s = card.getScaleX();
            float cx = card.getLeft() + card.getWidth() / 2f, cy = card.getTop() + card.getHeight() / 2f;
            c.save();
            c.scale(s, s, cx, cy);
            paint.setAlpha(Math.round(255 * level * haloK));
            c.drawBitmap(bmp, card.getLeft() - margin, card.getTop() - margin, paint);
            c.restore();
            if (anim == null || !anim.isRunning()) return;
        }

        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(android.graphics.ColorFilter f) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }
}
