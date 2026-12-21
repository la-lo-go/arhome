package com.arhome.launcher;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.service.dreams.DreamService;
import android.widget.ImageView;

import java.io.File;

/** Screensaver: the current background picture, full screen, centre-cropped, nothing else on top. */
public class BackdropDream extends DreamService {
    private ImageView img;

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(true);
        img = new ImageView(this);
        img.setBackgroundColor(Color.BLACK);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        setContentView(img);
    }

    @Override public void onDreamingStarted() {
        super.onDreamingStarted();
        final int w = Math.max(1, getResources().getDisplayMetrics().widthPixels);
        final int h = Math.max(1, getResources().getDisplayMetrics().heightPixels);
        final android.content.Context c = getApplicationContext();
        Wallpapers.IO.execute(new Runnable() {
            @Override public void run() {
                int mode = pick(c);
                final Bitmap b = mode < 0 ? null : Wallpapers.load(c, mode, w, h);
                img.post(new Runnable() {
                    @Override public void run() {
                        if (b == null || img == null) return;
                        img.setImageBitmap(b);
                        img.setScaleX(1f);
                        img.setScaleY(1f);
                        img.animate().scaleX(1.06f).scaleY(1.06f).setDuration(120000).start();
                    }
                });
            }
        });
    }

    /** The current picture mode, else the most recent daily picture or painting; -1 = none (black). */
    private static int pick(android.content.Context c) {
        int cur = Prefs.bgMode(c);
        if (Backdrop.isPhoto(cur) && Wallpapers.file(c, cur).exists()) return cur;
        int best = -1;
        long t = 0;
        for (int m : new int[]{Backdrop.DAILY, Backdrop.ART}) {
            File f = Wallpapers.file(c, m);
            if (f.exists() && f.lastModified() >= t) { t = f.lastModified(); best = m; }
        }
        return best;
    }

    @Override public void onDreamingStopped() {
        if (img != null) img.animate().cancel();
        super.onDreamingStopped();
    }

    @Override public void onDetachedFromWindow() {
        img = null;
        super.onDetachedFromWindow();
    }
}
