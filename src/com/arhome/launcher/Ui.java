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
    static final int ROW_FOCUS = 0x26FFFFFF;   // focused row in panels and menus
    /** Current accent (status highlights, active tiles, switches, checks). Refreshed by {@link #refreshAccent}. */
    static int ACCENT = 0xFF5CD3F2;

    /** Accent palette (index 0 was a "dynamic" accent, now unused: it falls back to the default). */
    static final int[] ACCENTS = {0, 0xFF5CD3F2, 0xFF7AA7FF, 0xFFB794FF, 0xFFFF86BF, 0xFFFFB454, 0xFF6EE7A8, 0xFFE8E8EC};
    static final int DEFAULT_ACCENT = 1;
    static final int ACCENT_CUSTOM = ACCENTS.length;     // index stored when the user picked their own colour
    static final int ACCENT_BG = ACCENTS.length + 1;     // index stored for "from background"

    static void refreshAccent(Context c) {
        ringStyle = Prefs.ringStyle(c);
        int i = Prefs.accent(c);
        if (i == ACCENT_CUSTOM) { ACCENT = Prefs.accentCustom(c); return; }
        if (i == ACCENT_BG) {
            int d = Prefs.bgDominant(c);
            int bm = Prefs.bgMode(c);
            if (bm == Backdrop.COLOR) {                   // a plain colour background: its own tone, made readable
                float[] hsv = new float[3];
                android.graphics.Color.colorToHSV(Prefs.bgColor(c), hsv);
                hsv[1] = Math.max(0.28f, Math.min(0.6f, hsv[1] * 1.3f));
                hsv[2] = 0.9f;
                ACCENT = android.graphics.Color.HSVToColor(hsv);
                return;
            }
            ACCENT = d != 0 && Backdrop.isPhoto(bm) ? d : ACCENTS[DEFAULT_ACCENT];
            return;
        }
        if (i <= 0 || i >= ACCENTS.length) i = DEFAULT_ACCENT;
        ACCENT = ACCENTS[i];
    }

    /** Lighten a brand colour until it reads well as text/icon colour on the dark panel. */
    static int readable(int col) {
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(col, hsv);
        if (hsv[1] < 0.15f) return 0xFFE8E8EC;          // greys/black/white brands
        hsv[1] = Math.min(hsv[1], 0.65f);
        hsv[2] = Math.max(hsv[2], 0.95f);
        return android.graphics.Color.HSVToColor(hsv);
    }

    /** The accent at a given alpha (0..255), for tinted backgrounds. */
    static int accentAlpha(int alpha) { return (ACCENT & 0x00FFFFFF) | (alpha << 24); }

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

    /** Pseudo app "Screensaver" (SaverActivity), pinnable like any app. */
    static final String SAVER = "arhome.screensaver";

    /** Pin key for a list entry: the package, or SAVER for our own screensaver entry. */
    static String key(ResolveInfo ri) {
        return ri.activityInfo.name.endsWith(".SaverActivity") ? SAVER : ri.activityInfo.packageName;
    }

    static Intent launchIntent(Context c, String pkg) {
        if (SAVER.equals(pkg)) return new Intent(c, SaverActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PackageManager pm = c.getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        if (i != null) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        return i;
    }

    /** Installed, enabled and not suspended (debloated apps are suspended). */
    static boolean usable(Context c, String pkg) {
        if (SAVER.equals(pkg)) return true;
        try {
            ApplicationInfo ai = c.getPackageManager().getApplicationInfo(pkg, 0);
            return ai.enabled && (ai.flags & ApplicationInfo.FLAG_SUSPENDED) == 0;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    static String label(Context c, String pkg) {
        if (SAVER.equals(pkg)) return c.getString(R.string.saver_app);
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return pkg;
        }
    }

    static Drawable banner(Context c, String pkg) {
        if (SAVER.equals(pkg)) return null;   // drawn as icon + name on the accent gradient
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
        if (SAVER.equals(pkg)) {
            int s = dp(c, 64);
            IconView v = new IconView(c, IconView.IMAGE);
            v.setColor(TEXT);
            v.measure(View.MeasureSpec.makeMeasureSpec(s, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(s, View.MeasureSpec.EXACTLY));
            v.layout(0, 0, s, s);
            Bitmap bm = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            v.draw(new Canvas(bm));
            return new android.graphics.drawable.BitmapDrawable(c.getResources(), bm);
        }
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

    /** Soft brand-coloured halo, even on all four sides (unlike an elevation shadow, which is lit from above). */
    static Bitmap glowBitmap(Context c, int w, int h, float r, int margin, int color) {
        Bitmap b = Bitmap.createBitmap(w + 2 * margin, h + 2 * margin, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setMaskFilter(new BlurMaskFilter(margin * 0.55f, BlurMaskFilter.Blur.NORMAL));
        float in = margin * 0.25f;   // halo starts a little inside the card edge
        cv.drawRoundRect(new RectF(margin + in, margin + in, margin + w - in, margin + h - in), r, r, p);
        return b;
    }

    /** Round badge: off-white disc, dark outline (so it reads on white banners too) and a check or a number. */
    static Drawable badge(final Context c, final String number) {
        return new Drawable() {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override public void draw(Canvas cv) {
                android.graphics.Rect b = getBounds();
                float cx = b.exactCenterX(), cy = b.exactCenterY(), rad = Math.min(b.width(), b.height()) / 2f;
                float u = rad / 12f;
                // flat: accent disc + dark glyph
                p.setStyle(Paint.Style.FILL);
                p.setColor(ACCENT);
                cv.drawCircle(cx, cy, rad, p);
                p.setColor(0xFF0B0B10);
                if (number == null) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(2.1f * u);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setStrokeJoin(Paint.Join.ROUND);
                    Path path = new Path();
                    path.moveTo(cx - 4.4f * u, cy + 0.2f * u); path.lineTo(cx - 1.3f * u, cy + 3.3f * u); path.lineTo(cx + 4.6f * u, cy - 3.2f * u);
                    cv.drawPath(path, p);
                } else {
                    p.setTextAlign(Paint.Align.CENTER);
                    p.setTextSize(11 * u);
                    p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    Paint.FontMetrics fm = p.getFontMetrics();
                    cv.drawText(number, cx, cy - (fm.ascent + fm.descent) / 2, p);
                }
            }
            @Override public void setAlpha(int a) {}
            @Override public void setColorFilter(ColorFilter f) {}
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    /** Focus border style (see {@link FocusRing}); loaded from Prefs. */
    static int ringStyle = 0;

    static void attachRing(View card, float r) {
        FocusRing ring = new FocusRing(card.getContext(), r);
        card.setForeground(ring);
        card.setFocusable(true);
        card.setClickable(true);
        card.setTag(ring);
    }

    static void setFocusRing(Context c, View card, boolean on, int color) {
        Object t = card.getTag();
        if (t instanceof FocusRing) ((FocusRing) t).set(on, color);
    }

    static int darken(int color, float f) {
        return Color.argb(Color.alpha(color), (int) (Color.red(color) * f), (int) (Color.green(color) * f), (int) (Color.blue(color) * f));
    }

    /** Brand colour: known table, else the most vivid colour in the banner/icon, else off-white. */
    static int brand(Context c, String pkg) {
        if (SAVER.equals(pkg)) return ACCENT;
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

    /** Every launchable app (TV and phone-style), one entry per package, TV entry preferred. */
    static List<ResolveInfo> tvApps(Context c) {
        PackageManager pm = c.getPackageManager();
        java.util.LinkedHashMap<String, ResolveInfo> byPkg = new java.util.LinkedHashMap<>();
        String[] cats = {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER};
        for (String cat : cats) {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(cat);
            for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(c.getPackageName()) || byPkg.containsKey(pkg)) continue;
                ApplicationInfo ai = ri.activityInfo.applicationInfo;
                if (!ai.enabled || (ai.flags & ApplicationInfo.FLAG_SUSPENDED) != 0) continue;
                byPkg.put(pkg, ri);
            }
        }
        ResolveInfo saver = pm.resolveActivity(new Intent().setClassName(c, SaverActivity.class.getName()), 0);
        if (saver != null) byPkg.put(SAVER, saver);
        List<ResolveInfo> out = new ArrayList<>(byPkg.values());
        final java.text.Collator col = java.text.Collator.getInstance();
        final PackageManager fpm = pm;
        java.util.Collections.sort(out, new java.util.Comparator<ResolveInfo>() {
            @Override public int compare(ResolveInfo a, ResolveInfo b) {
                return col.compare(String.valueOf(a.loadLabel(fpm)), String.valueOf(b.loadLabel(fpm)));
            }
        });
        return out;
    }

    private static String stockHome;

    /** The device's own launcher (Google TV, Android TV, Fire TV...): the highest-priority HOME that isn't us or a setup/fallback screen. */
    static String stockHome(Context c) {
        if (stockHome != null) return stockHome;
        List<ResolveInfo> homes = c.getPackageManager().queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0);
        ResolveInfo best = null;
        for (ResolveInfo ri : homes) {
            String p = ri.activityInfo.packageName, n = ri.activityInfo.name;
            if (p.equals(c.getPackageName()) || p.contains("setup") || n.contains("FallbackHome") || n.contains("Recovery")) continue;
            if (best == null || ri.priority > best.priority) best = ri;
        }
        stockHome = best == null ? "" : best.activityInfo.packageName;
        return stockHome;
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
