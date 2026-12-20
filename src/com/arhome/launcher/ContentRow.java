package com.arhome.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * A row of artwork cards for one app: its "Watch next" entries first, then its channel programmes.
 * Shown above the app row on Home; DOWN or BACK closes it, OK opens the programme in the app.
 */
class ContentRow extends LinearLayout {
    interface Host { void onClosed(); }

    private static final int MAX = 16;
    private final Host host;
    private final TextView label;
    private final LinearLayout row;
    private final HorizontalScrollView sv;
    private View first;

    ContentRow(Context c, Host h) {
        super(c);
        host = h;
        setOrientation(VERTICAL);
        setClipChildren(false);
        setClipToPadding(false);
        int side = Ui.dp(c, 56);
        label = Ui.text(c, "", 12, 0xFF7E8494, true);
        label.setLetterSpacing(0.08f);
        label.setPadding(side, 0, side, Ui.dp(c, 10));
        addView(label, new LayoutParams(-1, -2));
        sv = new HorizontalScrollView(c);
        sv.setHorizontalScrollBarEnabled(false);
        sv.setClipChildren(false);
        sv.setClipToPadding(false);
        sv.setHorizontalFadingEdgeEnabled(true);
        sv.setFadingEdgeLength(Ui.dp(c, 40));
        sv.setOverScrollMode(OVER_SCROLL_NEVER);
        row = new LinearLayout(c);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        row.setPadding(side, Ui.dp(c, 8), side, Ui.dp(c, 8));
        sv.addView(row);
        addView(sv, new LayoutParams(-1, -2));
    }

    /** @return false if the app has nothing to show. */
    boolean show(String pkg) {
        clear();
        Context c = getContext();
        List<TvContent.Section> secs = TvContent.forPackage(c, pkg);
        List<TvContent.Entry> items = new ArrayList<>();
        String title = null;
        for (TvContent.Section s : secs) {
            if (title == null) title = s.name == null ? c.getString(R.string.continue_watching) : s.name;
            for (TvContent.Entry e : s.entries) if (items.size() < MAX) items.add(e);
        }
        if (items.isEmpty()) return false;
        label.setText((title + "  ·  " + Ui.label(c, pkg)).toUpperCase());
        int h = Ui.dp(c, 104), gap = Ui.dp(c, 16);
        for (int i = 0; i < items.size(); i++) {
            View v = card(items.get(i), h);
            LayoutParams lp = new LayoutParams(-2, -2);
            if (i > 0) lp.leftMargin = gap;
            row.addView(v, lp);
            if (first == null) first = v.findViewWithTag("card");
        }
        return true;
    }

    void focusFirst() { if (first != null) first.requestFocus(); }

    void clear() {
        row.removeAllViews();
        first = null;
        sv.scrollTo(0, 0);
    }

    private View card(final TvContent.Entry e, int h) {
        final Context c = getContext();
        final int w = e.portrait ? Math.round(h * 2f / 3f) : Math.round(h * 16f / 9f);
        LinearLayout cell = new LinearLayout(c);
        cell.setOrientation(VERTICAL);
        cell.setClipChildren(false);

        final FrameLayout card = new FrameLayout(c);
        card.setTag("card");
        card.setFocusable(true);
        card.setClickable(true);
        card.setContentDescription(e.title);
        card.setBackground(Ui.round(0x1FFFFFFF, Ui.dp(c, 12)));
        card.setClipToOutline(true);
        // title on the placeholder until (or if) the artwork arrives
        TextView ph = Ui.text(c, e.title, 13, Ui.TEXT_DIM, true);
        ph.setGravity(Gravity.CENTER);
        ph.setPadding(Ui.dp(c, 10), 0, Ui.dp(c, 10), 0);
        ph.setMaxLines(3);
        ph.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(ph, new FrameLayout.LayoutParams(-1, -1));
        if (e.image != null) {
            ImageView iv = new ImageView(c);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            Thumbs.load(c, e.image, iv, w);
        }
        if (e.positionMs > 0 && e.durationMs > 0) {
            Progress p = new Progress(c, Math.min(1f, e.positionMs / (float) e.durationMs));
            card.addView(p, new FrameLayout.LayoutParams(-1, Ui.dp(c, 4), Gravity.BOTTOM));
        }
        cell.addView(card, new LayoutParams(w, h));

        final TextView t = Ui.text(c, e.title, 13, Ui.TEXT_DIM, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(Ui.dp(c, 2), Ui.dp(c, 8), 0, 0);
        cell.addView(t, new LayoutParams(w, -2));
        if (e.subtitle != null) {                       // e.g. "T2 · E1 · Déjà Vu"
            TextView st = Ui.text(c, e.subtitle, 11.5f, Ui.TEXT_DIM, false);
            st.setSingleLine(true);
            st.setEllipsize(TextUtils.TruncateAt.END);
            st.setPadding(Ui.dp(c, 2), Ui.dp(c, 2), 0, 0);
            cell.addView(st, new LayoutParams(w, -2));
        }

        card.setOnFocusChangeListener(new OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean f) {
                if (f) {
                    android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
                    // the stroke is drawn inset by half its width: shrink the radius by the same amount so
                    // the ring follows the clipped corner exactly (otherwise artwork peeks out at the corners)
                    ring.setCornerRadius(Ui.dp(c, 12) - Ui.dp(c, 3) / 2f);
                    ring.setStroke(Ui.dp(c, 3), Ui.TEXT);
                    card.setForeground(ring);
                } else {
                    card.setForeground(null);
                }
                card.animate().scaleX(f ? 1.06f : 1f).scaleY(f ? 1.06f : 1f).setDuration(150)
                        .setInterpolator(new DecelerateInterpolator()).start();
                t.setTextColor(f ? Ui.TEXT : Ui.TEXT_DIM);
                if (f) {
                    View cellv = (View) card.getParent();
                    int target = cellv.getLeft() + cellv.getWidth() / 2 - sv.getWidth() / 2;
                    sv.smoothScrollTo(Math.max(0, target), 0);
                }
            }
        });
        card.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { TvContent.open(c, e); }
        });
        card.setOnKeyListener(new OnKeyListener() {
            @Override public boolean onKey(View v, int code, KeyEvent ev) {
                if (ev.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (code == KeyEvent.KEYCODE_DPAD_DOWN) { host.onClosed(); return true; }
                return code == KeyEvent.KEYCODE_DPAD_UP;        // stay in the row
            }
        });
        return cell;
    }

    /** Thin progress line along the bottom of the artwork. */
    static class Progress extends View {
        private final float f;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Progress(Context c, float f) { super(c); this.f = f; }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            p.setColor(0x66000000);
            c.drawRect(0, 0, w, h, p);
            p.setColor(Ui.ACCENT);
            r.set(0, 0, w * f, h);
            c.drawRect(r, p);
        }
    }
}
