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
        try { getContext().unregisterReceiver(volumeRx); } catch (Exception ignored) {}
        super.onDetachedFromWindow();
    }
    private final LinearLayout list;
    private final ScrollView sv;
    private boolean inPage;
    private int returnFocus = -1;
    private final int width;
    private boolean open;
    private View firstRow;

    QuickPanel(HomeActivity a) {
        super(a);
        host = a;
        width = Ui.dp(a, 400);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF141419); // opaque: cards must not show through
        float r = Ui.dp(a, 24);
        bg.setCornerRadius(r);
        bg.setStroke(Ui.dp(a, 1), 0x14FFFFFF);
        setBackground(bg);
        setElevation(Ui.dp(a, 24));
        setClipToOutline(true);
        sv = new ScrollView(a) {
            // keep a margin around the focused row, so the last row isn't stuck to the edge
            // (and one more DOWN press never scrolls a leftover strip into view)
            @Override protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect r) {
                int m = Ui.dp(getContext(), 28);
                android.graphics.Rect e = new android.graphics.Rect(r);
                e.top = Math.max(0, e.top - m);
                e.bottom = Math.min(getChildAt(0).getHeight(), e.bottom + m);
                int delta = super.computeScrollDeltaToGetChildRectOnScreen(e);
                // if only a sliver would be left before an end, go all the way now, so the last
                // (or first) row never causes a small extra shift
                int y = getScrollY() + delta, max = Math.max(0, getChildAt(0).getHeight() - getHeight());
                int snap = Ui.dp(getContext(), 40);
                if (delta > 0 && max - y < snap) delta = max - getScrollY();
                if (delta < 0 && y < snap) delta = -getScrollY();
                return delta;
            }
        };
        sv.setVerticalScrollBarEnabled(false);
        // ScrollView keeps the focused row this far from the edges, and fades rows passing under them
        sv.setVerticalFadingEdgeEnabled(true);
        sv.setFadingEdgeLength(Ui.dp(a, 40));
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Ui.dp(a, 14), Ui.dp(a, 8), Ui.dp(a, 14), Ui.dp(a, 16));
        sv.addView(list);
        addView(sv, new LayoutParams(-1, -1));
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
        if (firstRow != null) firstRow.requestFocus();
    }

    void close() {
        if (!open) return;
        open = false;
        inPage = false;
        animate().translationX(hiddenX()).setDuration(180).withEndAction(new Runnable() {
            @Override public void run() { setVisibility(GONE); }
        }).start();
        host.onPanelClosed();
    }

    /** Rebuild rows (cheap) so values are always fresh. */
    void build() {
        list.removeAllViews();
        firstRow = null;
        final Context c = getContext();

        inPage = false;
        sv.scrollTo(0, 0);

        // ---- glasses ----
        if (Glasses.present(c)) {
            section(Glasses.model(c));
            if (Glasses.canWrite(c)) {
                // glass_luminance is a 0-based level index (0..lv_num-1); shown 1-based
                final int lv = Math.max(1, Glasses.get(c, Glasses.BRIGHTNESS_MAX, 12));
                slider(IconView.SUN, R.string.brightness, 0, lv - 1, 1, new Level() {
                    @Override public int get() { return Math.min(lv - 1, Glasses.get(c, Glasses.BRIGHTNESS, 0)); }
                    @Override public boolean set(int v) { return Glasses.set(c, Glasses.BRIGHTNESS, v); }
                });
                if (Glasses.get(c, Glasses.QUIET_SUPPORTED, 0) == 1)
                    toggle(IconView.MOON, c.getString(R.string.quiet_mode), c.getString(R.string.quiet_mode_sub),
                            Glasses.get(c, Glasses.QUIET, 0) == 1, new Toggle() {
                                @Override public boolean flip(boolean v) { return Glasses.set(c, Glasses.QUIET, v ? 1 : 0); }
                            });
            } else {
                hint(c.getString(R.string.needs_grant));
            }
        }

        // ---- sound (the real media volume: works for glasses, HDMI and Bluetooth alike) ----
        section(c.getString(R.string.sound));
        final AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        volumeSlider = slider(IconView.SPEAKER, R.string.volume, 0, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0, new Level() {
            @Override public int get() { return am.getStreamVolume(AudioManager.STREAM_MUSIC); }
            @Override public boolean set(int v) { am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0); return true; }
        });
        View out = action(IconView.HEADPHONES, c.getString(R.string.audio_output), Audio.currentOutput(c), null);
        out.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { audioPage(); }
        });

        // ---- connection ----
        section(c.getString(R.string.connection));
        action(IconView.WIFI, c.getString(R.string.wifi), host.wifiSummary(), settings(Settings.ACTION_WIFI_SETTINGS));
        action(IconView.BT, c.getString(R.string.bluetooth), c.getString(R.string.bluetooth_sub), new Runnable() {
            @Override public void run() { Audio.openAccessories(c, false); }
        });

        // ---- home screen ----
        // ---- screen & power ----
        boolean saver = Power.canWrite(c) && !Power.savers(c).isEmpty();
        if (saver || SleepReceiver.available(c) || Power.canWrite(c)) section(c.getString(R.string.screen_power));
        if (saver) {
            action(IconView.IMAGE, c.getString(R.string.screensaver), saverText(c), new Runnable() {
                @Override public void run() { saverPage(); }
            });
        }
        if (SleepReceiver.available(c)) {
            final View timer = action(IconView.TIMER, c.getString(R.string.sleep_timer), timerText(c), null);
            timer.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    int left = SleepReceiver.minutesLeft(c), next = 0;
                    for (int m : SleepReceiver.OPTIONS_MIN) if (m > left) { next = m; break; }
                    SleepReceiver.schedule(c, next);
                    ((TextView) timer.getTag()).setText(timerText(c));
                }
            });
        }
        if (Power.canWrite(c)) {
            final View idle = action(IconView.MOON, c.getString(R.string.idle_off), idleText(c), null);
            idle.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    Power.setIdleOff(c, next(IDLE_MIN, Power.idleOff(c)));
                    ((TextView) idle.getTag()).setText(idleText(c));
                }
            });
        }
        if (SleepReceiver.available(c)) {
            action(IconView.POWER, c.getString(R.string.sleep_now), c.getString(R.string.sleep_now_sub), new Runnable() {
                @Override public void run() { close(); SleepReceiver.sleepNow(c); }
            });
        }

        // ---- home screen ----
        section(c.getString(R.string.launcher));
        toggle(IconView.LABELS, c.getString(R.string.show_labels), null, Prefs.showLabels(c), new Toggle() {
            @Override public boolean flip(boolean v) { Prefs.setShowLabels(c, v); host.onLabelsChanged(); return true; }
        });
        action(IconView.GRID, c.getString(R.string.edit_home), null, new Runnable() {
            @Override public void run() { host.openPicker(); }
        });

        // ---- system ----
        section(c.getString(R.string.system));
        if (!Ui.stockHome(c).isEmpty() && Ui.usable(c, Ui.stockHome(c))) {
            action(IconView.HOME, c.getString(R.string.use_stock), c.getString(R.string.use_stock_sub), new Runnable() {
                @Override public void run() { close(); HomeKeyService.openStock(c); }
            });
        }
        action(IconView.GEAR, c.getString(R.string.system_settings), null, settings(Settings.ACTION_SETTINGS));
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
        openPage(c.getString(R.string.screensaver));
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

    private void openPage(String title) {
        View f = list.getFocusedChild();
        returnFocus = f == null ? -1 : list.indexOfChild(f);
        list.removeAllViews();
        firstRow = null;
        sv.scrollTo(0, 0);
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
        if (!inPage) return false;
        final int idx = returnFocus;
        build();
        if (idx >= 0 && idx < list.getChildCount()) list.getChildAt(idx).requestFocus();
        else if (firstRow != null) firstRow.requestFocus();
        return true;
    }

    private void audioPage() {
        final Context c = getContext();
        openPage(c.getString(R.string.audio_output));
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

    private void toggle(int icon, String title, String sub, boolean value, final Toggle t) {
        final SwitchView sw = new SwitchView(getContext(), value);
        LinearLayout row = row(icon, title, sub, sw);
        row.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                boolean nv = !sw.on;
                if (t.flip(nv)) sw.set(nv);
            }
        });
    }

    interface Level { int get(); boolean set(int v); }

    /** D-pad left/right slider row. {@code shown} is added to the value for display (1-based levels). */
    private SliderView slider(int icon, int title, final int min, final int max, int shown, final Level lvl) {
        final Context c = getContext();
        final SliderView sl = new SliderView(c, min, max, lvl.get(), shown);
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
            p.setColor(on ? 0xFF4ADE80 : 0x40FFFFFF);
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
            setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 150), Ui.dp(c, 26)));
        }

        void set(int v) { value = v; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float h = getHeight(), w = getWidth(), d = getResources().getDisplayMetrics().density;
            String txt = (value + shown) + "/" + (max + shown);
            float tw = 40 * d;
            c.drawText(txt, w, h / 2 + 5 * d, tp);
            float x0 = 0, x1 = w - tw - 8 * d, th = 6 * d, cy = h / 2;
            p.setColor(0x33FFFFFF);
            r.set(x0, cy - th / 2, x1, cy + th / 2);
            c.drawRoundRect(r, th / 2, th / 2, p);
            float frac = (value - min) / (float) Math.max(1, max - min);
            float xv = x0 + (x1 - x0) * frac;
            p.setColor(Ui.TEXT);
            r.set(x0, cy - th / 2, Math.max(x0 + th, xv), cy + th / 2);
            c.drawRoundRect(r, th / 2, th / 2, p);
            c.drawCircle(Math.max(x0 + th / 2, xv), cy, 8 * d, p);
        }
    }
}
