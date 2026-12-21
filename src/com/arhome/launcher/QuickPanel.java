package com.arhome.launcher;

import android.content.Context;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.content.ComponentName;
import android.content.pm.ServiceInfo;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.view.ViewGroup;
import java.util.List;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Side panel (like Google TV's quick settings) opened from the status button. */
public class QuickPanel extends FrameLayout {
    private final HomeActivity host;
    private SliderView volumeSlider;
    private final android.content.BroadcastReceiver volumeRx = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { syncVolume(); }
    };

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getContext().registerReceiver(volumeRx, new android.content.IntentFilter("android.media.VOLUME_CHANGED_ACTION"));
    }

    @Override protected void onDetachedFromWindow() {
        stopMedia();
        try { getContext().unregisterReceiver(volumeRx); } catch (Exception ignored) {}
        super.onDetachedFromWindow();
    }
    private final LinearLayout list;
    private final ScrollView sv;
    private final ArrowsView arrows;
    private boolean inPage;
    private String returnKey;
    private Runnable parent;   // page to return to on BACK (null = main page)
    private final int width;
    private boolean open;
    private View firstRow;

    QuickPanel(HomeActivity a) {
        super(a);
        host = a;
        // 456dp on a normal TV (960dp wide); on narrower layouts keep it to ~55% of the screen
        int sw = a.getResources().getDisplayMetrics().widthPixels;
        width = Math.min(Ui.dp(a, 456), Math.max(Ui.dp(a, 300), sw * 55 / 100));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF141419); // opaque: cards must not show through
        float r = Ui.dp(a, 24);
        bg.setCornerRadius(r);
        setBackground(bg);
        setClipToOutline(true);
        sv = new SnapScrollView(a, 28, 40);
        sv.setVerticalScrollBarEnabled(false);
        // ScrollView keeps the focused row this far from the edges, and fades rows passing under them
        sv.setVerticalFadingEdgeEnabled(true);
        sv.setFadingEdgeLength(Ui.dp(a, 40));
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Ui.dp(a, 14), Ui.dp(a, 8), Ui.dp(a, 14), Ui.dp(a, 16));
        list.setClipChildren(false);
        list.setClipToPadding(false);
        sv.setClipChildren(false);
        sv.setClipToPadding(false);
        sv.addView(list);
        addView(sv, new LayoutParams(-1, -1));
        arrows = new ArrowsView(a);
        addView(arrows, new LayoutParams(-1, -1));
        sv.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override public void onScrollChange(View v, int x, int y, int ox, int oy) { updateArrows(0); }
        });
        setVisibility(GONE);
        setTranslationX(hiddenX());
    }

    /** Off-screen position: panel width plus its right margin and shadow. */
    private float hiddenX() { return width + Ui.dp(getContext(), 80); }

    static int margin(Context c) { return Ui.dp(c, 36); }

    int panelWidth() { return width; }

    boolean isOpen() { return open; }

    void open() {
        build();
        open = true;
        setVisibility(VISIBLE);
        animate().translationX(0).setDuration(220).setInterpolator(new DecelerateInterpolator()).withEndAction(null).start();
        if (firstRow != null && !firstRow.requestFocus()) {
            post(new Runnable() { @Override public void run() { if (open && firstRow != null && list.findFocus() == null) firstRow.requestFocus(); } });
        }
    }

    void close() {
        if (!open) return;
        open = false;
        inPage = false;
        cancelMove();
        arrows.hide();
        stopMedia();
        animate().translationX(hiddenX()).setDuration(180).withEndAction(new Runnable() {
            @Override public void run() { setVisibility(GONE); }
        }).start();
        host.onPanelClosed();
    }

    /**
     * Main page: like Google TV's panel (a grid of tiles, one press = the main action, nothing to scroll)
     * tuned for glasses: the two sliders people touch most go first, tiles are big and stay in the
     * centre of the image, and every option lives in the tile's own sub-page instead of a long list.
     */
    void build() {
        Ui.refreshAccent(getContext());
        stopMedia();
        list.removeAllViews();
        firstRow = null;
        firstSlider = null;
        firstTile = null;
        inPage = false;
        parent = null;
        sv.scrollTo(0, 0);
        if (movingKey == null) arrows.hide();
        final Context c = getContext();
        final boolean glasses = Glasses.present(c), gw = glasses && Glasses.canWrite(c);

        nowPlaying();

        // ---- sliders ----
        if (glasses) section(Glasses.model(c));
        if (gw) {
            // glass_luminance is a 0-based level index (0..lv_num-1); shown 1-based
            final int lv = Math.max(1, Glasses.get(c, Glasses.BRIGHTNESS_MAX, 12));
            slider(IconView.SUN, R.string.brightness, 0, lv - 1, 1, new Level() {
                @Override public int get() { return Math.min(lv - 1, Glasses.get(c, Glasses.BRIGHTNESS, 0)); }
                @Override public boolean set(int v) { return Glasses.set(c, Glasses.BRIGHTNESS, v); }
            });
        }
        final AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        // on a TV the remote and the TV's own menu handle volume; the slider is for the glasses
        volumeSlider = !glasses ? null : slider(IconView.SPEAKER, R.string.volume, 0, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0, new Level() {
            @Override public int get() { return am.getStreamVolume(AudioManager.STREAM_MUSIC); }
            @Override public boolean set(int v) { am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0); return true; }
        });
        if (glasses && !gw) hint(c.getString(R.string.needs_grant));

        // ---- six tiles, user order (hold OK to move) ----
        List<View> tiles = new java.util.ArrayList<>();
        for (String k : Prefs.tileOrder(c)) {
            View t = makeTile(k);
            if (t != null) tiles.add(t);
        }
        grid(tiles, 3);
        firstTile = tiles.isEmpty() ? null : tiles.get(0);
        if (!tiles.isEmpty() && volumeSlider != null) {
            // D-pad down from the sliders goes to the first tile (top-left), not the nearest one
            View first = tiles.get(0);
            first.setId(View.generateViewId());
            ((View) volumeSlider.getParent()).setNextFocusDownId(first.getId());
        }

        // ---- everything else: plain rows ----
        section(c.getString(R.string.options));
        if (gw && Glasses.get(c, Glasses.QUIET_SUPPORTED, 0) == 1) {
            toggle(IconView.MOON, c.getString(R.string.quiet_tile), null, Glasses.get(c, Glasses.QUIET, 0) == 1, new Toggle() {
                @Override public boolean flip(boolean v) { return Glasses.set(c, Glasses.QUIET, v ? 1 : 0); }
            });
        }
        action(IconView.SLIDERS, c.getString(R.string.customize), null, new Runnable() {
            @Override public void run() { customizePage(); }
        });
        if (SleepReceiver.available(c)) {
            action(IconView.POWER, c.getString(R.string.sleep_now), null, new Runnable() {
                @Override public void run() { close(); SleepReceiver.sleepNow(c); }
            });
        }
        action(IconView.GEAR, c.getString(R.string.system_settings), null, settings(Settings.ACTION_SETTINGS));
        firstRow = firstSlider != null ? firstSlider : firstTile;
    }

    private View firstSlider, firstTile;

    /** Back from a sub-page of the main page: rebuild it and focus the row we came from. */
    private Runnable toMain(final String title) {
        return new Runnable() { @Override public void run() { build(); focusTitle(title); } };
    }

    private View makeTile(String k) {
        final Context c = getContext();
        switch (k) {
            case "wifi":
                if (host.onEthernet())     // wired: say so, instead of a Wi-Fi tile reading "Ethernet"
                    return tile(k, IconView.ETHERNET, c.getString(R.string.ethernet), c.getString(R.string.connected), true,
                            settings(Settings.ACTION_WIFI_SETTINGS));
                return tile(k, IconView.WIFI, c.getString(R.string.wifi), host.wifiShort(), host.wifiOn(),
                        settings(Settings.ACTION_WIFI_SETTINGS));
            case "audio":
                return tile(k, IconView.HEADPHONES, c.getString(R.string.audio_output), Audio.currentOutput(c), Audio.route(c) != 0,
                        new Runnable() { @Override public void run() { audioPage(); } });
            case "bt":
                return tile(k, IconView.BT, c.getString(R.string.bluetooth), c.getString(R.string.bt_tile_sub), Audio.route(c) == 1,
                        new Runnable() { @Override public void run() { Audio.openAccessories(c, false); } });
            case "timer": {
                if (!SleepReceiver.available(c)) return null;
                int left = SleepReceiver.minutesLeft(c);
                return tile(k, IconView.TIMER, c.getString(R.string.timer_tile),
                        left > 0 ? HomeActivity.duration(c, left) : c.getString(R.string.off), left > 0,
                        new Runnable() { @Override public void run() { timerPage(); } });
            }
            case "idle": {
                if (!Power.canWrite(c)) return null;
                int m = Power.idleOff(c);
                return tile(k, IconView.MOON, c.getString(R.string.idle_tile),
                        m == Power.NEVER ? c.getString(R.string.never) : HomeActivity.duration(c, m), m != Power.NEVER,
                        new Runnable() { @Override public void run() { idlePage(); } });
            }
            case "saver": {
                if (!Power.canWrite(c)) {   // installed without adb: Android's own screensaver settings
                    final Intent ds = new Intent(android.provider.Settings.ACTION_DREAM_SETTINGS);
                    if (ds.resolveActivity(c.getPackageManager()) == null) return null;
                    return tile(k, IconView.IMAGE, c.getString(R.string.screensaver), c.getString(R.string.system_settings), false,
                            new Runnable() { @Override public void run() { close(); try { c.startActivity(ds.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {} } });
                }
                if (Power.savers(c).isEmpty()) return null;
                boolean on = Power.saverEnabled(c);
                return tile(k, IconView.IMAGE, c.getString(R.string.screensaver), on ? saverName(c) : c.getString(R.string.off), on,
                        new Runnable() { @Override public void run() { saverPage(); } });
            }
        }
        return null;
    }

    // ---------- tiles ----------

    /** Ui.ACCENT blended ~40% toward white: the focus ring of the tiles. */
    private static int lightAccent() {
        int a = Ui.ACCENT;
        int r = (a >> 16 & 255) + (255 - (a >> 16 & 255)) * 40 / 100;
        int g = (a >> 8 & 255) + (255 - (a >> 8 & 255)) * 40 / 100;
        int b = (a & 255) + (255 - (a & 255)) * 40 / 100;
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private String movingKey;
    private boolean swallowUp;
    private boolean animateMove;
    private static final float MOVE_SCALE = 1.05f;

    /** A Google-TV-style tile: icon, title and state. Press = open it; hold OK = move it. */
    private View tile(final String key, int icon, String title, String sub, final boolean active, final Runnable click) {
        final Context c = getContext();
        final boolean moving = key.equals(movingKey);
        final LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(Ui.dp(c, 12), Ui.dp(c, 11), Ui.dp(c, 8), Ui.dp(c, 9));
        t.setMinimumHeight(Ui.dp(c, 84));
        t.setFocusable(true);
        t.setClickable(true);
        t.setTag(R.id.key, key);
        t.setContentDescription(title + ", " + sub);
        final IconView iv = new IconView(c, icon);
        iv.setColor(active ? Ui.ACCENT : Ui.TEXT_DIM);
        t.addView(iv, new LinearLayout.LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24)));
        final TextView tt = Ui.text(c, title, 14, Ui.TEXT, true);
        tt.setSingleLine(true);
        tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tt.setPadding(0, Ui.dp(c, 8), 0, 0);
        t.addView(tt);
        final TextView st = Ui.text(c, sub, 12, active ? Ui.ACCENT : Ui.TEXT_DIM, false);
        st.setSingleLine(true);
        st.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(st);
        final int idle = active ? Ui.accentAlpha(0x24) : 0x0FFFFFFF;
        if (moving) {
            // moving: accent tint + accent stroke, slightly larger; the others are dimmed
            GradientDrawable mbg = Ui.round(Ui.accentAlpha(0x40), Ui.dp(c, 16));
            mbg.setStroke(Ui.dp(c, 2), Ui.ACCENT);
            t.setBackground(mbg);
            if (animateMove) {
                animateMove = false;
                t.animate().scaleX(MOVE_SCALE).scaleY(MOVE_SCALE).setDuration(160).start();
            } else {
                t.setScaleX(MOVE_SCALE);
                t.setScaleY(MOVE_SCALE);
            }
        } else {
            t.setBackground(Ui.round(idle, Ui.dp(c, 16)));
            if (movingKey != null) t.setAlpha(0.45f);
        }
        t.setOnFocusChangeListener(new OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean f) {
                if (moving) { iv.setColor(Ui.TEXT); return; }
                GradientDrawable bg = Ui.round(f ? 0x33FFFFFF : idle, Ui.dp(c, 16));
                if (f) bg.setStroke(Ui.dp(c, 3), lightAccent());
                t.setBackground(bg);
                iv.setColor(f ? Ui.TEXT : (active ? Ui.ACCENT : Ui.TEXT_DIM));
            }
        });
        t.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { if (movingKey == null) click.run(); }
        });
        t.setOnLongClickListener(new OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                if (movingKey == null) { swallowUp = true; startMove(key); }
                return true;
            }
        });
        t.setOnKeyListener(new OnKeyListener() {
            @Override public boolean onKey(View v, int code, KeyEvent e) {
                boolean up = e.getAction() == KeyEvent.ACTION_UP;
                if (code == KeyEvent.KEYCODE_MENU) {
                    if (up) { if (movingKey == null) startMove(key); else endMove(); }
                    return true;
                }
                if (!key.equals(movingKey)) return false;
                boolean ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER;
                if (ok) {
                    if (up) { if (swallowUp) swallowUp = false; else endMove(); }
                    return true;
                }
                int d = code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1
                        : code == KeyEvent.KEYCODE_DPAD_UP ? -3 : code == KeyEvent.KEYCODE_DPAD_DOWN ? 3 : 0;
                if (d == 0) return false;
                if (!up) moveTile(key, d);
                return true;
            }
        });
        return t;
    }

    private void startMove(String key) {
        movingKey = key;
        animateMove = true;
        rebuildKeepFocus(key);
    }

    private void endMove() {
        String k = movingKey;
        movingKey = null;
        swallowUp = false;
        animateMove = false;
        arrows.hide();
        if (k != null) rebuildKeepFocus(k);
    }

    /** Swaps the moving tile with the one {@code d} places away among the tiles actually shown. */
    private void moveTile(String key, int d) {
        Context c = getContext();
        List<String> all = Prefs.tileOrder(c);
        List<String> shown = new java.util.ArrayList<>();
        for (String k : all) if (findKey(k) != null) shown.add(k);
        int i = shown.indexOf(key), j = i + d;
        if (i < 0 || j < 0 || j >= shown.size() || (Math.abs(d) == 1 && i / 3 != j / 3)) {
            bump(findKey(key), d);                           // can't go there: a small nudge says so
            return;
        }
        final String other = shown.get(j);
        final int[] from = loc(findKey(key)), fromOther = loc(findKey(other));
        int ai = all.indexOf(key), aj = all.indexOf(other);
        all.set(ai, other);
        all.set(aj, key);
        Prefs.setTileOrder(c, all);
        arrows.hide();
        rebuildKeepFocus(key, false);
        // slide both tiles from where they were, so the swap can be followed
        final String k = key;
        list.post(new Runnable() {
            @Override public void run() {
                slideFrom(findKey(k), from);
                slideFrom(findKey(other), fromOther);
                updateArrows(190);
            }
        });
    }

    private static int[] loc(View v) {
        int[] a = new int[2];
        if (v != null) v.getLocationInWindow(a);
        return a;
    }

    private static void slideFrom(View v, int[] from) {
        if (v == null) return;
        int[] now = loc(v);
        v.setTranslationX(from[0] - now[0]);
        v.setTranslationY(from[1] - now[1]);
        v.animate().translationX(0).translationY(0).setDuration(170)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private void bump(View v, int d) {
        if (v == null) return;
        float px = Ui.dp(getContext(), 6);
        boolean horizontal = Math.abs(d) == 1;
        float dx = horizontal ? Math.signum(d) * px : 0, dy = horizontal ? 0 : Math.signum(d) * px;
        v.animate().cancel();
        v.animate().translationX(dx).translationY(dy).setDuration(70).start();
        final View t = v;
        t.postDelayed(new Runnable() {
            @Override public void run() { t.animate().translationX(0).translationY(0).setDuration(110).start(); }
        }, 70);
    }

    private void grid(List<View> tiles, int cols) {
        Context c = getContext();
        int gap = Ui.dp(c, 16);
        for (int i = 0; i < tiles.size(); i += cols) {
            LinearLayout r = new LinearLayout(c);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setClipChildren(false);
            for (int j = 0; j < cols; j++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
                if (j > 0) lp.leftMargin = gap;
                if (i + j < tiles.size()) r.addView(tiles.get(i + j), lp);
                else r.addView(new View(c), lp);
            }
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
            rl.topMargin = i == 0 ? Ui.dp(c, 14) : gap;
            list.addView(r, rl);
        }
    }

    private void rebuildKeepFocus(String key) { rebuildKeepFocus(key, true); }

    private void rebuildKeepFocus(String key, boolean arrowsNow) {
        boolean anim = animateMove;           // build() consumes the flag
        build();
        View v = findKey(key);
        if (v != null) v.requestFocus();
        if (movingKey != null && arrowsNow) updateArrows(anim ? 200 : 0);
    }

    /** Leaves move mode without rebuilding (activity paused, panel closing). */
    void cancelMove() {
        movingKey = null;
        swallowUp = false;
        animateMove = false;
        arrows.hide();
    }

    /** Redraws the chevrons from the current state once the rebuilt tile has been laid out. */
    private void updateArrows(int delay) {
        if (movingKey == null) return;
        arrows.removeCallbacks(arrowsJob);
        arrowsJob = new Runnable() {
            @Override public void run() {
                if (movingKey == null || inPage) { arrows.hide(); return; }
                View t = findKey(movingKey);
                if (t == null || t.getWidth() == 0) { arrows.hide(); return; }
                List<String> shown = new java.util.ArrayList<>();
                for (String k : Prefs.tileOrder(getContext())) if (findKey(k) != null) shown.add(k);
                int i = shown.indexOf(movingKey), n = shown.size();
                int[] a = new int[2], b = new int[2];
                t.getLocationInWindow(a);
                arrows.getLocationInWindow(b);
                arrows.show(a[0] - b[0], a[1] - b[1], t.getWidth() * t.getScaleX(), t.getHeight() * t.getScaleY(),
                        i % 3 > 0, i >= 0 && i % 3 < 2 && i + 1 < n, i - 3 >= 0, i >= 0 && i + 3 < n);
            }
        };
        arrows.postDelayed(arrowsJob, delay);
    }

    private Runnable arrowsJob;

    /** Chevrons around the tile being moved (same style as the Home move arrows), only where it can move. */
    static class ArrowsView extends View {
        // report no size of its own so the panel wraps its content (FrameLayout then sizes this to match)
        @Override protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getMode(w) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(w) : 0,
                    MeasureSpec.getMode(h) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(h) : 0);
        }
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private float x, y, w, h;
        private boolean left, right, up, down, visible;

        ArrowsView(Context c) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(Ui.TEXT);
        }

        void show(float x, float y, float w, float h, boolean left, boolean right, boolean up, boolean down) {
            this.x = x; this.y = y; this.w = w; this.h = h;
            this.left = left; this.right = right; this.up = up; this.down = down;
            visible = true;
            invalidate();
        }

        void hide() { visible = false; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            if (!visible) return;
            float d = getResources().getDisplayMetrics().density, s = 7 * d, k = 5 * d, off = 5 * d;
            float cx = x + w / 2, cy = y + h / 2;
            p.setStrokeWidth(3 * d);
            if (left) {
                path.reset();
                path.moveTo(x - off, cy - s); path.lineTo(x - off - k, cy); path.lineTo(x - off, cy + s);
                c.drawPath(path, p);
            }
            if (right) {
                path.reset();
                path.moveTo(x + w + off, cy - s); path.lineTo(x + w + off + k, cy); path.lineTo(x + w + off, cy + s);
                c.drawPath(path, p);
            }
            if (up) {
                path.reset();
                path.moveTo(cx - s, y - off); path.lineTo(cx, y - off - k); path.lineTo(cx + s, y - off);
                c.drawPath(path, p);
            }
            if (down) {
                path.reset();
                path.moveTo(cx - s, y + h + off); path.lineTo(cx, y + h + off + k); path.lineTo(cx + s, y + h + off);
                c.drawPath(path, p);
            }
        }
    }

    private View findKey(String key) {
        java.util.ArrayList<View> all = new java.util.ArrayList<>();
        list.addFocusables(all, View.FOCUS_DOWN);
        for (View v : all) if (key.equals(v.getTag(R.id.key))) return v;
        return null;
    }

    /** Focus the row whose title is {@code title} (used when coming back from a nested page). */
    private void focusTitle(String title) {
        java.util.ArrayList<View> all = new java.util.ArrayList<>();
        list.addFocusables(all, View.FOCUS_DOWN);
        for (View v : all) if (hasText(v, title)) { v.requestFocus(); return; }
    }

    private static boolean hasText(View v, String t) {
        if (v instanceof TextView) return t.contentEquals(((TextView) v).getText());
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) if (hasText(g.getChildAt(i), t)) return true;
        }
        return false;
    }

    private String saverName(Context c) {
        ComponentName cur = Power.saver(c);
        for (ServiceInfo si : Power.savers(c))
            if (cur != null && cur.getPackageName().equals(si.packageName) && cur.getClassName().equals(si.name)) return Power.saverName(c, si);
        return c.getString(R.string.on);
    }

    // ---------- option pages ----------

    private static final int[] TIMER_MIN = {0, 20, 30, 45, 60, 90, 120};

    private void timerPage() {
        final Context c = getContext();
        openPage(c.getString(R.string.sleep_timer), null);
        int left = SleepReceiver.minutesLeft(c);
        if (left > 0) hint(c.getString(R.string.sleep_in, HomeActivity.duration(c, left)), Ui.ACCENT);
        for (final int m : TIMER_MIN) {
            action(m == 0 ? IconView.POWER : IconView.TIMER, m == 0 ? c.getString(R.string.off) : HomeActivity.duration(c, m), null, new Runnable() {
                @Override public void run() { SleepReceiver.schedule(c, m); timerPage(); }
            });
            if (m == 0 && left <= 0) attach(checkMark(c));
        }
        if (SleepReceiver.available(c)) {
            section(c.getString(R.string.power_tile));
            action(IconView.POWER, c.getString(R.string.sleep_now), c.getString(R.string.sleep_now_sub), new Runnable() {
                @Override public void run() { close(); SleepReceiver.sleepNow(c); }
            });
        }
        focusCheckedOrFirst();
    }

    private void idlePage() {
        final Context c = getContext();
        openPage(c.getString(R.string.idle_off), null);
        hint(c.getString(Power.saverEnabled(c) ? R.string.idle_hint_saver : R.string.idle_hint), Ui.TEXT_DIM);
        int cur = Power.idleOff(c);
        for (final int m : IDLE_MIN) {
            action(m == 0 ? IconView.POWER : IconView.MOON,
                    m == 0 ? c.getString(R.string.never) : c.getString(R.string.idle_after, HomeActivity.duration(c, m)), null,
                    new Runnable() { @Override public void run() { Power.setIdleOff(c, m); idlePage(); } });
            if (m == cur) attach(checkMark(c));
        }
        focusCheckedOrFirst();
    }

    private static final int[] ACCENT_NAMES = {R.string.accent_dynamic, R.string.accent_cyan, R.string.accent_blue,
            R.string.accent_violet, R.string.accent_pink, R.string.accent_amber, R.string.accent_green, R.string.accent_white};

    private String accentName(Context c, int i) {
        if (i == Ui.ACCENT_CUSTOM) return c.getString(R.string.accent_custom);
        if (i == Ui.ACCENT_BG) return c.getString(R.string.accent_from_bg);
        return c.getString(ACCENT_NAMES[i > 0 && i < ACCENT_NAMES.length ? i : Ui.DEFAULT_ACCENT]);
    }

    /** Colour dot in place of the row icon. */
    private void leadSwatch(View row, int color) {
        Context c = getContext();
        View dot = new View(c);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        g.setStroke(Ui.dp(c, 1), 0x40FFFFFF);
        dot.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22));
        lp.leftMargin = Ui.dp(c, 1);
        lp.rightMargin = Ui.dp(c, 15);
        lp.gravity = android.view.Gravity.CENTER_VERTICAL;
        ((LinearLayout) row).addView(dot, 0, lp);
    }

    /** Look and behaviour of AR Home itself. */
    private void customizePage() {
        final Context c = getContext();
        openPage(c.getString(R.string.customize), toMain(c.getString(R.string.customize)));
        final View first = toggle(IconView.LABELS, c.getString(R.string.show_labels), null, Prefs.showLabels(c), new Toggle() {
            @Override public boolean flip(boolean v) { Prefs.setShowLabels(c, v); host.onLabelsChanged(); return true; }
        });
        if (first != null) first.requestFocus();
        toggle(IconView.GLOW, c.getString(R.string.glow), c.getString(R.string.glow_sub), Prefs.glow(c), new Toggle() {
            @Override public boolean flip(boolean v) { Prefs.setGlow(c, v); host.onLookChanged(); return true; }
        });
        if (host.hasBattery()) {
            toggle(IconView.BATTERY, c.getString(R.string.batt_warn), c.getString(R.string.batt_warn_sub), Prefs.lowBatteryOn(c), new Toggle() {
                @Override public boolean flip(boolean v) { Prefs.setLowBatteryOn(c, v); return true; }
            });
        }
        final int[] appPos = {R.string.pos_center, R.string.pos_top, R.string.pos_bottom};
        cycle(IconView.GRID, c.getString(R.string.apps_pos), appPos, Prefs.appsPos(c), new Cycle() {
            @Override public void set(int v) { Prefs.setAppsPos(c, v); host.onLookChanged(); }
        });
        action(IconView.BAR, c.getString(R.string.top_bar), null, new Runnable() {
            @Override public void run() { topBarPage(); }
        });
        int bm = Prefs.bgMode(c);
        String bgSub = bm == Backdrop.BLACK ? c.getString(R.string.bg_color) + " (" + c.getString(R.string.bg_black) + ")"
                : bm == Backdrop.COLOR ? c.getString(R.string.bg_color) + String.format(" (#%06X)", Prefs.bgColor(c) & 0xFFFFFF)
                : bgName(c, bm);
        action(IconView.IMAGE, c.getString(R.string.background), bgSub, new Runnable() {
            @Override public void run() { backgroundPage(); }
        });
        View ar = action(-1, c.getString(R.string.accent), accentName(c, Prefs.accent(c)), new Runnable() {
            @Override public void run() { accentPage(); }
        });
        leadSwatch(ar, Ui.ACCENT);
        action(IconView.GRID, c.getString(R.string.edit_home), null, new Runnable() {
            @Override public void run() { host.openPicker(); }
        });
        if (!HomeButton.on(c)) {
            action(IconView.HOME, c.getString(R.string.home_use), c.getString(R.string.home_use_sub), new Runnable() {
                @Override public void run() { close(); HomeButton.enable(host); }
            });
        } else if (!Ui.stockHome(c).isEmpty() && Ui.usable(c, Ui.stockHome(c))) {
            action(IconView.HOME, c.getString(R.string.use_stock), c.getString(R.string.use_stock_sub), new Runnable() {
                @Override public void run() { close(); HomeKeyService.openStock(c); }
            });
        }
        firstRow = null;
    }

    interface Cycle { void set(int v); }

    /** A row whose value changes on each press (shown as its subtitle). */
    private View cycle(int icon, String title, final int[] names, int cur, final Cycle cb) {
        final Context c = getContext();
        final int[] v = {Math.max(0, Math.min(names.length - 1, cur))};
        final View row = action(icon, title, c.getString(names[v[0]]), null);
        row.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View x) {
                v[0] = (v[0] + 1) % names.length;
                ((TextView) row.getTag()).setText(names[v[0]]);
                cb.set(v[0]);
            }
        });
        return row;
    }

    // ---------- status bar ----------

    /** What the top bar shows; the settings button always stays (it opens this panel). */
    private void topBarPage() {
        final Context c = getContext();
        final String title = c.getString(R.string.top_bar);
        openPage(title, new Runnable() {
            @Override public void run() { customizePage(); focusTitle(title); }
        });
        final int[] pos = {R.string.pos_top, R.string.pos_bottom, R.string.pos_hidden};
        View first = cycle(IconView.BAR, c.getString(R.string.status_pos), pos, Prefs.statusPos(c), new Cycle() {
            @Override public void set(int v) { Prefs.setStatusPos(c, v); host.onLookChanged(); }
        });
        toggle(IconView.CLOCK, c.getString(R.string.tb_clock), null, Prefs.showClock(c), new Toggle() {
            @Override public boolean flip(boolean v) { Prefs.setShowClock(c, v); host.onLookChanged(); return true; }
        });
        toggle(IconView.CALENDAR, c.getString(R.string.tb_date), null, Prefs.showDate(c), new Toggle() {
            @Override public boolean flip(boolean v) { Prefs.setShowDate(c, v); host.onLookChanged(); return true; }
        });
        toggle(IconView.CLOUD, c.getString(R.string.tb_weather), c.getString(R.string.tb_weather_sub), Prefs.topWeather(c), new Toggle() {
            @Override public boolean flip(boolean v) { Prefs.setTopWeather(c, v); if (v) Weather.reset(c); host.onLookChanged(); return true; }
        });
        action(IconView.CLOUD, c.getString(R.string.wx_loc), Weather.placeLabel(c), new Runnable() {
            @Override public void run() { locationPage(); }
        });
        if (host.hasBattery()) {
            toggle(IconView.BATTERY, c.getString(R.string.tb_battery), null, Prefs.topBattery(c), new Toggle() {
                @Override public boolean flip(boolean v) { Prefs.setTopBattery(c, v); host.onLookChanged(); return true; }
            });
        }
        toggle(IconView.WIFI, c.getString(R.string.tb_net), c.getString(R.string.tb_net_sub), Prefs.topNet(c), new Toggle() {
            @Override public boolean flip(boolean v) { Prefs.setTopNet(c, v); host.onLookChanged(); return true; }
        });
        toggle(IconView.HEADPHONES, c.getString(R.string.tb_audio), c.getString(R.string.tb_audio_sub), Prefs.topAudio(c), new Toggle() {
            @Override public boolean flip(boolean v) { Prefs.setTopAudio(c, v); host.onLookChanged(); return true; }
        });
        hint(c.getString(R.string.status_hidden_hint), Ui.TEXT_DIM);
        if (first != null) first.requestFocus();
        firstRow = null;
    }

    // ---------- weather location ----------

    private void locationPage() {
        final Context c = getContext();
        final String title = c.getString(R.string.wx_loc);
        openPage(title, new Runnable() {
            @Override public void run() { topBarPage(); focusTitle(c.getString(R.string.wx_loc)); }
        });
        boolean manual = Weather.manual(c);
        String auto = Weather.autoCity(c);
        View autoRow = action(-1, c.getString(R.string.wx_loc_auto),
                auto.isEmpty() ? c.getString(R.string.wx_loc_auto_sub) : c.getString(R.string.wx_loc_auto_sub) + " \u00B7 " + auto,
                new Runnable() {
                    @Override public void run() { Weather.setAuto(c); host.onLookChanged(); back(); }
                });
        if (!manual) attach(checkMark(c));
        View cityRow = null;
        if (manual) {
            cityRow = action(-1, Weather.manualCity(c), null, null);
            attach(checkMark(c));
        }
        section(c.getString(R.string.wx_loc_search));
        final android.widget.EditText ed = new android.widget.EditText(c);
        ed.setSingleLine(true);
        ed.setTextSize(16);
        ed.setTextColor(Ui.TEXT);
        ed.setHintTextColor(Ui.TEXT_DIM);
        ed.setHint(R.string.wx_loc_hint);
        ed.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        ed.setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 16), Ui.dp(c, 12));
        ed.setBackground(Ui.round(0x14FFFFFF, Ui.dp(c, 14)));
        ed.setOnFocusChangeListener(new OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean f) {
                ed.setBackground(Ui.round(f ? Ui.ROW_FOCUS : 0x14FFFFFF, Ui.dp(c, 14)));
            }
        });
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-1, -2);
        el.setMargins(Ui.dp(c, 4), Ui.dp(c, 2), Ui.dp(c, 4), Ui.dp(c, 4));
        list.addView(ed, el);
        final int resultsAt = list.getChildCount();
        ed.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int id, KeyEvent e) {
                final String q = ed.getText().toString().trim();
                if (q.isEmpty()) return true;
                ((android.view.inputmethod.InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE))
                        .hideSoftInputFromWindow(ed.getWindowToken(), 0);
                while (list.getChildCount() > resultsAt) list.removeViewAt(resultsAt);
                hint(c.getString(R.string.wx_loc_searching), Ui.TEXT_DIM);
                Weather.search(c, q, new Weather.Results() {
                    @Override public void done(final List<Weather.Place> found) {
                        if (!inPage || ed.getParent() != list) return;   // page closed meanwhile
                        while (list.getChildCount() > resultsAt) list.removeViewAt(resultsAt);
                        if (found == null || found.isEmpty()) {
                            hint(c.getString(found == null ? R.string.wx_loc_error : R.string.wx_loc_none), Ui.TEXT_DIM);
                            return;
                        }
                        View firstHit = null;
                        for (final Weather.Place p : found) {
                            View row = action(-1, p.name, p.region, new Runnable() {
                                @Override public void run() { Weather.setManual(c, p); host.onLookChanged(); back(); }
                            });
                            if (firstHit == null) firstHit = row;
                        }
                        firstHit.requestFocus();
                    }
                });
                return true;
            }
        });
        if (manual && cityRow != null) cityRow.requestFocus(); else autoRow.requestFocus();
        firstRow = null;
    }

    // ---------- background ----------

    private static final int[] RAINBOW = {0xFFFF5A5A, 0xFFFFC145, 0xFF6EE7A8, 0xFF5CD3F2, 0xFF7AA7FF, 0xFFB794FF, 0xFFFF86BF, 0xFFFF5A5A};
    private static final int[] DIM_NAMES = {R.string.dim_light, R.string.dim_medium, R.string.dim_strong};

    private String bgName(Context c, int mode) {
        switch (mode) {
            case Backdrop.APP: return c.getString(R.string.bg_app);
            case Backdrop.COLOR: return c.getString(R.string.bg_color);
            case Backdrop.DAILY: return c.getString(R.string.bg_daily);
            case Backdrop.ART: return c.getString(R.string.bg_art);
            case Backdrop.PHOTO: return c.getString(R.string.bg_photo);
            case Backdrop.PINNED: return c.getString(R.string.bg_pinned_pic);
            default: return c.getString(R.string.bg_black);
        }
    }

    private String wallSub(Context c, int mode, int fallback) {
        // short: "Aurora boreal sobre Hamnøy, en Noruega" without the photographer credit
        String cap = Prefs.shortCaption(c, mode);
        return cap.isEmpty() ? c.getString(fallback) : cap;
    }

    private void backgroundPage() {
        final Context c = getContext();
        final String title = c.getString(R.string.background);
        openPage(title, new Runnable() {
            @Override public void run() { customizePage(); focusTitle(title); }
        });
        final int mode = Prefs.bgMode(c);
        View first = null;
        if (mode != Backdrop.BLACK) {
            first = toggle(IconView.MOTION, c.getString(R.string.bg_motion), c.getString(R.string.bg_motion_sub), Prefs.bgMotion(c), new Toggle() {
                @Override public boolean flip(boolean v) { Prefs.setBgMotion(c, v); host.onBackdropChanged(); return true; }
            });
            final View dimRow = action(IconView.SUN, c.getString(R.string.bg_dim), c.getString(DIM_NAMES[Prefs.bgDim(c)]), null);
            dimRow.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    int n = (Prefs.bgDim(c) + 1) % 3;
                    Prefs.setBgDim(c, n);
                    ((TextView) dimRow.getTag()).setText(DIM_NAMES[n]);
                    host.onBackdropChanged();
                }
            });
            if (mode == Backdrop.DAILY || mode == Backdrop.ART || mode == Backdrop.PINNED)
                cycle(IconView.IMAGE, c.getString(R.string.bg_caption), new int[]{R.string.pos_bleft, R.string.pos_bright, R.string.cap_off}, Prefs.capPos(c), new Cycle() {
                    @Override public void set(int v) { Prefs.setCapPos(c, v); host.onLookChanged(); }
                });
            section(c.getString(R.string.bg_choose));
        }
        View sel = null;
        // first option: a plain colour, which can also be "no background"
        final boolean plain = mode == Backdrop.BLACK || mode == Backdrop.COLOR;
        String colSub = mode == Backdrop.COLOR ? String.format("#%06X", Prefs.bgColor(c) & 0xFFFFFF) : c.getString(R.string.bg_black);
        View colorRow = action(-1, c.getString(R.string.bg_color), colSub, new Runnable() {
            @Override public void run() { bgColorPage(); }
        });
        leadSwatch(colorRow, mode == Backdrop.COLOR ? Prefs.bgColor(c) : 0xFF000000);
        if (plain) { attach(checkMark(c)); sel = colorRow; }
        sel = bgOption(IconView.GLOW, Backdrop.APP, c.getString(R.string.bg_app), c.getString(R.string.bg_app_sub), mode, sel, null);
        sel = bgOption(IconView.LANDSCAPE, Backdrop.DAILY, c.getString(R.string.bg_daily), wallSub(c, Backdrop.DAILY, R.string.bg_daily_sub), mode, sel, null);
        if (mode == Backdrop.DAILY) picker(sel, Backdrop.DAILY);
        sel = bgOption(IconView.PAINTING, Backdrop.ART, c.getString(R.string.bg_art), wallSub(c, Backdrop.ART, R.string.bg_art_sub), mode, sel, null);
        if (mode == Backdrop.ART) picker(sel, Backdrop.ART);
        if (Wallpapers.file(c, Backdrop.PINNED).exists() || mode == Backdrop.PINNED)
            sel = bgOption(IconView.PIN, Backdrop.PINNED, c.getString(R.string.bg_pinned_pic), wallSub(c, Backdrop.PINNED, R.string.bg_pinned_sub), mode, sel, null);
        sel = bgOption(IconView.FOLDER, Backdrop.PHOTO, c.getString(R.string.bg_photo), c.getString(R.string.bg_photo_sub), mode, sel, new Runnable() {
            @Override public void run() { close(); host.openPhotos(); }
        });
        if (mode == Backdrop.DAILY || mode == Backdrop.ART) hint(c.getString(R.string.bg_pick_hint), Ui.TEXT_DIM);
        if (first != null) first.requestFocus(); else if (sel != null) sel.requestFocus();
        firstRow = null;
    }

    /** Left / right on the chosen daily picture steps through other pictures; "‹ 2/8 ›" replaces the check mark. */
    private void picker(final View row, final int which) {
        final Context c = getContext();
        final LinearLayout r = (LinearLayout) row;
        r.removeViewAt(r.getChildCount() - 1);                 // the check mark
        final TextView pos = Ui.text(c, "", 14, Ui.ACCENT, true);
        pos.setPadding(Ui.dp(c, 8), 0, Ui.dp(c, 4), 0);
        r.addView(pos);
        final TextView sub = (TextView) r.getTag();
        final Runnable show = new Runnable() {
            @Override public void run() {
                int n = Prefs.wallCount(c, which), p = Prefs.wallPick(c, which) % Math.max(1, n);
                pos.setText("\u2039  " + (p + 1) + "/" + n + "  \u203A");
                if (!Wallpapers.stale(c, which)) sub.setText(wallSub(c, which, R.string.bg_daily_sub));
            }
        };
        show.run();
        Wallpapers.onSaved = new Runnable() {
            @Override public void run() { if (r.isAttachedToWindow()) show.run(); }
        };
        r.setOnLongClickListener(new OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                if (!Wallpapers.pin(c, which)) return true;
                Prefs.setBgMode(c, Backdrop.PINNED);
                host.onBackdropChanged();
                android.widget.Toast.makeText(c, R.string.bg_pinned, android.widget.Toast.LENGTH_SHORT).show();
                backgroundPage();
                focusTitle(c.getString(R.string.bg_pinned_pic));
                return true;
            }
        });
        r.setOnKeyListener(new OnKeyListener() {
            @Override public boolean onKey(View v, int code, KeyEvent e) {
                int d = code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
                if (d == 0) return false;
                if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
                int n = Math.max(1, Prefs.wallCount(c, which));
                Prefs.setWallPick(c, which, (Prefs.wallPick(c, which) % n + d + n) % n);
                show.run();
                sub.setText(R.string.bg_loading);
                host.onBackdropChanged();
                return true;
            }
        });
    }

    /** One choice of the background list; returns the row if it is the current one, else {@code sel}. */
    private View bgOption(int icon, final int value, String title, String sub, int mode, View sel, final Runnable custom) {
        final Context c = getContext();
        View row = action(icon, title, sub, new Runnable() {
            @Override public void run() {
                if (custom != null) { custom.run(); return; }
                Prefs.setBgMode(c, value);
                host.onBackdropChanged();
                String t = bgName(c, value);
                backgroundPage();
                focusTitle(t);
            }
        });
        if (value == mode) { attach(checkMark(c)); return row; }
        return sel;
    }

    /** Custom colour page: "No background" on top, then the colour sliders; touching a slider turns the colour on. */
    private void bgColorPage() {
        final Context c = getContext();
        final String t = c.getString(R.string.bg_color);
        final boolean[] ready = {false};
        colorPage(t, Prefs.bgColor(c), new ColorSink() {
            @Override public void set(int col) {
                Prefs.setBgColor(c, col);
                if (!ready[0]) { ready[0] = true; return; }   // first call is just the initial draw
                if (Prefs.bgMode(c) != Backdrop.COLOR) {
                    Prefs.setBgMode(c, Backdrop.COLOR);
                    host.onBackdropChanged();
                    if (noneCheck != null) noneCheck.setVisibility(INVISIBLE);
                }
                host.backdrop.preview(col);
            }
        }, new Runnable() { @Override public void run() { backgroundPage(); focusTitle(t); } }, 0.1f, new Runnable() {
            @Override public void run() {
                Prefs.setBgMode(c, Backdrop.BLACK);
                host.onBackdropChanged();
                if (noneCheck != null) noneCheck.setVisibility(VISIBLE);
            }
        }, Prefs.bgMode(c) != Backdrop.COLOR);
    }

    private View noneCheck;

    interface ColorSink { void set(int color); }

    /** Hue, intensity and brightness sliders with a live preview. {@code minV} keeps accents readable. */
    private void colorPage(String title, int initial, final ColorSink sink, Runnable parentPage, final float minV) {
        colorPage(title, initial, sink, parentPage, minV, null, false);
    }

    private void colorPage(String title, int initial, final ColorSink sink, Runnable parentPage, final float minV, Runnable none, boolean noneOn) {
        final Context c = getContext();
        openPage(title, parentPage);
        noneCheck = null;
        View noneRow = null;
        if (none != null) {
            noneRow = action(-1, c.getString(R.string.bg_black), null, none);
            leadSwatch(noneRow, 0xFF000000);
            attach(checkMark(c));
            LinearLayout nr = (LinearLayout) noneRow;
            noneCheck = nr.getChildAt(nr.getChildCount() - 1);
            noneCheck.setVisibility(noneOn ? VISIBLE : INVISIBLE);
        }
        float[] hsv = new float[3];
        Color.colorToHSV(initial, hsv);
        final int[] hsv3 = {Math.round(hsv[0] / 5f) % 72, Math.round(hsv[1] * 20),
                Math.max(0, Math.min(20, Math.round((hsv[2] - minV) / (1f - minV) * 20)))};
        final View preview = new View(c);
        final int[] exact = {0};
        final TextView hex = Ui.text(c, "", 15, Ui.TEXT_DIM, true);
        LinearLayout pv = new LinearLayout(c);
        pv.setGravity(Gravity.CENTER_VERTICAL);
        pv.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), Ui.dp(c, 14));
        pv.addView(preview, new LinearLayout.LayoutParams(Ui.dp(c, 120), Ui.dp(c, 56)));
        hex.setPadding(Ui.dp(c, 18), 0, 0, 0);
        pv.addView(hex);
        list.addView(pv, new LinearLayout.LayoutParams(-1, -2));
        final ColorSlider[] sl = new ColorSlider[3];
        final Runnable[] upd = new Runnable[1];
        // OK on the preview lets you type a hex code
        pv.setFocusable(true);
        final LinearLayout pvf = pv;
        pv.setBackground(Ui.round(Color.TRANSPARENT, Ui.dp(c, 14)));
        pv.setOnFocusChangeListener(new OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean f) {
                pvf.setBackground(Ui.round(f ? Ui.ROW_FOCUS : Color.TRANSPARENT, Ui.dp(c, 14)));
            }
        });
        pv.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                final android.widget.EditText et = new android.widget.EditText(c);
                et.setSingleLine(true);
                et.setText(hex.getText().toString());
                et.setSelectAllOnFocus(true);
                et.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                        | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
                new android.app.AlertDialog.Builder(c)
                        .setTitle(R.string.hex_title)
                        .setView(et)
                        .setPositiveButton(android.R.string.ok, new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int w) {
                                String t = et.getText().toString().trim().replace("#", "");
                                if (!t.matches("[0-9a-fA-F]{6}")) {
                                    android.widget.Toast.makeText(c, R.string.hex_bad, android.widget.Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                float[] h = new float[3];
                                Color.colorToHSV(0xFF000000 | Integer.parseInt(t, 16), h);
                                hsv3[0] = Math.round(h[0] / 5f) % 72;
                                hsv3[1] = Math.round(h[1] * 20);
                                hsv3[2] = Math.max(0, Math.min(20, Math.round((h[2] - minV) / (1f - minV) * 20)));
                                upd[0].run();
                                exact[0] = 0xFF000000 | Integer.parseInt(t, 16);
                                preview.setBackground(Ui.round(exact[0], Ui.dp(c, 14)));
                                hex.setText("#" + t.toUpperCase());
                                sink.set(exact[0]);
                            }
                        })
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            }
        });
        final Runnable update = new Runnable() {
            @Override public void run() {
                int col = ColorSlider.color(hsv3, minV);
                preview.setBackground(Ui.round(col, Ui.dp(c, 14)));
                hex.setText(String.format("#%06X", col & 0xFFFFFF));
                for (ColorSlider x : sl) x.set(hsv3);
                sink.set(col);
            }
        };
        upd[0] = update;
        int[] icons = {IconView.SLIDERS, IconView.GLOW, IconView.SUN};
        int[] names = {R.string.hue, R.string.saturation, R.string.brightness};
        for (int k = 0; k < 3; k++) {
            final int which = k;
            final ColorSlider cs = new ColorSlider(c, k, minV);
            sl[k] = cs;
            View row = row(icons[k], c.getString(names[k]), null, cs);
            row.setOnKeyListener(new OnKeyListener() {
                @Override public boolean onKey(View v, int code, KeyEvent e) {
                    if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                    int dd = code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
                    if (dd == 0) return false;
                    if (which == 0) hsv3[0] = (hsv3[0] + dd + 72) % 72;          // hue wraps around
                    else hsv3[which] = Math.max(0, Math.min(20, hsv3[which] + dd));
                    update.run();
                    return true;
                }
            });
            if (k == 0 && noneRow == null) row.requestFocus();
        }
        if (noneRow != null) noneRow.requestFocus();
        update.run();
        firstRow = null;
    }

    /** Track painted with the colours it selects: a rainbow for hue, grey to colour for intensity, dark to light for brightness. */
    static class ColorSlider extends View {
        private final int type;
        private final float minV;
        private int[] v = {0, 20, 20};
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        ColorSlider(Context c, int type, float minV) {
            super(c);
            this.type = type;
            this.minV = minV;
            setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 200), Ui.dp(c, 26)));
        }

        static int color(int[] v, float minV) { return Color.HSVToColor(new float[]{v[0] * 5f, v[1] / 20f, minV + (1f - minV) * v[2] / 20f}); }

        void set(int[] nv) { v = nv.clone(); invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), ht = getHeight(), d = getResources().getDisplayMetrics().density;
            float x0 = 10 * d, x1 = w - 10 * d, th = 8 * d, cy = ht / 2;
            float h = v[0] * 5f, sat = v[1] / 20f, val = minV + (1f - minV) * v[2] / 20f;
            int[] cols;
            if (type == 0) cols = new int[]{0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000};
            else if (type == 1) cols = new int[]{Color.HSVToColor(new float[]{h, 0f, val}), Color.HSVToColor(new float[]{h, 1f, val})};
            else cols = new int[]{Color.HSVToColor(new float[]{h, sat, minV}), Color.HSVToColor(new float[]{h, sat, 1f})};
            p.setStyle(Paint.Style.FILL);
            p.setShader(new android.graphics.LinearGradient(x0, 0, x1, 0, cols, null, android.graphics.Shader.TileMode.CLAMP));
            r.set(x0, cy - th / 2, x1, cy + th / 2);
            c.drawRoundRect(r, th / 2, th / 2, p);
            p.setShader(null);
            float frac = type == 0 ? v[0] / 71f : v[type] / 20f;
            float xv = x0 + (x1 - x0) * frac;
            p.setColor(type == 0 ? Color.HSVToColor(new float[]{h, 1f, 1f}) : color(v, minV));
            c.drawCircle(xv, cy, 9 * d, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.5f * d);
            p.setColor(0xFFE8E8EC);                       // light outline: the knob can be very dark now
            c.drawCircle(xv, cy, 9 * d, p);
            p.setStyle(Paint.Style.FILL);
        }
    }

    /** Colour choice: one row of swatches; the focused one shows its name, the chosen one a check. */
    private void accentPage() {
        final Context c = getContext();
        openPage(c.getString(R.string.accent), new Runnable() {
            @Override public void run() { customizePage(); focusTitle(c.getString(R.string.accent)); }
        });
        final int cur = Prefs.accent(c) <= 0 ? Ui.DEFAULT_ACCENT : Prefs.accent(c);
        final TextView name = Ui.text(c, cur < Ui.ACCENTS.length ? accentName(c, cur) : "", 15, Ui.TEXT, true);   // rows below name themselves
        name.setGravity(Gravity.CENTER);
        LinearLayout rowv = new LinearLayout(c);
        rowv.setGravity(Gravity.CENTER);
        rowv.setPadding(0, Ui.dp(c, 18), 0, Ui.dp(c, 10));
        View chosen = null;
        for (int i = 1; i < Ui.ACCENTS.length; i++) {
            final int idx = i;
            final Swatch sw = new Swatch(c, Ui.ACCENTS[i], i == cur);
            sw.setContentDescription(accentName(c, i));
            sw.setOnFocusChangeListener(new OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean f) {
                    sw.setFocused(f);
                    if (f) name.setText(accentName(c, idx));
                }
            });
            sw.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    Prefs.setAccent(c, idx);
                    Ui.refreshAccent(c);
                    host.onAccentChanged();
                    accentPage();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 44));
            lp.leftMargin = lp.rightMargin = Ui.dp(c, 4);
            rowv.addView(sw, lp);
            if (i == cur) chosen = sw;
        }
        list.addView(rowv, new LinearLayout.LayoutParams(-1, -2));
        list.addView(name, new LinearLayout.LayoutParams(-1, -2));
        // custom colour: same sliders and hex code as the background colour
        View custom = action(-1, c.getString(R.string.accent_custom), String.format("#%06X", Prefs.accentCustom(c) & 0xFFFFFF), new Runnable() {
            @Override public void run() {
                Prefs.setAccent(c, Ui.ACCENT_CUSTOM);
                Ui.refreshAccent(c);
                host.onAccentChanged();
                colorPage(c.getString(R.string.accent_custom), Prefs.accentCustom(c), new ColorSink() {
                    @Override public void set(int col) {
                        Prefs.setAccentCustom(c, col);
                        Ui.refreshAccent(c);
                        host.onAccentChanged();
                    }
                }, new Runnable() { @Override public void run() { accentPage(); focusTitle(c.getString(R.string.accent_custom)); } }, 0.55f);
            }
        });
        leadSwatch(custom, Prefs.accentCustom(c));
        if (cur == Ui.ACCENT_CUSTOM) { attach(checkMark(c)); chosen = custom; }
        final boolean img = Backdrop.isPhoto(Prefs.bgMode(c)) || Prefs.bgMode(c) == Backdrop.COLOR;
        View fromBg = action(IconView.IMAGE, c.getString(R.string.accent_from_bg),
                c.getString(img ? R.string.accent_from_bg_sub : R.string.accent_from_bg_off), img ? new Runnable() {
            @Override public void run() {
                Prefs.setAccent(c, Ui.ACCENT_BG);
                Ui.refreshAccent(c);
                host.onAccentChanged();
                accentPage();
            }
        } : null);
        if (!img) fromBg.setAlpha(0.4f);
        if (cur == Ui.ACCENT_BG) { attach(checkMark(c)); chosen = fromBg; }
        if (chosen != null) chosen.requestFocus();
    }

    /** A colour dot: white ring when focused, dark check when it is the current accent. */
    static class Swatch extends View {
        private final int color;
        private final boolean selected;
        private boolean focused;
        boolean rainbow;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        Swatch(Context c, int color, boolean selected) {
            super(c);
            this.color = color;
            this.selected = selected;
            setFocusable(true);
            setClickable(true);
        }

        void setFocused(boolean f) { focused = f; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density, cx = w / 2, cy = h / 2;
            float r = Math.min(w, h) / 2 - 5 * d;
            if (focused) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.5f * d);
                p.setColor(Ui.TEXT);
                c.drawCircle(cx, cy, r + 3.5f * d, p);
            }
            p.setStyle(Paint.Style.FILL);
            if (rainbow) {      // custom colour: rainbow ring around the chosen colour
                p.setShader(new android.graphics.SweepGradient(cx, cy, RAINBOW, null));
                c.drawCircle(cx, cy, r - (focused ? 1 * d : 0), p);
                p.setShader(null);
                p.setColor(0xFF17171E);
                c.drawCircle(cx, cy, r - 4.5f * d, p);
                p.setColor(color);
                c.drawCircle(cx, cy, r - 6.5f * d, p);
            } else {
                p.setColor(color);
                c.drawCircle(cx, cy, r - (focused ? 1 * d : 0), p);
            }
            if (selected) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.4f * d);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
                p.setColor(0xFF0B0B10);
                path.reset();
                path.moveTo(cx - 6 * d, cy + 0.5f * d);
                path.lineTo(cx - 1.5f * d, cy + 5 * d);
                path.lineTo(cx + 6.5f * d, cy - 4.5f * d);
                c.drawPath(path, p);
            }
        }
    }

    /** Idle screen-off choices in minutes; 0 = never. */
    private static final int[] IDLE_MIN = {5, 10, 15, 30, 60, 0};

    private static final int[] SAVER_MIN = {1, 2, 5, 10, 15, 30};

    private static int next(int[] opts, int cur) {
        for (int i = 0; i < opts.length; i++) if (opts[i] == cur) return opts[(i + 1) % opts.length];
        for (int o : opts) if (o > cur && o != 0) return o;
        return opts[0];
    }

    private String idleText(Context c) {
        int m = Power.idleOff(c);
        return m == Power.NEVER ? c.getString(R.string.never) : c.getString(R.string.idle_after, HomeActivity.duration(c, m));
    }

    private String saverText(Context c) {
        if (!Power.saverEnabled(c)) return c.getString(R.string.off);
        String name = c.getString(R.string.off);
        ComponentName cur = Power.saver(c);
        for (ServiceInfo si : Power.savers(c))
            if (cur != null && cur.getPackageName().equals(si.packageName) && cur.getClassName().equals(si.name)) name = Power.saverName(c, si);
        return name + "  ·  " + c.getString(R.string.saver_after, HomeActivity.duration(c, Power.saverDelay(c)));
    }

    private void saverPage() {
        final Context c = getContext();
        openPage(c.getString(R.string.screensaver), null);
        ComponentName cur = Power.saverEnabled(c) ? Power.saver(c) : null;
        View check = cur == null ? checkMark(c) : null;
        action(IconView.POWER, c.getString(R.string.saver_none), c.getString(R.string.saver_none_sub), new Runnable() {
            @Override public void run() { Power.setSaver(c, null); saverPage(); }
        });
        attach(check);
        for (final ServiceInfo si : Power.savers(c)) {
            final ComponentName cn = new ComponentName(si.packageName, si.name);
            boolean on = cn.equals(cur);
            action(IconView.IMAGE, Power.saverName(c, si), Power.saverDesc(c, si), new Runnable() {
                @Override public void run() { Power.setSaver(c, cn); saverPage(); }
            });
            attach(on ? checkMark(c) : null);
        }
        if (cur != null) {
            section(c.getString(R.string.saver_options));
            action(IconView.OPEN, c.getString(R.string.saver_now), c.getString(R.string.saver_now_sub), new Runnable() {
                @Override public void run() {
                    close();
                    ComponentName now = Power.saver(c);
                    if (now != null && now.getPackageName().equals(c.getPackageName())) {
                        postDelayed(new Runnable() { @Override public void run() { host.startAmbient(); } }, 350);   // ours: start at once
                        return;
                    }
                    Power.startSaverSoon(c);
                    android.widget.Toast.makeText(c, R.string.saver_now_toast, android.widget.Toast.LENGTH_LONG).show();
                }
            });
            final View delay = action(IconView.TIMER, c.getString(R.string.saver_start), HomeActivity.duration(c, Power.saverDelay(c)), null);
            delay.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    Power.setSaverDelay(c, next(SAVER_MIN, Power.saverDelay(c)));
                    ((TextView) delay.getTag()).setText(HomeActivity.duration(c, Power.saverDelay(c)));
                }
            });
            for (final ServiceInfo si : Power.savers(c)) {
                if (!new ComponentName(si.packageName, si.name).equals(cur)) continue;
                final Intent set = Power.saverSettings(c, si);
                if (set != null) action(IconView.GEAR, c.getString(R.string.saver_customize), null, new Runnable() {
                    @Override public void run() { try { c.startActivity(set); } catch (Exception ignored) {} }
                });
            }
        }
        focusCheckedOrFirst();
    }

    private View checkMark(Context c) {
        IconView ck = new IconView(c, IconView.CHECK);
        ck.setColor(Ui.ACCENT);
        ck.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24)));
        return ck;
    }

    /** Adds a trailing view (check mark) to the last row. */
    private void attach(View v) {
        if (v == null) return;
        LinearLayout last = (LinearLayout) list.getChildAt(list.getChildCount() - 1);
        last.addView(v);
        last.setTag(R.id.checked, Boolean.TRUE);
    }

    private void focusCheckedOrFirst() {
        for (int i = 0; i < list.getChildCount(); i++) {
            View v = list.getChildAt(i);
            if (Boolean.TRUE.equals(v.getTag(R.id.checked))) { v.requestFocus(); return; }
        }
        if (list.getChildCount() > 2) list.getChildAt(2).requestFocus();
    }

    private String timerText(Context c) {
        int m = SleepReceiver.minutesLeft(c);
        return m <= 0 ? c.getString(R.string.off) : c.getString(R.string.sleep_in, HomeActivity.duration(c, m));
    }

    private Runnable settings(final String action) {
        return new Runnable() {
            @Override public void run() {
                try {
                    getContext().startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception e) {
                    getContext().startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                }
            }
        };
    }

    // ---------- sub-pages (shown inside the panel, BACK returns) ----------

    private void openPage(String title, Runnable parentPage) {
        View f = list.findFocus();
        if (!inPage && f != null && f.getTag(R.id.key) != null) returnKey = (String) f.getTag(R.id.key);
        parent = parentPage;
        stopMedia();
        list.removeAllViews();
        firstRow = null;
        sv.scrollTo(0, 0);
        arrows.hide();
        inPage = true;
        action(IconView.BACK, title, null, new Runnable() {
            @Override public void run() { back(); }
        });
        View hdr = list.getChildAt(0);
        ((TextView) ((ViewGroup) ((ViewGroup) hdr).getChildAt(1)).getChildAt(0)).setTextSize(18);
        View div = new View(getContext());
        div.setBackgroundColor(0x14FFFFFF);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, Ui.dp(getContext(), 1));
        dl.setMargins(Ui.dp(getContext(), 12), Ui.dp(getContext(), 6), Ui.dp(getContext(), 12), Ui.dp(getContext(), 6));
        list.addView(div, dl);
        firstRow = null;
    }

    /** @return true if a sub-page was closed (BACK consumed). */
    boolean back() {
        if (movingKey != null) { endMove(); return true; }
        if (!inPage) return false;
        if (parent != null) { Runnable p = parent; parent = null; p.run(); return true; }
        build();
        View v = returnKey == null ? null : findKey(returnKey);
        if (v != null) v.requestFocus(); else if (firstRow != null) firstRow.requestFocus();
        return true;
    }

    private void audioPage() {
        final Context c = getContext();
        openPage(c.getString(R.string.audio_output), null);
        List<AudioDeviceInfo> outs = Audio.outputs(c);
        for (int i = 0; i < outs.size(); i++) {
            AudioDeviceInfo d = outs.get(i);
            View check = null;
            if (i == 0) {
                IconView ck = new IconView(c, IconView.CHECK);
                ck.setColor(Ui.ACCENT);
                ck.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24)));
                check = ck;
            }
            row(Audio.icon(d), Audio.name(c, d), c.getString(i == 0 ? R.string.out_active : R.string.out_available), check);
        }
        final Intent pick = new Intent("com.android.systemui.TV_MEDIA_OUTPUT_DIALOG").setPackage("com.android.systemui")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (pick.resolveActivity(c.getPackageManager()) != null) {
            action(IconView.SPEAKER, c.getString(R.string.out_choose), c.getString(R.string.out_choose_sub), new Runnable() {
                @Override public void run() { close(); Audio.start(c, pick); }
            });
        } else {
            hint(c.getString(R.string.out_auto), Ui.TEXT_DIM);
        }
        section(c.getString(R.string.bluetooth));
        action(IconView.PLUS, c.getString(R.string.pair_headphones), null, new Runnable() {
            @Override public void run() { Audio.openAccessories(c, true); }
        });
        action(IconView.BT, c.getString(R.string.bt_devices), null, new Runnable() {
            @Override public void run() { Audio.openAccessories(c, false); }
        });
        action(IconView.GEAR, c.getString(R.string.sound_settings), null, new Runnable() {
            @Override public void run() { Audio.start(c, new Intent(Settings.ACTION_SOUND_SETTINGS), new Intent(Settings.ACTION_SETTINGS)); }
        });
        list.getChildAt(2).requestFocus();
    }

    // ---------- row builders ----------

    private void section(String s) {
        TextView t = Ui.text(getContext(), s.toUpperCase(), 12, 0xFF7E8494, true);
        t.setLetterSpacing(0.08f);
        t.setPadding(Ui.dp(getContext(), 12), Ui.dp(getContext(), 18), 0, Ui.dp(getContext(), 6));
        list.addView(t);
    }

    private void hint(String s) { hint(s, 0xFFFFC145); }

    private void hint(String s, int color) {
        TextView t = Ui.text(getContext(), s, 13, color, false);
        t.setPadding(Ui.dp(getContext(), 12), Ui.dp(getContext(), 4), Ui.dp(getContext(), 12), Ui.dp(getContext(), 8));
        list.addView(t);
    }

    private LinearLayout row(int icon, String title, String sub, View right) {
        final Context c = getContext();
        final LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(c, 56));
        row.setPadding(Ui.dp(c, 12), Ui.dp(c, 8), Ui.dp(c, 14), Ui.dp(c, 8));
        row.setFocusable(true);
        row.setClickable(true);
        final IconView iv = new IconView(c, Math.max(0, icon));
        iv.setColor(Ui.TEXT_DIM);
        if (icon >= 0) row.addView(iv, new LinearLayout.LayoutParams(Ui.dp(c, 26), Ui.dp(c, 26)));
        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(Ui.dp(c, icon >= 0 ? 16 : 4), 0, Ui.dp(c, 8), 0);
        final TextView t = Ui.text(c, title, 16, Ui.TEXT, true);
        texts.addView(t);
        final TextView st = Ui.text(c, sub == null ? "" : sub, 12.5f, Ui.TEXT_DIM, false);
        st.setSingleLine(true);
        st.setEllipsize(android.text.TextUtils.TruncateAt.END);
        st.setMarqueeRepeatLimit(-1);
        st.setHorizontalFadingEdgeEnabled(true);
        if (sub == null) st.setVisibility(GONE);
        texts.addView(st);
        row.setTag(st);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        if (right != null) row.addView(right);
        row.setBackground(Ui.round(Color.TRANSPARENT, Ui.dp(c, 14)));
        row.setOnFocusChangeListener(new OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean f) {
                row.setBackground(Ui.round(f ? Ui.ROW_FOCUS : Color.TRANSPARENT, Ui.dp(c, 14)));
                iv.setColor(f ? Ui.TEXT : Ui.TEXT_DIM);
                // long subtitles scroll while the row has focus
                st.setEllipsize(f ? android.text.TextUtils.TruncateAt.MARQUEE : android.text.TextUtils.TruncateAt.END);
                st.setSelected(f);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(c, 2);
        list.addView(row, lp);
        if (firstRow == null) firstRow = row;
        return row;
    }

    private View action(int icon, String title, String sub, final Runnable r) {
        LinearLayout row = row(icon, title, sub, null);
        if (r != null) row.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { r.run(); }
        });
        return row;
    }

    interface Toggle { boolean flip(boolean newValue); }

    private View toggle(int icon, String title, String sub, boolean value, final Toggle t) {
        final SwitchView sw = new SwitchView(getContext(), value);
        LinearLayout row = row(icon, title, sub, sw);
        row.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                boolean nv = !sw.on;
                if (t.flip(nv)) sw.set(nv);
            }
        });
        return row;
    }

    interface Level { int get(); boolean set(int v); }

    /** D-pad left/right slider row. {@code shown} is added to the value for display (1-based levels). */
    private SliderView slider(int icon, int title, final int min, final int max, int shown, final Level lvl) {
        final Context c = getContext();
        final SliderView sl = new SliderView(c, min, max, lvl.get(), shown);
        // the bar gives way on narrow panels so the label never wraps
        sl.setLayoutParams(new LinearLayout.LayoutParams(Math.min(Ui.dp(c, 200), width * 40 / 100), Ui.dp(c, 26)));
        row(icon, c.getString(title), null, sl).setOnKeyListener(new OnKeyListener() {
            @Override public boolean onKey(View v, int code, KeyEvent e) {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                int d = code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
                if (d == 0) return false;
                int nv = Math.max(min, Math.min(max, sl.value + d));
                if (nv != sl.value && lvl.set(nv)) sl.set(nv);
                return true; // keep focus in the panel
            }
        });
        sl.level = lvl;
        if (firstSlider == null) firstSlider = (View) sl.getParent();
        return sl;
    }

    /** Called when the volume keys change the media volume while the panel is open. */
    void syncVolume() {
        if (volumeSlider != null && volumeSlider.level != null) volumeSlider.set(volumeSlider.level.get());
    }

    // ---------- small widgets ----------

    static class SwitchView extends View {
        boolean on;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        SwitchView(Context c, boolean on) {
            super(c);
            this.on = on;
            setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 26)));
        }

        void set(boolean v) { on = v; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float h = getHeight(), w = getWidth();
            p.setColor(on ? Ui.ACCENT : 0x40FFFFFF);
            r.set(0, 0, w, h);
            c.drawRoundRect(r, h / 2, h / 2, p);
            p.setColor(on ? 0xFF0B0B10 : Ui.TEXT);
            float rad = h / 2 - Ui.dp(getContext(), 3);
            c.drawCircle(on ? w - h / 2 : h / 2, h / 2, rad, p);
        }
    }

    static class SliderView extends View {
        int value;
        final int min, max, shown;
        Level level;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        SliderView(Context c, int min, int max, int v, int shown) {
            super(c);
            this.min = min; this.max = max; this.value = v; this.shown = shown;
            tp.setColor(Ui.TEXT_DIM);
            tp.setTextSize(Ui.dp(c, 13));
            tp.setTextAlign(Paint.Align.RIGHT);
            tp.setFontFeatureSettings("tnum");
            setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 200), Ui.dp(c, 26)));
        }

        void set(int v) {
            value = v;
            setContentDescription((v + shown) + " / " + (max + shown));
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float h = getHeight(), w = getWidth(), d = getResources().getDisplayMetrics().density;
            float x0 = 8 * d, x1 = w - 8 * d, th = 6 * d, cy = h / 2;   // knob radius stays inside the view
            p.setColor(0x33FFFFFF);
            r.set(x0, cy - th / 2, x1, cy + th / 2);
            c.drawRoundRect(r, th / 2, th / 2, p);
            float frac = (value - min) / (float) Math.max(1, max - min);
            float xv = x0 + (x1 - x0) * frac;
            p.setColor(Ui.ACCENT);
            r.set(x0, cy - th / 2, Math.max(x0 + th, xv), cy + th / 2);
            c.drawRoundRect(r, th / 2, th / 2, p);
            c.drawCircle(Math.max(x0 + th / 2, xv), cy, 8 * d, p);
        }
    }

    // ---------- now playing ----------

    private android.media.session.MediaController media;
    private android.media.session.MediaController.Callback mediaCb;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable mediaTick;

    /** The app currently playing (or paused) anything, if AR Home may see media sessions. */
    private android.media.session.MediaController currentMedia() {
        Context c = getContext();
        try {
            android.media.session.MediaSessionManager m = (android.media.session.MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
            android.media.session.MediaController best = null;
            for (android.media.session.MediaController mc : m.getActiveSessions(new ComponentName(c, MediaListener.class))) {
                if (mc.getPackageName().startsWith("com.android.bluetooth") || mc.getMetadata() == null) continue;
                android.media.session.PlaybackState st = mc.getPlaybackState();
                if (st == null) continue;
                int s = st.getState();
                if (s == android.media.session.PlaybackState.STATE_PLAYING || s == android.media.session.PlaybackState.STATE_BUFFERING) return mc;
                if (s == android.media.session.PlaybackState.STATE_PAUSED && best == null) best = mc;
            }
            return best;
        } catch (SecurityException e) {
            return null;      // listener not allowed yet (install.sh grants it)
        }
    }

    private static boolean playing(android.media.session.PlaybackState st) {
        return st != null && (st.getState() == android.media.session.PlaybackState.STATE_PLAYING
                || st.getState() == android.media.session.PlaybackState.STATE_BUFFERING);
    }

    private static long position(android.media.session.PlaybackState st) {
        if (st == null) return 0;
        long p = st.getPosition();
        if (playing(st) && st.getLastPositionUpdateTime() > 0)
            p += (long) ((android.os.SystemClock.elapsedRealtime() - st.getLastPositionUpdateTime()) * st.getPlaybackSpeed());
        return Math.max(0, p);
    }

    private static String clock(long ms) {
        long s = ms / 1000, h = s / 3600, m = s / 60 % 60;
        return h > 0 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, s % 60)
                : String.format(java.util.Locale.ROOT, "%d:%02d", m, s % 60);
    }

    /** Small card at the top: app, title, progress and three buttons. Hidden when nothing plays. */
    private void nowPlaying() {
        final Context c = getContext();
        final android.media.session.MediaController mc = currentMedia();
        if (mc == null) return;
        media = mc;
        final LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 16), Ui.dp(c, 12));
        card.setBackground(Ui.round(0x0FFFFFFF, Ui.dp(c, 16)));
        final TextView app = Ui.text(c, Ui.label(c, mc.getPackageName()), 12, Ui.TEXT_DIM, true);
        card.addView(app);
        final TextView title = Ui.text(c, "", 16, Ui.TEXT, true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setPadding(0, Ui.dp(c, 4), 0, 0);
        card.addView(title);
        final TextView sub = Ui.text(c, "", 12.5f, Ui.TEXT_DIM, false);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(sub);
        final ProgressLine bar = new ProgressLine(c);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, Ui.dp(c, 4));
        bl.topMargin = Ui.dp(c, 10);
        card.addView(bar, bl);
        final TextView time = Ui.text(c, "", 11.5f, Ui.TEXT_DIM, false);
        time.setFontFeatureSettings("tnum");
        time.setPadding(0, Ui.dp(c, 5), 0, 0);
        card.addView(time);
        LinearLayout btns = new LinearLayout(c);
        btns.setGravity(Gravity.CENTER);
        btns.setPadding(0, Ui.dp(c, 6), 0, 0);
        final IconView rew = mediaButton(btns, IconView.REW, R.string.media_back10, new Runnable() {
            @Override public void run() { seekBy(-10_000); }
        });
        final IconView pp = mediaButton(btns, IconView.PAUSE, R.string.media_play_pause, new Runnable() {
            @Override public void run() {
                if (media == null) return;
                if (playing(media.getPlaybackState())) media.getTransportControls().pause();
                else media.getTransportControls().play();
            }
        });
        mediaButton(btns, IconView.FWD, R.string.media_fwd10, new Runnable() {
            @Override public void run() { seekBy(10_000); }
        });
        card.addView(btns, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = Ui.dp(c, 8);
        list.addView(card, cl);

        final Runnable refresh = new Runnable() {
            @Override public void run() {
                if (media == null) return;
                android.media.MediaMetadata md = media.getMetadata();
                android.media.session.PlaybackState st = media.getPlaybackState();
                String t = md == null ? null : md.getString(android.media.MediaMetadata.METADATA_KEY_TITLE);
                if (t == null && md != null) t = md.getString(android.media.MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
                String a = md == null ? null : md.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST);
                if (a == null && md != null) a = md.getString(android.media.MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
                if (a == null && md != null) a = md.getString(android.media.MediaMetadata.METADATA_KEY_ALBUM);
                title.setText(t == null ? Ui.label(c, media.getPackageName()) : t);
                sub.setText(a == null ? "" : a);
                sub.setVisibility(a == null || a.isEmpty() ? GONE : VISIBLE);
                long dur = md == null ? 0 : md.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION), pos = position(st);
                bar.setVisibility(dur > 0 ? VISIBLE : GONE);
                time.setVisibility(dur > 0 ? VISIBLE : GONE);
                if (dur > 0) {
                    bar.set(Math.min(1f, pos / (float) dur));
                    time.setText(clock(Math.min(pos, dur)) + " / " + clock(dur));
                }
                pp.setIcon(playing(st) ? IconView.PAUSE : IconView.PLAY);
            }
        };
        refresh.run();
        mediaCb = new android.media.session.MediaController.Callback() {
            @Override public void onPlaybackStateChanged(android.media.session.PlaybackState state) { refresh.run(); }
            @Override public void onMetadataChanged(android.media.MediaMetadata m) { refresh.run(); }
            @Override public void onSessionDestroyed() {
                stopMedia();
                if (card.hasFocus() && firstSlider != null) firstSlider.requestFocus();
                card.setVisibility(GONE);
            }
        };
        mc.registerCallback(mediaCb, ui);
        mediaTick = new Runnable() {
            @Override public void run() { refresh.run(); ui.postDelayed(this, 1000); }
        };
        ui.postDelayed(mediaTick, 1000);
    }


    private void seekBy(long d) {
        if (media == null) return;
        android.media.session.PlaybackState st = media.getPlaybackState();
        long acts = st == null ? 0 : st.getActions();
        if ((acts & android.media.session.PlaybackState.ACTION_SEEK_TO) != 0) {
            long dur = media.getMetadata() == null ? 0 : media.getMetadata().getLong(android.media.MediaMetadata.METADATA_KEY_DURATION);
            long to = Math.max(0, position(st) + d);
            if (dur > 0) to = Math.min(to, dur - 1000);
            media.getTransportControls().seekTo(to);
        } else if (d < 0) media.getTransportControls().rewind();
        else media.getTransportControls().fastForward();
    }

    private IconView mediaButton(LinearLayout parent, int icon, int desc, final Runnable r) {
        final Context c = getContext();
        final FrameLayout b = new FrameLayout(c);
        b.setFocusable(true);
        b.setClickable(true);
        b.setContentDescription(c.getString(desc));
        final IconView iv = new IconView(c, icon);
        iv.setColor(Ui.TEXT);
        b.addView(iv, new FrameLayout.LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24), Gravity.CENTER));
        b.setBackground(Ui.round(Color.TRANSPARENT, Ui.dp(c, 22)));
        b.setOnFocusChangeListener(new OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean f) { b.setBackground(Ui.round(f ? Ui.ROW_FOCUS : Color.TRANSPARENT, Ui.dp(c, 22))); }
        });
        b.setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { r.run(); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(c, 64), Ui.dp(c, 44));
        lp.leftMargin = lp.rightMargin = Ui.dp(c, 6);
        parent.addView(b, lp);
        return iv;
    }

    void stopMedia() {
        if (media != null && mediaCb != null) try { media.unregisterCallback(mediaCb); } catch (Exception ignored) {}
        media = null;
        mediaCb = null;
        if (mediaTick != null) ui.removeCallbacks(mediaTick);
        mediaTick = null;
    }

    static class ProgressLine extends View {
        private float f;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        ProgressLine(Context c) { super(c); }
        void set(float v) { f = v; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float h = getHeight(), w = getWidth();
            p.setColor(0x33FFFFFF);
            r.set(0, 0, w, h);
            c.drawRoundRect(r, h / 2, h / 2, p);
            p.setColor(Ui.TEXT);
            r.set(0, 0, Math.max(h, w * f), h);
            c.drawRoundRect(r, h / 2, h / 2, p);
        }
    }

    private TextView hintView(String s, int color) {
        hint(s, color);
        return (TextView) list.getChildAt(list.getChildCount() - 1);
    }
}
