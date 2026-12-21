package com.arhome.launcher;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * Home background behind everything: black (default, transparent on the glasses), a slow "aurora"
 * in the selected app's colour or a custom one, or a photo (daily landscape, daily painting, or one
 * from the device) dimmed so the clock and the apps stay readable.
 */
final class Backdrop extends FrameLayout {
    static final int BLACK = 0, APP = 1, COLOR = 2, DAILY = 3, ART = 4, PHOTO = 5, PINNED = 6;
    static final int NEUTRAL = 0xFF6B7280;        // aurora colour when an app has no brand colour

    private final FrameLayout photoBox;            // holds both pictures; only this one is zoomed
    private final ImageView imgA, imgB;
    private ImageView top;                           // the picture currently in front
    private String shownKey;                         // which file the front picture is (avoids pointless reloads)
    private boolean zooming, hiding;
    private final View scrim;
    private int mode = BLACK, dim = 1;
    private boolean motion = true, running;
    private int color = 0, appColor = NEUTRAL, shaderColor = 1;
    private ValueAnimator colorAnim;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix m = new Matrix();
    private Shader[] shaders;
    private float t;
    private int loadSeq;
    /** Screensaver look: no dimming, stronger aurora, always moving. */
    boolean bare;
    /** The screensaver may show another mode than the home screen (e.g. a picture when there is no background). */
    int forceMode = -1;
    boolean inDream;
    private static int lastApp;
    /** Runs on the main thread when the accent changed because the background picture did. */
    Runnable onAccent;

    Backdrop(Context c) {
        super(c);
        setWillNotDraw(false);
        photoBox = new FrameLayout(c);
        photoBox.setVisibility(GONE);
        imgA = new ImageView(c);
        imgB = new ImageView(c);
        imgA.setScaleType(ImageView.ScaleType.CENTER_CROP);
        imgB.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photoBox.addView(imgA, new LayoutParams(-1, -1));
        photoBox.addView(imgB, new LayoutParams(-1, -1));
        top = imgA;
        if (lastApp != 0) appColor = lastApp;
        addView(photoBox, new LayoutParams(-1, -1));
        scrim = new View(c);
        scrim.setVisibility(GONE);
        addView(scrim, new LayoutParams(-1, -1));
    }

    static boolean isPhoto(int mode) { return mode == DAILY || mode == ART || mode == PHOTO || mode == PINNED; }

    /** Re-read the settings (call after any change and in onResume). */
    void apply() {
        Context c = getContext();
        int old = mode;
        mode = forceMode >= 0 ? forceMode : Prefs.bgMode(c);
        dim = Prefs.bgDim(c);
        motion = Prefs.bgMotion(c);
        if (isPhoto(mode)) {
            scrim.setBackground(scrimFor(dim));
            if (bare) scrim.setAlpha(0f);
            if (hiding || photoBox.getVisibility() != VISIBLE) showBox();
            loadPhoto();
            color = 0;
        } else {
            hideBox();
            if (mode == COLOR) fadeTo(Prefs.bgColor(c));
            else if (mode == APP) fadeTo(appColor);
            else color = 0;
        }
        restartMotion();
        invalidate();
        if (old != mode) refreshAccent();
    }

    /** "Accent from background": re-derive the accent and tell the host if it moved. */
    private void refreshAccent() {
        Context c = getContext();
        if (inDream || Prefs.accent(c) != Ui.ACCENT_BG) return;
        int before = Ui.ACCENT;
        Ui.refreshAccent(c);
        if (before != Ui.ACCENT && onAccent != null) onAccent.run();
    }

    private void showBox() {
        hiding = false;
        imgA.animate().cancel();
        imgB.animate().cancel();
        scrim.animate().cancel();
        photoBox.setVisibility(VISIBLE);
        scrim.setVisibility(VISIBLE);
        if (shownKey != null) {                       // the picture was still fading out: bring it back
            top.setAlpha(1f);
            scrim.setAlpha(bare ? 0f : 1f);
        } else {
            scrim.setAlpha(0f);
            if (!bare) scrim.animate().alpha(1f).setDuration(500).start();
        }
    }

    private void hideBox() {
        if (photoBox.getVisibility() != VISIBLE || hiding) return;
        hiding = true;
        loadSeq++;                                    // a decode that finishes now must not bring the picture back
        top.animate().alpha(0f).setDuration(450).start();
        scrim.animate().alpha(0f).setDuration(450).withEndAction(new Runnable() {
            @Override public void run() {
                if (!hiding) return;
                hiding = false;
                photoBox.setVisibility(GONE);
                scrim.setVisibility(GONE);
                imgA.setImageDrawable(null);
                imgB.setImageDrawable(null);
                shownKey = null;
                stopZoom(false);
            }
        }).start();
    }

    /** The focused app changed (only used by the "app colour" background). */
    void setAppColor(int brand) {
        appColor = brand == 0 ? NEUTRAL : (brand | 0xFF000000);
        lastApp = appColor;
        if (mode == APP) fadeTo(appColor);
    }

    /** Live preview while picking a custom colour. */
    void preview(int col) { if (mode == COLOR) { if (colorAnim != null) colorAnim.cancel(); color = col; invalidate(); } }

    void resume() { running = true; restartMotion(); }

    /** In-app screensaver: lift the dimming, strengthen the colour and keep it moving. */
    void setBare(boolean b) {
        if (bare == b) return;
        bare = b;
        if (photoBox.getVisibility() == VISIBLE) { scrim.animate().cancel(); scrim.animate().alpha(b ? 0f : 1f).setDuration(900).start(); }
        shaders = null;
        invalidate();
        restartMotion();
    }

    private boolean moving() { return motion || bare; }

    void pause() {
        running = false;
        removeCallbacks(tick);
        stopZoom(false);
    }

    // ---------- photo ----------

    private Drawable scrimFor(int level) {
        int[] a = {0x55, 0x8C, 0xB8};                    // overall dim: light, medium, strong
        int all = a[Math.max(0, Math.min(2, level))] << 24;
        GradientDrawable top = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x99000000, 0x00000000, 0x00000000});
        GradientDrawable bottom = new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0x80000000, 0x00000000, 0x00000000});
        return new LayerDrawable(new Drawable[]{new ColorDrawable(all), top, bottom});
    }

    private String keyOf(int which) {
        java.io.File f = Wallpapers.file(getContext(), which);
        return f.exists() ? which + ":" + f.lastModified() + ":" + f.length() : null;
    }

    void loadPhoto() {
        final int seq = ++loadSeq, which = mode;
        final Context c = getContext();
        final int w = Math.max(1, c.getResources().getDisplayMetrics().widthPixels);
        final int h = Math.max(1, c.getResources().getDisplayMetrics().heightPixels);
        final String key = keyOf(which);
        if (key != null && key.equals(shownKey)) {
            // same picture already in front: nothing to decode, nothing to flash
            if (Prefs.accent(c) == Ui.ACCENT_BG && !key.equals(Prefs.prefs(c).getString("bg_dominant_key", ""))) {
                Wallpapers.IO.execute(new Runnable() {
                    @Override public void run() {
                        Bitmap b = Wallpapers.load(c, which, w / 4, h / 4);
                        final int dom = b == null ? 0 : Thumbs.accentOf(b);
                        post(new Runnable() {
                            @Override public void run() {
                                if (mode != which) return;
                                Prefs.setBgDominant(c, dom);
                                Prefs.prefs(c).edit().putString("bg_dominant_key", key).apply();
                                refreshAccent();
                            }
                        });
                    }
                });
            }
        } else if (key != null) {
            Wallpapers.IO.execute(new Runnable() {
                @Override public void run() {
                    final Bitmap b = Wallpapers.load(c, which, w, h);
                    final int dom = b == null ? 0 : Thumbs.accentOf(b);
                    post(new Runnable() {
                        @Override public void run() {
                            if (seq != loadSeq || mode != which || b == null) return;
                            Prefs.setBgDominant(c, dom);
                            Prefs.prefs(c).edit().putString("bg_dominant_key", key).apply();
                            refreshAccent();
                            show(b, key);
                        }
                    });
                }
            });
        }
        // fetch today's / the chosen picture if it is missing or old; reload when it arrives
        Wallpapers.refresh(c, which, new Runnable() {
            @Override public void run() { if (mode == which) loadPhoto(); }
        });
    }

    /** Puts a new picture on top of the current one and fades it in, so there is never a dark or white gap. */
    private void show(Bitmap b, String key) {
        imgA.animate().cancel();
        imgB.animate().cancel();
        final ImageView old = top;
        final ImageView next = top == imgA ? imgB : imgA;
        if (shownKey != null) {
            old.setAlpha(1f);
            next.setImageBitmap(b);
            next.setAlpha(0f);
            next.bringToFront();
            top = next;
            shownKey = key;
            next.animate().alpha(1f).setDuration(700).withEndAction(new Runnable() {
                @Override public void run() { old.setImageDrawable(null); }
            }).start();
        } else {
            next.setImageBitmap(b);
            next.setAlpha(0f);
            top = next;
            shownKey = key;
            next.animate().alpha(1f).setDuration(600).start();
        }
        restartMotion();
    }

    // ---------- motion ----------

    private void restartMotion() {
        removeCallbacks(tick);
        if (!running || !moving() || !isPhoto(mode) || shownKey == null) {
            if (zooming) stopZoom(true);
        } else if (!zooming) {
            zooming = true;
            zoom(true);
        }
        if (running && moving() && (mode == APP || mode == COLOR)) post(tick);
    }

    /** Stops the zoom; {@code smooth} eases back to normal size instead of jumping. */
    private void stopZoom(boolean smooth) {
        zooming = false;
        photoBox.animate().cancel();
        if (smooth) photoBox.animate().scaleX(1f).scaleY(1f).setDuration(500).start();
        else { photoBox.setScaleX(1f); photoBox.setScaleY(1f); }
    }

    /** Slow Ken Burns zoom on photos (hardware-accelerated, nearly free). It keeps going across picture changes. */
    private void zoom(final boolean in) {
        photoBox.animate().scaleX(in ? 1.035f : 1f).scaleY(in ? 1.035f : 1f).setDuration(90000)
                .setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator())
                .withEndAction(new Runnable() { @Override public void run() { if (zooming && running && moving()) zoom(!in); } })
                .start();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            t += 0.02f;
            invalidate();
            if (running && moving() && (mode == APP || mode == COLOR)) postDelayed(this, 50);   // ~20 fps is plenty for a slow drift
        }
    };

    // ---------- aurora ----------

    private void fadeTo(final int target) {
        if (colorAnim != null) colorAnim.cancel();
        if (color == 0) { color = target; invalidate(); return; }
        final int from = color;
        colorAnim = ValueAnimator.ofFloat(0f, 1f);
        colorAnim.setDuration(700);
        final ArgbEvaluator ev = new ArgbEvaluator();
        colorAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                color = (int) ev.evaluate((float) a.getAnimatedValue(), from, target);
                invalidate();
            }
        });
        colorAnim.start();
    }

    private static int shift(int col, float dh, float v) {
        float[] hsv = new float[3];
        Color.colorToHSV(col, hsv);
        hsv[0] = (hsv[0] + dh + 360) % 360;
        hsv[2] = Math.min(1f, hsv[2] * v);
        return Color.HSVToColor(hsv);
    }

    private static int alpha(int col, int a) { return (col & 0x00FFFFFF) | (Math.max(0, Math.min(255, a)) << 24); }

    @Override protected void onDraw(Canvas c) {
        if ((mode != APP && mode != COLOR) || color == 0) return;
        float w = getWidth(), h = getHeight();
        if (w == 0) return;
        if (shaders == null || shaderColor != color) {
            int[] base = {150, 105, 65};                  // strength for light, medium, strong dim
            int a = bare ? 200 : base[Math.max(0, Math.min(2, dim))];
            int c1 = alpha(color, a), c2 = alpha(shift(color, 22, 0.95f), a * 3 / 4), c3 = alpha(shift(color, -18, 0.85f), a * 2 / 3);
            shaders = new Shader[]{
                    new RadialGradient(0, 0, w * 0.62f, new int[]{c1, alpha(c1, Color.alpha(c1) / 3), 0}, new float[]{0, 0.55f, 1}, Shader.TileMode.CLAMP),
                    new RadialGradient(0, 0, w * 0.42f, new int[]{c2, 0}, null, Shader.TileMode.CLAMP),
                    new RadialGradient(0, 0, w * 0.38f, new int[]{c3, 0}, null, Shader.TileMode.CLAMP)};
            shaderColor = color;
        }
        float[][] pos = {
                {w * (0.5f + 0.10f * (float) Math.sin(t * 0.7)), h * (1.02f + 0.05f * (float) Math.cos(t * 0.5))},
                {w * (0.14f + 0.07f * (float) Math.cos(t * 0.6)), h * (0.18f + 0.08f * (float) Math.sin(t * 0.8))},
                {w * (0.86f + 0.06f * (float) Math.sin(t * 0.5)), h * (0.30f + 0.08f * (float) Math.cos(t * 0.9))}};
        for (int i = 0; i < 3; i++) {
            m.setTranslate(pos[i][0], pos[i][1]);
            shaders[i].setLocalMatrix(m);
            p.setShader(shaders[i]);
            c.drawRect(0, 0, w, h, p);
        }
    }
}
