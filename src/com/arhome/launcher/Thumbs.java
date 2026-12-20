package com.arhome.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Tiny image loader for programme artwork (content://, android.resource:// or http(s)://). */
final class Thumbs {
    private static final ExecutorService io = Executors.newFixedThreadPool(3);
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    /** Ring colour picked from each artwork (see {@link #dominant}). */
    private static final java.util.Map<String, Integer> colors = new java.util.concurrent.ConcurrentHashMap<>();

    private Thumbs() {}

    /** Colour for the focus ring of this artwork, or 0 if not known (yet). */
    static int color(String uri) {
        Integer c = uri == null ? null : colors.get(uri);
        return c == null ? 0 : c;
    }

    /**
     * The artwork's most vivid colour: hue histogram weighted by saturation × brightness, then the
     * average of the winning hue, lightened so it reads as a ring on the dark background.
     * Grey/black/white artwork gives white.
     */
    static int dominant(Bitmap b) {
        Bitmap sm = Bitmap.createScaledBitmap(b, 32, 32, true);
        float[] w = new float[12], r = new float[12], g = new float[12], bl = new float[12];
        float[] hsv = new float[3];
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            int p = sm.getPixel(x, y);
            android.graphics.Color.colorToHSV(p, hsv);
            float wt = hsv[1] * hsv[2];
            if (hsv[1] < 0.25f || hsv[2] < 0.25f) continue;
            int bin = (int) (hsv[0] / 30f) % 12;
            w[bin] += wt;
            r[bin] += wt * ((p >> 16) & 255); g[bin] += wt * ((p >> 8) & 255); bl[bin] += wt * (p & 255);
        }
        if (sm != b) sm.recycle();
        int best = 0;
        for (int i = 1; i < 12; i++) if (w[i] > w[best]) best = i;
        if (w[best] < 32 * 32 * 0.04f) return Ui.TEXT;              // mostly grey: keep white
        int col = 0xFF000000 | (Math.round(r[best] / w[best]) << 16) | (Math.round(g[best] / w[best]) << 8) | Math.round(bl[best] / w[best]);
        android.graphics.Color.colorToHSV(col, hsv);
        hsv[1] = Math.min(Math.max(hsv[1], 0.45f), 0.75f);
        hsv[2] = Math.max(hsv[2], 0.95f);
        return android.graphics.Color.HSVToColor(hsv);
    }

    /**
     * Accent for "from background", like Material You: the hue that covers most of the picture (by area,
     * muted tones included), brightened to read on the dark UI. 0 only when the picture has no colour.
     */
    static int accentOf(Bitmap b) {
        Bitmap sm = Bitmap.createScaledBitmap(b, 48, 27, true);
        float[] w = new float[24], sx = new float[24], sy = new float[24], ss = new float[24];
        float[] hsv = new float[3];
        float total = 0;
        for (int y = 0; y < sm.getHeight(); y++) for (int x = 0; x < sm.getWidth(); x++) {
            android.graphics.Color.colorToHSV(sm.getPixel(x, y), hsv);
            if (hsv[1] < 0.08f || hsv[2] < 0.12f) continue;
            float wt = 1f;   // area decides: the main colour, not the most striking one
            int bin = (int) (hsv[0] / 15f) % 24;
            double a = Math.toRadians(hsv[0]);
            w[bin] += wt; sx[bin] += wt * (float) Math.cos(a); sy[bin] += wt * (float) Math.sin(a); ss[bin] += wt * hsv[1];
            total += wt;
        }
        if (sm != b) sm.recycle();
        if (total < 20) return 0;
        // neighbouring bins together, so a hue split across a bin edge still wins
        int best = 0; float bestW = -1;
        for (int i = 0; i < 24; i++) {
            float v = w[i] + 0.5f * (w[(i + 23) % 24] + w[(i + 1) % 24]);
            if (v > bestW) { bestW = v; best = i; }
        }
        float cx = 0, cy = 0, sat = 0, n = 0;
        for (int k = -1; k <= 1; k++) { int i = (best + k + 24) % 24; cx += sx[i]; cy += sy[i]; sat += ss[i]; n += w[i]; }
        float hue = (float) Math.toDegrees(Math.atan2(cy, cx));
        if (hue < 0) hue += 360;
        // keep the picture's own character (muted stays muted) but readable on dark UI
        float s2 = Math.min(0.6f, Math.max(0.28f, (sat / Math.max(1f, n)) * 1.3f));
        return android.graphics.Color.HSVToColor(new float[]{hue, s2, 0.9f});
    }

    /** Loads {@code uri} into {@code iv}, downsampled to about {@code widthPx}. */
    static void load(final Context c, final String uri, final ImageView iv, final int widthPx) {
        load(c, uri, iv, widthPx, null);
    }

    /** {@code done} runs on the main thread once the image (and its colour) is set. */
    static void load(final Context c, final String uri, final ImageView iv, final int widthPx, final Runnable done) {
        iv.setTag(R.id.key, uri);
        Bitmap hit = cache.get(uri);
        if (hit != null) { iv.setImageBitmap(hit); if (done != null) done.run(); return; }
        final Context app = c.getApplicationContext();
        io.execute(new Runnable() {
            @Override public void run() {
                final Bitmap b = decode(app, uri, widthPx);
                if (b == null) return;
                cache.put(uri, b);
                if (!colors.containsKey(uri)) colors.put(uri, dominant(b));
                main.post(new Runnable() {
                    @Override public void run() {
                        if (!uri.equals(iv.getTag(R.id.key))) return;
                        iv.setImageBitmap(b);
                        if (done != null) done.run();
                    }
                });
            }
        });
    }

    /** Artwork is kept on disk too, so it shows at once after a restart; old files are pruned. */
    private static java.io.File diskFile(Context c, String uri) {
        java.io.File dir = new java.io.File(c.getCacheDir(), "thumbs");
        if (!dir.isDirectory()) dir.mkdirs();
        return new java.io.File(dir, Integer.toHexString(uri.hashCode()) + "_" + uri.length());
    }

    private static void prune(Context c) {
        java.io.File[] fs = new java.io.File(c.getCacheDir(), "thumbs").listFiles();
        if (fs == null || fs.length < 300) return;
        java.util.Arrays.sort(fs, new java.util.Comparator<java.io.File>() {
            @Override public int compare(java.io.File a, java.io.File b) { return Long.compare(a.lastModified(), b.lastModified()); }
        });
        for (int i = 0; i < fs.length - 200; i++) fs[i].delete();
    }

    private static Bitmap decode(Context c, String uri, int widthPx) {
        try {
            java.io.File f = diskFile(c, uri);
            byte[] data = null;
            if (f.isFile() && System.currentTimeMillis() - f.lastModified() < 7L * 24 * 3600_000) {
                data = java.nio.file.Files.readAllBytes(f.toPath());
            }
            if (data == null) {
                data = read(c, uri);
                if (data != null) {
                    try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { o.write(data); }
                    prune(c);
                }
            }
            if (data == null) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            int sample = 1;
            while (o.outWidth / (sample * 2) >= widthPx) sample *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = sample;
            return BitmapFactory.decodeByteArray(data, 0, data.length, d);
        } catch (Throwable t) {
            return null;
        }
    }

    private static byte[] read(Context c, String uri) throws Exception {
        InputStream in;
        if (uri.startsWith("http://") || uri.startsWith("https://")) {
            HttpURLConnection h = (HttpURLConnection) new URL(uri).openConnection();
            h.setConnectTimeout(4000);
            h.setReadTimeout(6000);
            in = h.getInputStream();
        } else {
            in = c.getContentResolver().openInputStream(Uri.parse(uri));
        }
        if (in == null) return null;
        try {
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
            return b.toByteArray();
        } finally {
            in.close();
        }
    }
}
