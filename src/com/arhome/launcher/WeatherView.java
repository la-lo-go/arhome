package com.arhome.launcher;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Current weather in small type next to the clock: an icon and the temperature. */
public class WeatherView extends View {
    private int wxCode = -1, wxTemp;
    private boolean wxDay = true;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private static final float ICON = 18, GAP = 6;

    public WeatherView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        tp.setTextSize(20 * d);
        tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tp.setFontFeatureSettings("tnum");
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        setVisibility(GONE);
    }

    private String text() { return wxTemp + "\u00B0"; }

    void set(int code, int temp, boolean day) {
        setVisibility(code >= 0 ? VISIBLE : GONE);
        if (code == wxCode && temp == wxTemp && day == wxDay) return;
        wxCode = code; wxTemp = temp; wxDay = day;
        setContentDescription(text());
        requestLayout();
        invalidate();
    }

    // sized to half the clock: the digits are about half as tall, and the view sits on the clock's baseline
    @Override protected void onMeasure(int w, int h) {
        Paint.FontMetrics fm = tp.getFontMetrics();
        setMeasuredDimension((int) Math.ceil((ICON + GAP) * d + tp.measureText(text()) + 2 * d),
                (int) Math.ceil(-fm.ascent + fm.descent));
    }

    @Override public int getBaseline() { return (int) Math.ceil(-tp.getFontMetrics().ascent); }

    /** Height of the digits, measured from the baseline. */
    private float capH() {
        Rect r = new Rect();
        tp.getTextBounds("0", 0, 1, r);
        return -r.top;
    }

    @Override protected void onDraw(Canvas c) {
        if (wxCode < 0) return;
        int col = Ui.TEXT_DIM;
        float base = getBaseline(), cap = capH();
        float cy = base - cap / 2f;                     // icon centred on the digits
        float k = cap * 1.25f / (20 * d);               // the icon is drawn about 20 dp tall at k = 1
        c.save();
        c.scale(k, k, ICON * d / 2, cy);
        drawIcon(c, ICON * d / 2, cy, col);
        c.restore();
        tp.setColor(col);
        c.drawText(text(), (ICON + GAP) * d, base, tp);
    }

    private Path cloud(float cx, float cy, float k) {
        Path a = new Path(), t = new Path();
        float u = d * k;
        a.addCircle(cx - 4.5f * u, cy + 1.5f * u, 4.5f * u, Path.Direction.CW);
        t.addCircle(cx + 0.5f * u, cy - 2f * u, 6f * u, Path.Direction.CW);
        a.op(t, Path.Op.UNION);
        t.reset();
        t.addCircle(cx + 6f * u, cy + 2f * u, 4f * u, Path.Direction.CW);
        a.op(t, Path.Op.UNION);
        t.reset();
        t.addRoundRect(new RectF(cx - 9f * u, cy + 1.5f * u, cx + 10f * u, cy + 6f * u), 2.2f * u, 2.2f * u, Path.Direction.CW);
        a.op(t, Path.Op.UNION);
        return a;
    }

    private void sun(Canvas c, float cx, float cy, float rad, int col) {
        p.setColor(col);
        c.drawCircle(cx, cy, rad, p);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i;
            c.drawLine(cx + (float) Math.cos(a) * rad * 1.65f, cy + (float) Math.sin(a) * rad * 1.65f,
                    cx + (float) Math.cos(a) * rad * 2.2f, cy + (float) Math.sin(a) * rad * 2.2f, p);
        }
    }

    private void drawIcon(Canvas c, float cx, float cy, int col) {
        float u = d;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.9f * u);
        p.setColor(col);
        int k = Weather.kind(wxCode);
        if (k == 0 && wxDay) { sun(c, cx, cy, 4.2f * u, col); return; }
        if (k == 0) {                                   // clear night: crescent moon
            Path m = new Path(), cut = new Path();
            m.addCircle(cx, cy, 8 * u, Path.Direction.CW);
            cut.addCircle(cx + 5 * u, cy - 4 * u, 7 * u, Path.Direction.CW);
            m.op(cut, Path.Op.DIFFERENCE);
            c.drawPath(m, p);
            return;
        }
        if (k == 3) {                                   // fog
            c.drawLine(cx - 9 * u, cy - 5 * u, cx + 7 * u, cy - 5 * u, p);
            c.drawLine(cx - 7 * u, cy, cx + 9 * u, cy, p);
            c.drawLine(cx - 9 * u, cy + 5 * u, cx + 5 * u, cy + 5 * u, p);
            return;
        }
        boolean below = k >= 4;
        Path cl = cloud(cx, below ? cy - 3.5f * u : cy + 1 * u, below ? 0.9f : 1f);
        if (k == 1) {                                   // sun (or moon) peeking out from behind the cloud
            c.save();
            c.clipOutPath(cl);
            if (wxDay) sun(c, cx - 4 * u, cy - 4.5f * u, 3.2f * u, col);
            else c.drawCircle(cx - 4 * u, cy - 4.5f * u, 4.5f * u, p);
            c.restore();
        }
        c.drawPath(cl, p);
        if (k == 4) {
            for (int i = -1; i <= 1; i++) c.drawLine(cx + i * 5 * u + 1.5f * u, cy + 5.5f * u, cx + i * 5 * u - 0.5f * u, cy + 9.5f * u, p);
        } else if (k == 5) {
            p.setStyle(Paint.Style.FILL);
            for (int i = -1; i <= 1; i++) c.drawCircle(cx + i * 5 * u, cy + 8 * u, 1.4f * u, p);
        } else if (k == 6) {
            p.setStyle(Paint.Style.FILL);
            Path b = new Path();
            b.moveTo(cx + 1.5f * u, cy + 3.5f * u); b.lineTo(cx - 2.5f * u, cy + 8.5f * u); b.lineTo(cx, cy + 8.5f * u);
            b.lineTo(cx - 1.5f * u, cy + 12f * u); b.lineTo(cx + 3f * u, cy + 6.5f * u); b.lineTo(cx + 0.5f * u, cy + 6.5f * u); b.close();
            c.drawPath(b, p);
        }
    }

}
