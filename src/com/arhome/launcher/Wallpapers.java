package com.arhome.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Background pictures: daily landscape (Bing), daily painting (Art Institute of Chicago), or a device photo. */
final class Wallpapers {
    private Wallpapers() {}

    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean busy;
    private static Runnable pending;
    /** Called on the main thread whenever a new picture has been saved (the quick panel shows its caption). */
    static Runnable onSaved;

    static boolean stale(Context c, int mode) {
        return !file(c, mode).exists() || Prefs.wallDay(c, mode) != today() || Prefs.wallGot(c, mode) != Prefs.wallPick(c, mode);
    }

    static File file(Context c, int mode) { return new File(c.getFilesDir(), "bg_" + mode + ".jpg"); }

    /** Keeps the current daily picture as the fixed "pinned" background (it no longer changes with the day). */
    static boolean pin(Context c, int mode) {
        try {
            File src = file(c, mode);
            if (!src.exists()) return false;
            try (java.io.FileInputStream in = new java.io.FileInputStream(src);
                 FileOutputStream out = new FileOutputStream(file(c, Backdrop.PINNED))) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            Prefs.setWallCaption(c, Backdrop.PINNED, Prefs.wallCaption(c, mode));
            return true;
        } catch (Exception e) { return false; }
    }

    static long today() {
        long now = System.currentTimeMillis();
        return (now + TimeZone.getDefault().getOffset(now)) / 86_400_000L;
    }

    /** Downloads today's picture for DAILY / ART when missing or stale; {@code done} runs on the main thread. */
    static void refresh(final Context ctx, final int mode, final Runnable done) {
        if (mode != Backdrop.DAILY && mode != Backdrop.ART) return;
        final Context c = ctx.getApplicationContext();
        if (!stale(c, mode)) return;
        if (busy) { pending = done; return; }      // fetched again with the latest pick when this one ends
        busy = true;
        final int pick = Prefs.wallPick(c, mode);
        IO.execute(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                try {
                    String[] got = mode == Backdrop.DAILY ? bing(pick) : art(pick);
                    byte[] data = get(got[0], mode == Backdrop.ART);
                    File tmp = new File(c.getFilesDir(), "bg_tmp.jpg");
                    try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(data); }
                    ok = tmp.renameTo(file(c, mode));
                    if (ok) Prefs.setWall(c, mode, today(), pick, Integer.parseInt(got[2]), got[1]);
                } catch (Exception e) {
                    android.util.Log.w("ARHome", "wallpaper " + mode + ": " + e);
                }
                final boolean saved = ok;
                MAIN.post(new Runnable() {
                    @Override public void run() {
                        busy = false;
                        Runnable next = pending != null ? pending : done;
                        pending = null;
                        if (saved && onSaved != null) onSaved.run();
                        if (saved && done != null) done.run();
                        if (saved && stale(c, mode)) refresh(c, mode, next);   // picked another one meanwhile
                    }
                });
            }
        });
    }

    /** {url, caption} of Bing's picture of the day, in the device's language. */
    private static String[] bing(int pick) throws Exception {
        // Bing keeps the last 8 pictures: idx 0 is today's, 7 the oldest
        String mkt = Locale.getDefault().toLanguageTag();
        JSONObject img = new JSONObject(new String(get("https://www.bing.com/HPImageArchive.aspx?format=js&idx=" + (pick % 8) + "&n=1&mkt=" + mkt, false), "UTF-8"))
                .getJSONArray("images").getJSONObject(0);
        return new String[]{"https://www.bing.com" + img.getString("urlbase") + "_1920x1080.jpg", img.optString("copyright", "Bing"), "8"};
    }

    /** {url, caption} of a landscape-format public-domain painting, a different one each day. */
    private static String[] art(int pick) throws Exception {
        long day = today();
        // public-domain landscape paintings with some colour (about 70 in landscape format)
        String q = "https://api.artic.edu/api/v1/artworks/search?"
                + "query%5Bbool%5D%5Bmust%5D%5B0%5D%5Bterm%5D%5Bis_public_domain%5D=true"
                + "&query%5Bbool%5D%5Bmust%5D%5B1%5D%5Bterm%5D%5Bclassification_title.keyword%5D=painting"
                + "&query%5Bbool%5D%5Bmust%5D%5B2%5D%5Bterm%5D%5Bsubject_titles.keyword%5D=landscapes"
                + "&query%5Bbool%5D%5Bmust%5D%5B3%5D%5Brange%5D%5Bcolor.s%5D%5Bgte%5D=8"
                + "&fields=id,title,artist_title,image_id,thumbnail&limit=100";
        JSONArray data = new JSONObject(new String(get(q, true), "UTF-8")).getJSONArray("data");
        List<JSONObject> wide = new ArrayList<>();
        for (int i = 0; i < data.length(); i++) {
            JSONObject a = data.getJSONObject(i);
            JSONObject th = a.optJSONObject("thumbnail");
            if (a.isNull("image_id") || th == null) continue;
            if (th.optInt("width") > th.optInt("height") * 1.2) wide.add(a);
        }
        if (wide.isEmpty()) throw new Exception("no art");
        JSONObject a = wide.get((int) ((day + pick) % wide.size()));
        String who = a.isNull("artist_title") ? "" : " · " + a.getString("artist_title");
        return new String[]{"https://www.artic.edu/iiif/2/" + a.getString("image_id") + "/full/1686,/0/default.jpg", a.optString("title") + who, String.valueOf(wide.size())};
    }

    static byte[] get(String url, boolean aic) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(8000);
        h.setReadTimeout(15000);
        h.setRequestProperty("User-Agent", "ARHome");
        if (aic) h.setRequestProperty("AIC-User-Agent", "ARHome (launcher)");
        try (InputStream in = h.getInputStream()) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            return o.toByteArray();
        } finally { h.disconnect(); }
    }

    /** Copies a device photo into app storage, scaled to the screen, so no storage permission is needed later. */
    static boolean importPhoto(Context c, Uri uri) {
        try {
            int maxSide = 1920;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
            int s = 1;
            while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = s;
            Bitmap b;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) { b = BitmapFactory.decodeStream(in, null, d); }
            if (b == null) return false;
            float k = Math.min(1f, maxSide / (float) Math.max(b.getWidth(), b.getHeight()));
            if (k < 1f) b = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true);
            try (FileOutputStream out = new FileOutputStream(file(c, Backdrop.PHOTO))) { b.compress(Bitmap.CompressFormat.JPEG, 90, out); }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static Bitmap load(Context c, int mode, int w, int h) {
        File f = file(c, mode);
        if (!f.exists()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        int s = 1;
        while (o.outWidth / (s * 2) >= w && o.outHeight / (s * 2) >= h) s *= 2;
        BitmapFactory.Options d = new BitmapFactory.Options();
        d.inSampleSize = s;
        return BitmapFactory.decodeFile(f.getPath(), d);
    }
}
