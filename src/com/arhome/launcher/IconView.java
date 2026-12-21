package com.arhome.launcher;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Small line icons drawn with Canvas so they stay crisp and need no assets. */
public class IconView extends View {
    static final int SUN = 0, SPEAKER = 1, EYE = 2, MOON = 3, WIFI = 4, BT = 5, LABELS = 6, GRID = 7,
            GEAR = 8, TIMER = 9, POWER = 10, HELP = 11, PLUS = 12, BATTERY = 13, HEADPHONES = 14,
            CHECK = 15, BACK = 16, OPEN = 17, MINUS = 18, INFO = 19, HOME = 20, IMAGE = 21,
            PLAY = 22, PAUSE = 23, REW = 24, FWD = 25, LINK = 26, SLIDERS = 27, CALENDAR = 28, GLOW = 29, DOWN = 30, CLOUD = 31, BAR = 32, CLOCK = 33,
            MOTION = 34, PAINTING = 35, LANDSCAPE = 36, FOLDER = 37, PIN = 38, UP = 39, ETHERNET = 40;

    private int type;

    void setIcon(int t) { if (t != type) { type = t; invalidate(); } }
    private int color = Ui.TEXT;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();

    IconView(Context c, int type) {
        super(c);
        this.type = type;
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
    }

    void setColor(int c) { color = c; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight());
        float cx = getWidth() / 2f, cy = getHeight() / 2f, u = s / 24f; // 24-unit grid
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.9f * u);
        switch (type) {
            case SUN:
                c.drawCircle(cx, cy, 4.5f * u, p);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4 * i;
                    c.drawLine(cx + (float) Math.cos(a) * 7.5f * u, cy + (float) Math.sin(a) * 7.5f * u,
                            cx + (float) Math.cos(a) * 10f * u, cy + (float) Math.sin(a) * 10f * u, p);
                }
                break;
            case SPEAKER:
                path.reset();
                path.moveTo(cx - 9 * u, cy - 3.5f * u); path.lineTo(cx - 5 * u, cy - 3.5f * u);
                path.lineTo(cx, cy - 8 * u); path.lineTo(cx, cy + 8 * u);
                path.lineTo(cx - 5 * u, cy + 3.5f * u); path.lineTo(cx - 9 * u, cy + 3.5f * u); path.close();
                c.drawPath(path, p);
                r.set(cx - 2 * u, cy - 5 * u, cx + 6 * u, cy + 5 * u); c.drawArc(r, -50, 100, false, p);
                r.set(cx - 2 * u, cy - 9 * u, cx + 10 * u, cy + 9 * u); c.drawArc(r, -50, 100, false, p);
                break;
            case EYE:
                path.reset();
                path.moveTo(cx - 10 * u, cy);
                path.quadTo(cx, cy - 10 * u, cx + 10 * u, cy);
                path.quadTo(cx, cy + 10 * u, cx - 10 * u, cy);
                c.drawPath(path, p);
                c.drawCircle(cx, cy, 3 * u, p);
                break;
            case MOON:
                path.reset();
                path.addCircle(cx, cy, 8.5f * u, Path.Direction.CW);
                Path cut = new Path();
                cut.addCircle(cx + 5 * u, cy - 4 * u, 7.5f * u, Path.Direction.CW);
                path.op(cut, Path.Op.DIFFERENCE);
                c.drawPath(path, p);
                break;
            case ETHERNET:                               // three boxes joined like a network
                p.setStyle(Paint.Style.FILL);
                c.drawRect(cx - 2.5f * u, cy - 8.5f * u, cx + 2.5f * u, cy - 3.5f * u, p);
                c.drawRect(cx - 9.5f * u, cy + 3.5f * u, cx - 4.5f * u, cy + 8.5f * u, p);
                c.drawRect(cx + 4.5f * u, cy + 3.5f * u, cx + 9.5f * u, cy + 8.5f * u, p);
                p.setStyle(Paint.Style.STROKE);
                c.drawLine(cx, cy - 3.5f * u, cx, cy, p);
                c.drawLine(cx - 7 * u, cy, cx + 7 * u, cy, p);
                c.drawLine(cx - 7 * u, cy, cx - 7 * u, cy + 3.5f * u, p);
                c.drawLine(cx + 7 * u, cy, cx + 7 * u, cy + 3.5f * u, p);
                break;
            case WIFI:
                for (int i = 1; i <= 3; i++) {
                    float rad = i * 4.6f * u;
                    r.set(cx - rad, cy + 6 * u - rad, cx + rad, cy + 6 * u + rad);
                    c.drawArc(r, 225, 90, false, p);
                }
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy + 6 * u, 1.6f * u, p);
                break;
            case HEADPHONES:
                r.set(cx - 8 * u, cy - 8 * u, cx + 8 * u, cy + 8 * u);
                c.drawArc(r, 180, 180, false, p);
                c.drawLine(cx - 8 * u, cy, cx - 8 * u, cy + 4 * u, p);
                c.drawLine(cx + 8 * u, cy, cx + 8 * u, cy + 4 * u, p);
                r.set(cx - 10 * u, cy + 1 * u, cx - 5 * u, cy + 9 * u); c.drawRoundRect(r, 2 * u, 2 * u, p);
                r.set(cx + 5 * u, cy + 1 * u, cx + 10 * u, cy + 9 * u); c.drawRoundRect(r, 2 * u, 2 * u, p);
                break;
            case BT:
                path.reset();
                path.moveTo(cx - 5 * u, cy - 5 * u); path.lineTo(cx + 5 * u, cy + 5 * u);
                path.lineTo(cx, cy + 10 * u); path.lineTo(cx, cy - 10 * u);
                path.lineTo(cx + 5 * u, cy - 5 * u); path.lineTo(cx - 5 * u, cy + 5 * u);
                c.drawPath(path, p);
                break;
            case LABELS:
                r.set(cx - 10 * u, cy - 7 * u, cx + 10 * u, cy + 3 * u);
                c.drawRoundRect(r, 2 * u, 2 * u, p);
                c.drawLine(cx - 6 * u, cy + 8 * u, cx + 6 * u, cy + 8 * u, p);
                break;
            case GRID:
                for (int i = 0; i < 4; i++) {
                    float x = cx + (i % 2 == 0 ? -9 : 1) * u, y = cy + (i < 2 ? -9 : 1) * u;
                    r.set(x, y, x + 8 * u, y + 8 * u);
                    c.drawRoundRect(r, 2 * u, 2 * u, p);
                }
                break;
            case GEAR:
                c.drawCircle(cx, cy, 3.2f * u, p);
                path.reset();
                for (int i = 0; i < 16; i++) {
                    double a = Math.PI * 2 * i / 16 - Math.PI / 16;
                    float rad = (i % 2 == 0) ? 9.6f * u : 7.2f * u;
                    float x = cx + (float) Math.cos(a) * rad, y = cy + (float) Math.sin(a) * rad;
                    if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                    double a2 = a + Math.PI / 8;
                    path.lineTo(cx + (float) Math.cos(a2) * rad, cy + (float) Math.sin(a2) * rad);
                }
                path.close();
                c.drawPath(path, p);
                break;
            case SLIDERS:
                for (int i = 0; i < 3; i++) {
                    float y = cy + (i - 1) * 7 * u, k = cx + (i == 1 ? 4 : -4) * u;
                    c.drawLine(cx - 10 * u, y, cx + 10 * u, y, p);
                    p.setStyle(Paint.Style.FILL);
                    c.drawCircle(k, y, 2.6f * u, p);
                    p.setStyle(Paint.Style.STROKE);
                }
                break;
            case CALENDAR:
                r.set(cx - 9 * u, cy - 7 * u, cx + 9 * u, cy + 9 * u);
                c.drawRoundRect(r, 2.5f * u, 2.5f * u, p);
                c.drawLine(cx - 9 * u, cy - 2 * u, cx + 9 * u, cy - 2 * u, p);
                c.drawLine(cx - 4.5f * u, cy - 10 * u, cx - 4.5f * u, cy - 5 * u, p);
                c.drawLine(cx + 4.5f * u, cy - 10 * u, cx + 4.5f * u, cy - 5 * u, p);
                break;
            case DOWN:
                path.reset();
                path.moveTo(cx - 7 * u, cy - 3.5f * u); path.lineTo(cx, cy + 3.5f * u); path.lineTo(cx + 7 * u, cy - 3.5f * u);
                c.drawPath(path, p);
                break;
            case UP:
                path.reset();
                path.moveTo(cx - 7 * u, cy + 3.5f * u); path.lineTo(cx, cy - 3.5f * u); path.lineTo(cx + 7 * u, cy + 3.5f * u);
                c.drawPath(path, p);
                break;
            case CLOUD: {
                Path a = new Path(), t = new Path();
                a.addCircle(cx - 4.5f * u, cy + 2 * u, 4.5f * u, Path.Direction.CW);
                t.addCircle(cx + 0.5f * u, cy - 2 * u, 6 * u, Path.Direction.CW); a.op(t, Path.Op.UNION); t.reset();
                t.addCircle(cx + 6 * u, cy + 2.5f * u, 4 * u, Path.Direction.CW); a.op(t, Path.Op.UNION); t.reset();
                t.addRoundRect(new RectF(cx - 9 * u, cy + 2 * u, cx + 10 * u, cy + 6.5f * u), 2.2f * u, 2.2f * u, Path.Direction.CW);
                a.op(t, Path.Op.UNION);
                c.drawPath(a, p);
                break;
            }
            case BAR:
                r.set(cx - 10 * u, cy - 8 * u, cx + 10 * u, cy + 8 * u);
                c.drawRoundRect(r, 3 * u, 3 * u, p);
                c.drawLine(cx - 10 * u, cy - 3 * u, cx + 10 * u, cy - 3 * u, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx + 6 * u, cy - 5.5f * u, 1 * u, p);
                c.drawCircle(cx + 3 * u, cy - 5.5f * u, 1 * u, p);
                break;
            case CLOCK:
                c.drawCircle(cx, cy, 9 * u, p);
                c.drawLine(cx, cy, cx, cy - 5 * u, p);
                c.drawLine(cx, cy, cx + 4 * u, cy + 2 * u, p);
                break;
            case GLOW:
                r.set(cx - 6 * u, cy - 4 * u, cx + 6 * u, cy + 4 * u);
                c.drawRoundRect(r, 1.5f * u, 1.5f * u, p);
                int a0 = p.getAlpha();
                p.setAlpha(a0 * 2 / 5);
                r.set(cx - 10 * u, cy - 8 * u, cx + 10 * u, cy + 8 * u);
                c.drawRoundRect(r, 4 * u, 4 * u, p);
                p.setAlpha(a0);
                break;
            case TIMER:
                c.drawCircle(cx, cy + 1 * u, 8.5f * u, p);
                c.drawLine(cx, cy + 1 * u, cx, cy - 4 * u, p);
                c.drawLine(cx, cy + 1 * u, cx + 3.5f * u, cy + 3 * u, p);
                c.drawLine(cx - 3 * u, cy - 10 * u, cx + 3 * u, cy - 10 * u, p);
                break;
            case POWER:
                r.set(cx - 8.5f * u, cy - 8 * u, cx + 8.5f * u, cy + 9 * u);
                c.drawArc(r, -60, 300, false, p);
                c.drawLine(cx, cy - 10 * u, cx, cy - 1 * u, p);
                break;
            case HELP:
                r.set(cx - 10 * u, cy - 6 * u, cx + 10 * u, cy + 6 * u);
                c.drawRoundRect(r, 5 * u, 5 * u, p);       // glasses frame
                c.drawCircle(cx - 4.5f * u, cy, 2.6f * u, p);
                c.drawCircle(cx + 4.5f * u, cy, 2.6f * u, p);
                break;
            case PLUS:
                c.drawLine(cx - 8 * u, cy, cx + 8 * u, cy, p);
                c.drawLine(cx, cy - 8 * u, cx, cy + 8 * u, p);
                break;
            case CHECK:
                path.reset();
                path.moveTo(cx - 7 * u, cy + 0.5f * u); path.lineTo(cx - 2 * u, cy + 5.5f * u); path.lineTo(cx + 8 * u, cy - 5 * u);
                c.drawPath(path, p);
                break;
            case BACK:
                path.reset();
                path.moveTo(cx + 3 * u, cy - 7 * u); path.lineTo(cx - 4 * u, cy); path.lineTo(cx + 3 * u, cy + 7 * u);
                c.drawPath(path, p);
                break;
            case OPEN:
                path.reset();
                path.moveTo(cx - 5 * u, cy - 8 * u); path.lineTo(cx + 8 * u, cy); path.lineTo(cx - 5 * u, cy + 8 * u); path.close();
                c.drawPath(path, p);
                break;
            case MINUS:
                c.drawCircle(cx, cy, 9.5f * u, p);
                c.drawLine(cx - 5 * u, cy, cx + 5 * u, cy, p);
                break;
            case INFO:
                c.drawCircle(cx, cy, 9.5f * u, p);
                c.drawLine(cx, cy - 1 * u, cx, cy + 5 * u, p);
                c.drawPoint(cx, cy - 5 * u, p);
                break;
            case HOME:
                path.reset();
                path.moveTo(cx - 9 * u, cy - 1 * u); path.lineTo(cx, cy - 9 * u); path.lineTo(cx + 9 * u, cy - 1 * u);
                c.drawPath(path, p);
                path.reset();
                path.moveTo(cx - 6.5f * u, cy - 3 * u); path.lineTo(cx - 6.5f * u, cy + 8 * u); path.lineTo(cx + 6.5f * u, cy + 8 * u);
                path.lineTo(cx + 6.5f * u, cy - 3 * u);
                c.drawPath(path, p);
                break;
            case IMAGE:
                r.set(cx - 10 * u, cy - 8 * u, cx + 10 * u, cy + 8 * u);
                c.drawRoundRect(r, 2.5f * u, 2.5f * u, p);
                path.reset();
                path.moveTo(cx - 10 * u, cy + 5 * u); path.lineTo(cx - 3 * u, cy - 2 * u); path.lineTo(cx + 2 * u, cy + 3 * u);
                path.lineTo(cx + 5 * u, cy); path.lineTo(cx + 10 * u, cy + 5 * u);
                c.drawPath(path, p);
                c.drawCircle(cx + 5 * u, cy - 4 * u, 1.6f * u, p);
                break;
            case PLAY:
                p.setStyle(Paint.Style.FILL);
                path.reset();
                path.moveTo(cx - 5 * u, cy - 8 * u); path.lineTo(cx + 8 * u, cy); path.lineTo(cx - 5 * u, cy + 8 * u); path.close();
                c.drawPath(path, p);
                break;
            case PAUSE:
                p.setStyle(Paint.Style.FILL);
                r.set(cx - 7 * u, cy - 8 * u, cx - 2.5f * u, cy + 8 * u); c.drawRoundRect(r, 1.2f * u, 1.2f * u, p);
                r.set(cx + 2.5f * u, cy - 8 * u, cx + 7 * u, cy + 8 * u); c.drawRoundRect(r, 1.2f * u, 1.2f * u, p);
                break;
            case REW:
            case FWD: {
                // circular arrow with "10"
                float dir = type == FWD ? 1 : -1;
                r.set(cx - 8.5f * u, cy - 8.5f * u, cx + 8.5f * u, cy + 8.5f * u);
                c.drawArc(r, type == FWD ? -60 : -120, dir * 300, false, p);
                float ax = cx + dir * 4.2f * u, ay = cy - 7.4f * u;
                c.drawLine(ax, ay, ax - dir * 3.2f * u, ay - 2.6f * u, p);
                c.drawLine(ax, ay, ax - dir * 3.4f * u, ay + 2.4f * u, p);
                p.setStyle(Paint.Style.FILL);
                p.setTextSize(7.5f * u);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                c.drawText("10", cx, cy + 2.8f * u, p);
                break;
            }
            case LINK:
                r.set(cx - 10 * u, cy - 4 * u, cx + 1 * u, cy + 4 * u); c.drawRoundRect(r, 4 * u, 4 * u, p);
                r.set(cx - 1 * u, cy - 4 * u, cx + 10 * u, cy + 4 * u); c.drawRoundRect(r, 4 * u, 4 * u, p);
                break;
            case MOTION:
                for (int i = 0; i < 3; i++) {
                    float y = cy + (i - 1) * 6 * u, x0 = cx - 10 * u + (i == 1 ? 0 : 3 * u), x1 = cx + 3 * u - (i == 1 ? 0 : 3 * u);
                    c.drawLine(x0, y, x1, y, p);
                }
                path.reset();
                path.moveTo(cx + 3 * u, cy - 5 * u); path.lineTo(cx + 10 * u, cy); path.lineTo(cx + 3 * u, cy + 5 * u);
                c.drawPath(path, p);
                break;
            case PAINTING:
                r.set(cx - 9 * u, cy - 9 * u, cx + 9 * u, cy + 4 * u);
                c.drawRoundRect(r, 1.5f * u, 1.5f * u, p);
                r.set(cx - 5.5f * u, cy - 5.5f * u, cx + 5.5f * u, cy + 0.5f * u);
                c.drawRect(r, p);
                c.drawLine(cx - 5 * u, cy + 4 * u, cx - 8 * u, cy + 10 * u, p);
                c.drawLine(cx + 5 * u, cy + 4 * u, cx + 8 * u, cy + 10 * u, p);
                c.drawLine(cx, cy + 4 * u, cx, cy + 10 * u, p);
                break;
            case LANDSCAPE:
                c.drawLine(cx - 10 * u, cy + 8 * u, cx + 10 * u, cy + 8 * u, p);
                r.set(cx - 5 * u, cy - 1 * u, cx + 5 * u, cy + 9 * u);
                c.drawArc(r, 180, 180, false, p);                   // sun on the horizon
                for (int i = 1; i <= 3; i++) {
                    double a = Math.PI + Math.PI / 4 * i;
                    c.drawLine(cx + (float) Math.cos(a) * 7.5f * u, cy + 4 * u + (float) Math.sin(a) * 7.5f * u,
                            cx + (float) Math.cos(a) * 10f * u, cy + 4 * u + (float) Math.sin(a) * 10f * u, p);
                }
                break;
            case FOLDER:
                path.reset();
                path.moveTo(cx - 10 * u, cy - 6 * u); path.lineTo(cx - 3.5f * u, cy - 6 * u); path.lineTo(cx - 1 * u, cy - 3 * u);
                path.lineTo(cx + 10 * u, cy - 3 * u); path.lineTo(cx + 10 * u, cy + 8 * u); path.lineTo(cx - 10 * u, cy + 8 * u); path.close();
                c.drawPath(path, p);
                break;
            case PIN:
                path.reset();
                path.moveTo(cx - 3.5f * u, cy - 9 * u); path.lineTo(cx + 3.5f * u, cy - 9 * u);
                path.lineTo(cx + 3 * u, cy - 2 * u); path.lineTo(cx + 6 * u, cy + 1 * u); path.lineTo(cx - 6 * u, cy + 1 * u);
                path.lineTo(cx - 3 * u, cy - 2 * u); path.close();
                c.drawPath(path, p);
                c.drawLine(cx, cy + 1 * u, cx, cy + 10 * u, p);
                break;
            case BATTERY:
                r.set(cx - 9 * u, cy - 5 * u, cx + 7 * u, cy + 5 * u);
                c.drawRoundRect(r, 2 * u, 2 * u, p);
                c.drawLine(cx + 9.5f * u, cy - 2 * u, cx + 9.5f * u, cy + 2 * u, p);
                break;
        }
    }
}
