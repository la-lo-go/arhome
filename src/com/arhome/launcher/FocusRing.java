package com.arhome.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Focus border drawn inside the card (as its foreground), in one of a few styles:
 * 0 solid (brand colour / white), 1 soft white inside, 2 glass (hairline + soft band),
 * 3 light from above (white fading downwards), 4 translucent brand colour.
 */
final class FocusRing extends Drawable {
    static final int STYLES = 5;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float radius, d;
    private boolean on;
    private int color;

    FocusRing(Context c, float radiusPx) {
        radius = radiusPx;
        d = c.getResources().getDisplayMetrics().density;
        p.setStyle(Paint.Style.STROKE);
    }

    void set(boolean on, int color) {
        this.on = on;
        this.color = color;
        invalidateSelf();
    }

    private static int alpha(int col, float a) { return (Math.round(a * 255) << 24) | (col & 0x00FFFFFF); }

    /** Stroke of width w, fully inside the bounds, following the card's corner radius. */
    private void stroke(Canvas c, float inset, float w) {
        float h = inset + w / 2;
        r.set(getBounds());
        r.inset(h, h);
        p.setStrokeWidth(w);
        float rr = Math.max(0, radius - h);
        c.drawRoundRect(r, rr, rr, p);
    }

    private float dim, dimFrom;
    private android.animation.ValueAnimator dimAnim;
    private final Paint dp = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Darkens the card with a black overlay (0..1) instead of fading it, so it stays opaque. */
    void dimTo(float target) {
        if (dimAnim == null && dim == target) return;
        if (dimAnim != null) dimAnim.cancel();
        dimFrom = dim;
        final float to = target;
        dimAnim = android.animation.ValueAnimator.ofFloat(0f, 1f);
        dimAnim.setDuration(170);
        dimAnim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(android.animation.ValueAnimator a) {
                dim = dimFrom + (to - dimFrom) * (Float) a.getAnimatedValue();
                invalidateSelf();
            }
        });
        dimAnim.start();
    }

    @Override public void draw(Canvas c) {
        if (dim > 0.001f) {
            r.set(getBounds());
            dp.setColor(alpha(0x000000, dim));
            c.drawRoundRect(r, radius, radius, dp);
        }
        if (!on) return;
        int style = Ui.ringStyle;
        p.setShader(null);
        switch (style) {
            case 1:   // soft white, inside
                p.setColor(alpha(0xFFFFFF, 0.55f));
                stroke(c, 0, 3 * d);
                break;
            case 2:   // glass: crisp hairline + soft band inside it
                p.setColor(alpha(0xFFFFFF, 0.9f));
                stroke(c, 0, 1.2f * d);
                p.setColor(alpha(0xFFFFFF, 0.28f));
                stroke(c, 1.2f * d, 3.5f * d);
                break;
            case 3: { // light from above: bright top edge fading out towards the bottom
                android.graphics.Rect b = getBounds();
                p.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                        new int[]{alpha(0xFFFFFF, 0.95f), alpha(0xFFFFFF, 0.45f), alpha(0xFFFFFF, 0.12f)},
                        new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                stroke(c, 0, 3 * d);
                break;
            }
            case 4:   // the app's own colour, translucent, inside
                p.setColor(alpha(color, 0.6f));
                stroke(c, 0, 3 * d);
                break;
            default:  // current: solid
                p.setColor(color);
                stroke(c, 0, 3 * d);
        }
    }

    @Override public void setAlpha(int a) {}
    @Override public void setColorFilter(ColorFilter f) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
