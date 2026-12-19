package io.freemytv.phone;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/**
 * A slim bar that fills as bytes come, with a soft sheen sliding along it while it waits for the first ones: one View,
 * drawn by hand, so a low-end phone has no animator, no library and no extra layout to measure. It stops asking for
 * frames when it is hidden or finished, so nothing runs while the person reads the screen.
 */
final class Progress extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG),
            sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private int percent = -1;   // -1: no total yet, the sheen slides
    private long started = SystemClock.uptimeMillis();

    Progress(Context c) {
        super(c);
        track.setColor(Ui.CARD_2);
        fill.setColor(Ui.ACCENT);
        sheen.setColor(0x33FFFFFF);
    }

    /** 0 to 100 when the total is known, -1 for a download that hasn't said how big it is. */
    void setPercent(int percent) {
        if (this.percent == percent) return;
        boolean first = this.percent < 0 && percent >= 0;
        this.percent = percent;
        if (first) started = SystemClock.uptimeMillis();
        invalidate();
    }

    int percent() {
        return percent;
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas c) {
        float h = getHeight(), r = h / 2f;
        box.set(0, 0, getWidth(), h);
        c.drawRoundRect(box, r, r, track);
        boolean moving;
        if (percent >= 0) {
            float size = Math.max(h, getWidth() * Math.min(100, percent) / 100f);
            box.right = size;
            c.drawRoundRect(box, r, r, fill);
            moving = percent < 100;
            if (moving) {   // a soft head at the end of the fill: still coming, not stopped
                sheen.setAlpha(130);
                c.drawCircle(box.right - r, r, r, sheen);
                sheen.setAlpha(0x33);
            }
        } else {
            // The size isn't known yet: a sheen slides across the track, so the bar is never a stuck empty line.
            float phase = ((SystemClock.uptimeMillis() - started) % 1400) / 1400f;
            moving = true;
            float w = getWidth() * 0.28f, x = (getWidth() + w) * phase - w;
            box.set(Math.max(0, x), 0, Math.min(getWidth(), x + w), h);
            c.drawRoundRect(box, r, r, sheen);
        }
        if (moving && isShown()) postInvalidateOnAnimation();
    }
}
