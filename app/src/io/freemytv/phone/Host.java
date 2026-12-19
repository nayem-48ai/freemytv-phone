package io.freemytv.phone;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

/**
 * A linear container that takes a view back before it takes it in. Android throws "The specified child already has a
 * parent" if the same view is added somewhere twice, which is easy to do when a page rebuilds itself; this makes the
 * rebuild always safe. Every container in the app is one of these.
 */
class Host extends LinearLayout {
    Host(Context c) {
        super(c);
    }

    Host(Context c, AttributeSet a) {
        super(c, a);
    }

    @Override public void addView(View child, int index, ViewGroup.LayoutParams params) {
        detach(child);
        super.addView(child, index, params);
    }

    /** Takes a view away from whatever holds it now; a view with no parent is left alone. */
    static void detach(View v) {
        if (v == null) return;
        ViewGroup parent = v.getParent() instanceof ViewGroup ? (ViewGroup) v.getParent() : null;
        if (parent != null) parent.removeView(v);
    }
}
