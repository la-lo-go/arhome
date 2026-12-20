package com.arhome.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Pick a photo stored on the device as the Home background (Google TV has no system photo picker). */
public class PhotosActivity extends Activity {
    private static final int PER_ROW = 4, MAX = 240;
    private LinearLayout col;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));
        ScrollView sv = new SnapScrollView(this, 48, 160);
        sv.setClipChildren(false);
        sv.setVerticalScrollBarEnabled(false);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        int side = Ui.dp(this, 64);
        col.setPadding(side, Ui.dp(this, 40), side, Ui.dp(this, 48));
        sv.addView(col);
        setContentView(sv);
        col.addView(Ui.text(this, getString(R.string.photos_title), 26, Ui.TEXT, true));
        TextView h = Ui.text(this, getString(R.string.photos_hint), 14, Ui.TEXT_DIM, false);
        h.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 28));
        col.addView(h);
        if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) build();
        else requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 1);
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) build();
        else message(getString(R.string.photos_denied));
    }

    private void message(String s) {
        TextView t = Ui.text(this, s, 17, Ui.TEXT_DIM, false);
        t.setPadding(0, Ui.dp(this, 40), 0, 0);
        t.setLineSpacing(0, 1.2f);
        col.addView(t);
    }

    private void build() {
        List<Uri> uris = new ArrayList<>();
        Uri base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        try (Cursor cur = getContentResolver().query(base, new String[]{MediaStore.Images.Media._ID}, null, null,
                MediaStore.Images.Media.DATE_MODIFIED + " DESC")) {
            while (cur != null && cur.moveToNext() && uris.size() < MAX) uris.add(ContentUris.withAppendedId(base, cur.getLong(0)));
        } catch (Exception ignored) {}
        if (uris.isEmpty()) { message(getString(R.string.photos_empty)); return; }

        int avail = getResources().getDisplayMetrics().widthPixels - 2 * Ui.dp(this, 64);
        int gap = Ui.dp(this, 24);
        int w = (avail - (PER_ROW - 1) * gap) / PER_ROW, hgt = w * 9 / 16;
        LinearLayout row = null;
        View first = null;
        for (int i = 0; i < uris.size(); i++) {
            if (i % PER_ROW == 0) {
                row = new LinearLayout(this);
                row.setClipChildren(false);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
                rl.bottomMargin = gap;
                col.addView(row, rl);
            }
            final Uri u = uris.get(i);
            final FrameLayout card = new FrameLayout(this);
            card.setBackground(Ui.round(0xFF17171E, Ui.dp(this, 14)));
            card.setClipToOutline(true);
            final ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            Ui.attachRing(card, Ui.dp(this, 14));
            card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean f) {
                    v.animate().scaleX(f ? 1.08f : 1f).scaleY(f ? 1.08f : 1f).setDuration(160).setInterpolator(new DecelerateInterpolator()).start();
                    v.setTranslationZ(f ? 1 : 0);
                    Ui.setFocusRing(PhotosActivity.this, v, f, Ui.TEXT);
                }
            });
            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { choose(u); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, hgt);
            if (i % PER_ROW != 0) lp.leftMargin = gap;
            row.addView(card, lp);
            if (first == null) first = card;
            final int tw = w;
            Wallpapers.IO.execute(new Runnable() {
                @Override public void run() {
                    final Bitmap bm = thumb(u, tw);
                    if (bm != null) iv.post(new Runnable() { @Override public void run() { iv.setImageBitmap(bm); } });
                }
            });
        }
        if (first != null) first.requestFocus();
    }

    private Bitmap thumb(Uri u, int w) {
        try {
            if (Build.VERSION.SDK_INT >= 29) return getContentResolver().loadThumbnail(u, new Size(w, w * 9 / 16), null);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 4;
            try (InputStream in = getContentResolver().openInputStream(u)) { return BitmapFactory.decodeStream(in, null, o); }
        } catch (Exception e) { return null; }
    }

    private void choose(final Uri u) {
        Toast.makeText(this, R.string.photos_saving, Toast.LENGTH_SHORT).show();
        Wallpapers.IO.execute(new Runnable() {
            @Override public void run() {
                final boolean ok = Wallpapers.importPhoto(PhotosActivity.this, u);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (ok) { Prefs.setBgMode(PhotosActivity.this, Backdrop.PHOTO); finish(); }
                        else Toast.makeText(PhotosActivity.this, R.string.photos_error, Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }
}
