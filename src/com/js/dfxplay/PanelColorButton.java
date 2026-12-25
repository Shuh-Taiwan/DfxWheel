package com.js.dfxplay;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * Small colour-wheel button (portrait panel / landscape cassette,
 * lower left): twelve wedge segments in hue order separated by
 * white lines, drawn programmatically -- no image assets.
 * Tapping it opens the HSV colour picker (handled by the
 * caller's click listener).
 */
public class PanelColorButton extends View {
    /**
     * Preset colours of the pre-1.1.1 cycling button, kept only so
     * a saved cycle index can migrate to that colour value.
     */
    public static final int[] LEGACY_SEGMENTS = {
            0xFFF5F5F7, // white
            0xFF17181B, // black
            0xFFC7C9CE, // silver
            0xFFC1272D, // red
            0xFF2456A6, // blue
            0xFFE8A0B4, // pink
    };

    /** Twelve hues clockwise from the top, like a colour wheel. */
    private static final int[] SEGMENTS = {
            0xFFE31B23, // red (top)
            0xFFB51E8A, // magenta
            0xFF6C2EB9, // purple
            0xFF3D348B, // indigo
            0xFF1B7FC1, // blue
            0xFF0E8C8C, // teal
            0xFF1E9E4A, // green
            0xFF8CC63F, // light green
            0xFFF5E61D, // yellow
            0xFFF5B921, // amber
            0xFFF58220, // orange
            0xFFF04E23, // red-orange
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private int iconColor = 0xFF1B1C1E;

    public PanelColorButton(Context context) {
        super(context);
        setClickable(true);
        setFocusable(true);
    }

    /** Outline colour, derived from the panel (second arg kept
     *  for call-site compatibility; separators stay white). */
    public void setColors(int icon, int hole) {
        iconColor = icon;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(getWidth(), getHeight()) / 2f * 0.92f;
        if (r <= 0) {
            return;
        }
        // White disc underneath: the gaps between wedges read as
        // white separator lines, and the rim stays clean.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(cx, cy, r, paint);
        // Twelve wedges, each 30 degrees with a small gap; the
        // first (red) is centred at the top.
        bounds.set(cx - r, cy - r, cx + r, cy + r);
        float gap = 2.5f;
        for (int i = 0; i < SEGMENTS.length; i++) {
            paint.setColor(SEGMENTS[i]);
            float start = -90f - 15f + i * 30f + gap / 2f;
            canvas.drawArc(bounds, start, 30f - gap, true, paint);
        }
        // Thin outline so the wheel reads on light and dark panels.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, r * 0.05f));
        paint.setColor(iconColor);
        canvas.drawCircle(cx, cy, r - paint.getStrokeWidth() / 2f, paint);
    }
}
