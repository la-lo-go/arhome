package com.arhome.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Shared helpers: units, app lookup, banner cards, brand colours. */
final class Ui {
    static final int TEXT = 0xFFE8E8EC;      // off-white: pure white blooms on birdbath optics
    static final int TEXT_DIM = 0xFF9CA0AD;
    static final int PANEL = 0xF0121218;

    private static final Map<String, Integer> BRANDS = new HashMap<>();
    static {
        BRANDS.put("com.plexapp.android", 0xFFE5A00D);
        BRANDS.put("org.jellyfin.androidtv", 0xFFAA5CC3);
        BRANDS.put("tv.twitch.android.app", 0xFF9146FF);
        BRANDS.put("com.google.android.youtube.tv", 0xFFFF3B30);
        BRANDS.put("com.google.android.youtube.tvkids", 0xFFFF3B30);
        BRANDS.put("com.amazon.amazonvideo.livingroom", 0xFF1FA2F1);
        BRANDS.put("com.netflix.ninja", 0xFFE50914);
        BRANDS.put("com.disney.disneyplus", 0xFF1F80E0);
        BRANDS.put("com.hbo.hbonow", 0xFF7B2CF5);
        BRANDS.put("com.spotify.tv.android", 0xFF1DB954);
        BRANDS.put("org.videolan.vlc", 0xFFFF8800);
        BRANDS.put("com.android.vending", 0xFF01875F);
        BRANDS.put("com.crunchyroll.crunchyroid", 0xFFF47521);
    }
    private static final Map<String, Integer> brandCache = new HashMap<>();

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static Intent launchIntent(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        if (i != null) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        return i;
    }

    /** Installed, enabled and not suspended (debloated apps are suspended). */
    static boolean usable(Context c, String pkg) {
        try {
            ApplicationInfo ai = c.getPackageManager().getApplicationInfo(pkg, 0);
            return ai.enabled && (ai.flags & ApplicationInfo.FLAG_SUSPENDED) == 0;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    static String label(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return pkg;
        }
    }

    static Drawable banner(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        try {
            Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (i != null && i.getComponent() != null) {
                Drawable d = pm.getActivityBanner(i.getComponent());
                if (d != null) return d;
            }
            Drawable d = pm.getApplicationBanner(pkg);
            if (d != null) return d;
        } catch (Exception ignored) {}
        return null;
    }

    static Drawable icon(Context c, String pkg) {
        try { return c.getPackageManager().getApplicationIcon(pkg); } catch (Exception e) { return null; }
    }

    static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    static void clipRound(View v, final float radiusPx) {
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
            }
        });
        v.setClipToOutline(true);
    }

    /** 16:9 card with the app banner, or icon + name on a brand gradient when there's no banner. */
    static FrameLayout card(Context c, String pkg, int wPx, int hPx) {
        float r = dp(c, 14);
        FrameLayout card = new FrameLayout(c);
        card.setBackground(round(0xFF15151C, r));
        clipRound(card, r);
        Drawable b = banner(c, pkg);
        if (b != null) {
            ImageView iv = new ImageView(c);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageDrawable(b);
            // Light banners (YouTube, Play Store...) are big white slabs on AR glasses:
            // show them "smart-inverted" (dark background, same hues), like a dark-mode logo.
            if (isLight(b)) {
                iv.setColorFilter(new ColorMatrixColorFilter(smartInvert()));
                card.setBackground(round(Color.BLACK, r));
            }
            card.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        } else {
            int brand = brand(c, pkg);
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{darken(brand, 0.8f), darken(brand, 0.35f)});
            g.setCornerRadius(r);
            card.setBackground(g);
            ImageView iv = new ImageView(c);
            iv.setImageDrawable(icon(c, pkg));
            int s = Math.round(hPx * 0.42f);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(s, s, Gravity.CENTER_HORIZONTAL);
            lp.topMargin = Math.round(hPx * 0.14f);
            card.addView(iv, lp);
            TextView tv = new TextView(c);
            tv.setText(label(c, pkg));
            tv.setTextColor(TEXT);
            tv.setTextSize(12);
            tv.setSingleLine(true);
            FrameLayout.LayoutParams lp2 = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            lp2.bottomMargin = Math.round(hPx * 0.08f);
            card.addView(tv, lp2);
        }
        attachRing(card, r);
        return card;
    }

    /** Mean luminance of the drawable's border area (where the background shows). */
    static boolean isLight(Drawable d) {
        try {
            Bitmap bm = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, 64, 36);
            d.draw(new Canvas(bm));
            double sum = 0;
            int n = 0;
            for (int y = 0; y < 36; y++) for (int x = 0; x < 64; x++) {
                if (x > 3 && x < 60 && y > 3 && y < 32) continue; // border ring only
                int p = bm.getPixel(x, y);
                sum += (0.2126 * Color.red(p) + 0.7152 * Color.green(p) + 0.0722 * Color.blue(p)) / 255.0 * (Color.alpha(p) / 255.0);
                n++;
            }
            bm.recycle();
            return sum / n > 0.72;
        } catch (Exception e) {
            return false;
        }
    }

    /** Invert luminance, keep hue: invert RGB, then rotate hue 180 degrees. */
    static ColorMatrix smartInvert() {
        ColorMatrix inv = new ColorMatrix(new float[]{
                -1, 0, 0, 0, 255,
                0, -1, 0, 0, 255,
                0, 0, -1, 0, 255,
                0, 0, 0, 1, 0});
        float lr = 0.213f, lg = 0.715f, lb = 0.072f;
        ColorMatrix hue = new ColorMatrix(new float[]{
                2 * lr - 1, 2 * lg, 2 * lb, 0, 0,
                2 * lr, 2 * lg - 1, 2 * lb, 0, 0,
                2 * lr, 2 * lg, 2 * lb - 1, 0, 0,
                0, 0, 0, 1, 0});
        ColorMatrix m = new ColorMatrix();
        m.setConcat(hue, inv);
        return m;
    }

    static void attachRing(View card, float r) {
        GradientDrawable ring = new GradientDrawable();
        // GradientDrawable insets the stroke by half its width; shrink the radius so the stroke's
        // outer edge matches the card's clip exactly (otherwise dark notches show in the corners)
        ring.setCornerRadius(r - dp(card.getContext(), 3) / 2f);
        ring.setColor(Color.TRANSPARENT);
        card.setForeground(ring);
        card.setFocusable(true);
        card.setClickable(true);
        card.setTag(ring);
    }

    static void setFocusRing(Context c, View card, boolean on, int color) {
        Object t = card.getTag();
        if (t instanceof GradientDrawable) {
            ((GradientDrawable) t).setStroke(on ? dp(c, 3) : 0, on ? color : Color.TRANSPARENT);
        }
    }

    static int darken(int color, float f) {
        return Color.argb(Color.alpha(color), (int) (Color.red(color) * f), (int) (Color.green(color) * f), (int) (Color.blue(color) * f));
    }

    /** Brand colour: known table, else the most vivid colour in the banner/icon, else off-white. */
    static int brand(Context c, String pkg) {
        Integer k = BRANDS.get(pkg);
        if (k != null) return k;
        Integer cached = brandCache.get(pkg);
        if (cached != null) return cached;
        int col = TEXT;
        Drawable d = banner(c, pkg);
        if (d == null) d = icon(c, pkg);
        if (d != null) {
            try {
                Bitmap bm = Bitmap.createBitmap(48, 27, Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(bm);
                d.setBounds(0, 0, 48, 27);
                d.draw(cv);
                float[] hsv = new float[3];
                float[] bucketW = new float[12];
                float[][] bucketRgb = new float[12][3];
                for (int y = 0; y < 27; y++) for (int x = 0; x < 48; x++) {
                    int p = bm.getPixel(x, y);
                    if (Color.alpha(p) < 128) continue;
                    Color.colorToHSV(p, hsv);
                    float w = hsv[1] * hsv[2];
                    if (hsv[1] < 0.35f || hsv[2] < 0.35f) continue;
                    int bkt = ((int) (hsv[0] / 30f)) % 12;
                    bucketW[bkt] += w;
                    bucketRgb[bkt][0] += Color.red(p) * w;
                    bucketRgb[bkt][1] += Color.green(p) * w;
                    bucketRgb[bkt][2] += Color.blue(p) * w;
                }
                int best = -1;
                for (int i = 0; i < 12; i++) if (bucketW[i] > 6f && (best < 0 || bucketW[i] > bucketW[best])) best = i;
                if (best >= 0) {
                    float w = bucketW[best];
                    col = Color.rgb((int) (bucketRgb[best][0] / w), (int) (bucketRgb[best][1] / w), (int) (bucketRgb[best][2] / w));
                    Color.colorToHSV(col, hsv);
                    hsv[2] = Math.max(hsv[2], 0.85f);
                    col = Color.HSVToColor(hsv);
                }
                bm.recycle();
            } catch (Exception ignored) {}
        }
        brandCache.put(pkg, col);
        return col;
    }

    static List<ResolveInfo> tvApps(Context c) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        List<ResolveInfo> out = new ArrayList<>();
        for (ResolveInfo ri : c.getPackageManager().queryIntentActivities(i, 0)) {
            if (ri.activityInfo.packageName.equals(c.getPackageName())) continue;
            if ((ri.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SUSPENDED) != 0) continue;
            out.add(ri);
        }
        return out;
    }

    static ComponentName cn(ResolveInfo ri) {
        return new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
    }

    static TextView text(Context c, CharSequence s, float sp, int color, boolean medium) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return t;
    }
}
