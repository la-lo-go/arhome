package com.arhome.launcher;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/**
 * Top-right status: Wi-Fi, pack battery (percent + charging bolt) and a gear.
 * It's also the button that opens the quick panel, so it only gets a background when focused.
 */
public class StatusView extends View {
    int wifiLevel = -1;      // -1 = disconnected, 1..4
    boolean ethernet = false;
    int battery = -1;
    boolean charging = false;
    int audio = 0;           // Audio.route(): 0 default, 1 Bluetooth, 2 wired headphones
    boolean showNet = true, showBatt = true, showAudio = true;
    private float pulse = 0f;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();
    private final float d;

    public StatusView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        tp.setTextSize(19 * d);
        tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tp.setFontFeatureSettings("tnum");
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        setFocusable(true);
        setClickable(true);
    }

    void set(int wifi, boolean eth, int batt, boolean chg) {
        if (batt != battery || chg != charging) requestLayout();
        wifiLevel = wifi; ethernet = eth; battery = batt; charging = chg;
        StringBuilder cd = new StringBuilder(getContext().getString(R.string.quick_settings));
        if (batt >= 0) cd.append(", ").append(batt).append('%');
        if (chg) cd.append(", ").append(getContext().getString(R.string.charging));
        setContentDescription(cd);
        invalidate();
    }

    @Override protected void onFocusChanged(boolean f, int dir, Rect prev) {
        super.onFocusChanged(f, dir, prev);
        invalidate();
    }

    static final int CHARGING_GREEN = 0xFF4ADE80;

    // layout (dp): pad, [battery 40 + tip 4], [wifi 26], [audio 18], gear 20, pad; 16 between items
    private static final float PAD = 16, BATT = 44, BOLT = 14, GAP = 16, WIFI = 26, AUDIO = 18, GEAR = 20;
    private final Paint np = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float lastTextW = -1;

    private String battText() { return battery < 0 ? "--" : battery + "%"; }

    private boolean battOn() { return showBatt && battery >= 0; }
    private boolean audioOn() { return showAudio && audio != 0; }

    void setItems(boolean net, boolean batt, boolean aud) {
        if (net == showNet && batt == showBatt && aud == showAudio) return;
        showNet = net; showBatt = batt; showAudio = aud;
        requestLayout();
        invalidate();
    }

    private float contentWidth() {
        float w = 0;
        int n = 0;
        if (battOn()) { w += BATT * d; n++; }
        if (showNet) { w += WIFI * d; n++; }
        if (audioOn()) { w += AUDIO * d; n++; }
        w += GEAR * d;
        return w + n * GAP * d + 2 * PAD * d;
    }

    @Override protected void onMeasure(int w, int h) {
        lastTextW = tp.measureText(battText());
        setMeasuredDimension((int) Math.ceil(contentWidth()), (int) (46 * d));
    }

    @Override protected void onDraw(Canvas c) {
        if (tp.measureText(battText()) != lastTextW) { requestLayout(); }
        float H = getHeight(), W = getWidth();
        boolean f = isFocused();
        if (f) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x2EFFFFFF);
            r.set(d, d, W - d, H - d);
            c.drawRoundRect(r, H / 2, H / 2, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2 * d);
            p.setColor(Ui.TEXT);
            c.drawRoundRect(r, H / 2, H / 2, p);
        }
        int fg = f ? Ui.TEXT : 0xFFC9CCD4;
        float cy = H / 2;
        // right-align the content so a changing width never leaves uneven gaps
        float x = W - contentWidth() + PAD * d;
        Paint.FontMetrics fm = tp.getFontMetrics();
        if (battOn()) {
            drawBattery(c, x, cy, fg);
            x += (BATT + GAP) * d;
        }
        if (showNet) {
            drawWifi(c, x, cy, fg);
            x += (WIFI + GAP) * d;
        }
        if (audioOn()) {
            if (audio == 1) drawBt(c, x + AUDIO * d / 2, cy, fg); else drawHeadphones(c, x + AUDIO * d / 2, cy, fg);
            x += (AUDIO + GAP) * d;
        }
        drawGear(c, x + GEAR * d / 2, cy, fg);
    }

    void setAudio(int a) {
        if (a == audio) return;
        audio = a;
        requestLayout();
        invalidate();
    }

    private void drawBt(Canvas c, float cx, float cy, int col) {
        float u = d;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.2f * u);
        p.setColor(col);
        path.reset();
        path.moveTo(cx - 6 * u, cy - 5 * u);
        path.lineTo(cx + 6 * u, cy + 5 * u);
        path.lineTo(cx, cy + 10 * u);
        path.lineTo(cx, cy - 10 * u);
        path.lineTo(cx + 6 * u, cy - 5 * u);
        path.lineTo(cx - 6 * u, cy + 5 * u);
        c.drawPath(path, p);
    }

    private void drawHeadphones(Canvas c, float cx, float cy, int col) {
        float u = d;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.2f * u);
        p.setColor(col);
        r.set(cx - 9 * u, cy - 9 * u, cx + 9 * u, cy + 9 * u);
        c.drawArc(r, 180, 180, false, p);
        p.setStyle(Paint.Style.FILL);
        r.set(cx - 10.5f * u, cy + 1 * u, cx - 5 * u, cy + 10 * u);
        c.drawRoundRect(r, 2 * u, 2 * u, p);
        r.set(cx + 5 * u, cy + 1 * u, cx + 10.5f * u, cy + 10 * u);
        c.drawRoundRect(r, 2 * u, 2 * u, p);
        p.setStyle(Paint.Style.STROKE);
        c.drawLine(cx - 9 * u, cy, cx - 9 * u, cy + 3 * u, p);
        c.drawLine(cx + 9 * u, cy, cx + 9 * u, cy + 3 * u, p);
    }

    private void drawGear(Canvas c, float cx, float cy, int col) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.8f * d);
        p.setColor(col);
        c.drawCircle(cx, cy, 3 * d, p);
        path.reset();
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16 - Math.PI / 16;
            float rad = (i % 2 == 0) ? 9.5f * d : 7f * d;
            float x = cx + (float) Math.cos(a) * rad, y = cy + (float) Math.sin(a) * rad;
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            double a2 = a + Math.PI / 8;
            path.lineTo(cx + (float) Math.cos(a2) * rad, cy + (float) Math.sin(a2) * rad);
        }
        path.close();
        c.drawPath(path, p);
    }

    private void drawWifi(Canvas c, float x, float cy, int col) {
        // arcs + dot span by-19.9 .. by+1.7: put that box on the same centre line as the gear
        float s = 26 * d, cx = x + s / 2, by = cy + 9.1f * d;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.6f * d);
        int dim = (col & 0x00FFFFFF) | 0x40000000;
        if (ethernet) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(col);
            c.drawRect(cx - 3 * d, cy - 10 * d, cx + 3 * d, cy - 4 * d, p);
            c.drawRect(cx - 11 * d, cy + 4 * d, cx - 5 * d, cy + 10 * d, p);
            c.drawRect(cx + 5 * d, cy + 4 * d, cx + 11 * d, cy + 10 * d, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2 * d);
            c.drawLine(cx, cy - 4 * d, cx, cy, p);
            c.drawLine(cx - 8 * d, cy, cx + 8 * d, cy, p);
            c.drawLine(cx - 8 * d, cy, cx - 8 * d, cy + 4 * d, p);
            c.drawLine(cx + 8 * d, cy, cx + 8 * d, cy + 4 * d, p);
            return;
        }
        for (int i = 1; i <= 3; i++) {
            float rad = i * 6.2f * d;
            boolean on = wifiLevel > 0 && wifiLevel >= i + (i == 3 ? 1 : 0);
            p.setColor(on ? col : dim);
            r.set(cx - rad, by - rad, cx + rad, by + rad);
            c.drawArc(r, 225, 90, false, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(wifiLevel >= 0 ? col : dim);
        c.drawCircle(cx, by - 0.5f * d, 2.2f * d, p);
        if (wifiLevel < 0) {
            p.setStyle(Paint.Style.STROKE);
            p.setColor(0xFFFF6B6B);
            p.setStrokeWidth(2.4f * d);
            c.drawLine(cx - 10 * d, cy - 10 * d, cx + 10 * d, cy + 8 * d, p);
        }
    }

    private int battColor(int normal) {
        if (charging) return CHARGING_GREEN;
        if (battery < 0) return normal;
        if (battery <= 15) return 0xFFFF5A5A;
        if (battery <= 30) return 0xFFFFC145;
        return normal;
    }

    /** Battery outline with the level as a fill behind the number; charging: green fill and a bolt after the tip. */
    private void drawBattery(Canvas c, float x, float cy, int col) {
        float bw = 40 * d, bh = 22 * d, rad = 6 * d, top = cy - bh / 2;
        int outline = (col & 0x00FFFFFF) | 0x99000000;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.8f * d);
        p.setColor(outline);
        r.set(x, top, x + bw, top + bh);
        c.drawRoundRect(r, rad, rad, p);
        p.setStyle(Paint.Style.FILL);
        r.set(x + bw + 1.5f * d, cy - 4 * d, x + bw + 4 * d, cy + 4 * d);
        c.drawRoundRect(r, 1.4f * d, 1.4f * d, p);
        int lvl = battery < 0 ? 0 : battery;
        float inset = 3 * d, fw = (bw - 2 * inset) * lvl / 100f;
        int fill = battColor(col);
        p.setColor(charging ? (CHARGING_GREEN & 0x00FFFFFF) | 0x8C000000 : (fill & 0x00FFFFFF) | 0x59000000);
        r.set(x + inset, top + inset, x + inset + Math.max(fw, lvl > 0 ? 3 * d : 0), top + bh - inset);
        c.drawRoundRect(r, 3.5f * d, 3.5f * d, p);
        String num = battery < 0 ? "--" : String.valueOf(battery);
        np.setTextSize((charging && battery >= 100 ? 12f : 13.5f) * d);
        np.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        np.setTextAlign(Paint.Align.LEFT);
        np.setFontFeatureSettings("tnum");
        np.setColor(!charging && battery <= 15 ? fill : Ui.TEXT);
        Paint.FontMetrics fm = np.getFontMetrics();
        float tw = np.measureText(num), bs = 11 * d, bwid = bs * 0.6f, gap = 1.5f * d;
        float total = tw + (charging ? bwid + gap : 0), tx = x + bw / 2 - total / 2;
        if (charging) {   // bolt inside, just before the number
            float bx = tx, by = cy - bs / 2;
            path.reset();
            path.moveTo(bx + 0.55f * bwid, by);
            path.lineTo(bx, by + 0.58f * bs);
            path.lineTo(bx + 0.42f * bwid, by + 0.58f * bs);
            path.lineTo(bx + 0.3f * bwid, by + bs);
            path.lineTo(bx + 0.9f * bwid, by + 0.38f * bs);
            path.lineTo(bx + 0.48f * bwid, by + 0.38f * bs);
            path.close();
            p.setStyle(Paint.Style.FILL);
            p.setColor(Ui.TEXT);
            c.drawPath(path, p);
            tx += bwid + gap;
        }
        c.drawText(num, tx, cy - (fm.ascent + fm.descent) / 2, np);
    }
}
