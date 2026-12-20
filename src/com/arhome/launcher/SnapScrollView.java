package com.arhome.launcher;

import android.content.Context;
import android.graphics.Rect;
import android.view.FocusFinder;
import android.view.View;
import android.widget.ScrollView;

/**
 * D-pad friendly ScrollView: keeps a margin around the focused item, goes all the way to an end
 * when only a little is left (so reaching the last row never needs a second, tiny shift), and
 * never scrolls on its own when there is nothing more to focus in that direction.
 */
class SnapScrollView extends ScrollView {
    private final int margin, snap;

    SnapScrollView(Context c, int marginDp, int snapDp) {
        super(c);
        margin = Ui.dp(c, marginDp);
        snap = Ui.dp(c, snapDp);
    }

    @Override protected int computeScrollDeltaToGetChildRectOnScreen(Rect r) {
        if (getChildCount() == 0) return 0;
        Rect e = new Rect(r);
        e.top = Math.max(0, e.top - margin);
        e.bottom = Math.min(getChildAt(0).getHeight(), e.bottom + margin);
        int delta = super.computeScrollDeltaToGetChildRectOnScreen(e);
        int y = getScrollY() + delta, max = Math.max(0, getChildAt(0).getHeight() - getHeight());
        if (delta > 0 && max - y < snap) delta = max - getScrollY();
        if (delta < 0 && y < snap) delta = -getScrollY();
        return delta;
    }

    @Override public boolean arrowScroll(int direction) {
        View cur = findFocus();
        if (cur != null && FocusFinder.getInstance().findNextFocus(this, cur, direction) == null) return true;
        return super.arrowScroll(direction);
    }
}
