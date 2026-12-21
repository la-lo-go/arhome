package com.arhome.launcher;

import android.service.dreams.DreamService;

import java.io.File;

/**
 * Screensaver: the home screen background on its own, without dimming, icons or text.
 * Pictures show as they are; colour backgrounds keep their moving aurora; with no background it shows the latest picture.
 */
public class BackdropDream extends DreamService {
    private Backdrop bd;

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(true);
        bd = new Backdrop(this);
        bd.inDream = true;
        bd.bare = true;
        bd.forceMode = pick(this);
        bd.setBackgroundColor(0xFF000000);
        bd.setAlpha(0f);
        setContentView(bd);
    }

    @Override public void onDreamingStarted() {
        super.onDreamingStarted();
        bd.apply();
        bd.resume();
        bd.animate().alpha(1f).setDuration(1200).start();
    }

    /** -1 = same as the home screen; with no background, the most recent daily picture or painting. */
    static int pick(android.content.Context c) {
        int cur = Prefs.bgMode(c);
        if (cur != Backdrop.BLACK) return -1;
        int best = Backdrop.BLACK;
        long t = 0;
        for (int m : new int[]{Backdrop.DAILY, Backdrop.ART, Backdrop.PINNED}) {
            File f = Wallpapers.file(c, m);
            if (f.exists() && f.lastModified() >= t) { t = f.lastModified(); best = m; }
        }
        return best;
    }

    @Override public void onDreamingStopped() {
        if (bd != null) bd.pause();
        super.onDreamingStopped();
    }

    @Override public void onDetachedFromWindow() {
        bd = null;
        super.onDetachedFromWindow();
    }
}
