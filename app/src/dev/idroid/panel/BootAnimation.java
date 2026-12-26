// SPDX-License-Identifier: GPL-3.0-or-later

package dev.idroid.panel;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/** Independent fork boot mark: two orbiting paths and a bright central node. */
final class BootAnimation {
    static final float INTRO = 1.6f;
    static final float WIDTH = 232, TOP = -116, BOTTOM = 116;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF orbit = new RectF(-87, -47, 87, 47);

    void draw(Canvas c, float cx, float cy, float unit, float t) {
        c.save();
        c.translate(cx, cy);
        c.scale(unit, unit);
        float f = Math.min(1, Math.max(0, t / INTRO));
        int alpha = Math.round(255 * Math.min(1, f * 3));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(11);
        paint.setColor(0xff4fd9c6);
        paint.setAlpha(alpha);
        c.save();
        c.rotate(-36);
        c.drawArc(orbit, 20, 300 * f, false, paint);
        c.restore();
        paint.setColor(0xff81a7ff);
        paint.setAlpha(alpha);
        c.save();
        c.rotate(36);
        c.drawArc(orbit, 200, 300 * f, false, paint);
        c.restore();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xfff1f6ff);
        paint.setAlpha(alpha);
        c.drawCircle(0, 0, 13 * f, paint);
        c.restore();
    }
}
