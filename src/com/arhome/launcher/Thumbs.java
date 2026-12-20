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

    private Thumbs() {}

    /** Loads {@code uri} into {@code iv}, downsampled to about {@code widthPx}. */
    static void load(final Context c, final String uri, final ImageView iv, final int widthPx) {
        iv.setTag(R.id.key, uri);
        Bitmap hit = cache.get(uri);
        if (hit != null) { iv.setImageBitmap(hit); return; }
        final Context app = c.getApplicationContext();
        io.execute(new Runnable() {
            @Override public void run() {
                final Bitmap b = decode(app, uri, widthPx);
                if (b == null) return;
                cache.put(uri, b);
                main.post(new Runnable() {
                    @Override public void run() {
                        if (uri.equals(iv.getTag(R.id.key))) iv.setImageBitmap(b);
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
