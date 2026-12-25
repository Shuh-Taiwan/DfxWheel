package com.js.dfxplay;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/**
 * Small palette icon button for the portrait play page (lower
 * left): a simple artist-palette glyph -- an outlined disc with
 * colour dots and a thumb hole. Tapping it opens the HSV colour
 * picker (handled by the caller's click listener). The old large
 * colour-wheel disc that cycled preset colours was replaced in
 * 1.1.1 (design decision: the earlier button was too big; a real picker was wanted).
 * Programmatically drawn, no image assets.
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

    private static final int[] DOTS = {
            0xFFC1272D, 0xFFE8A13A, 0xFF3E9B4F, 0xFF2456A6,
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int iconColor = 0xFF1B1C1E;
    private int holeColor = 0xFFF5F5F7;

    public PanelColorButton(Context context) {
        super(context);
        setClickable(true);
        setFocusable(true);
    }

    /** Icon outline / thumb-hole colours, derived from the panel. */
    public void setColors(int icon, int hole) {
        iconColor = icon;
        holeColor = hole;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(getWidth(), getHeight()) / 2f * 0.88f;
        if (r <= 0) {
            return;
        }
        // Palette body: translucent fill + outline.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor((iconColor & 0x00FFFFFF) | 0x22000000);
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.5f, r * 0.09f));
        paint.setColor(iconColor);
        canvas.drawCircle(cx, cy, r, paint);
        // Colour dots around the upper half.
        paint.setStyle(Paint.Style.FILL);
        float dotR = r * 0.20f;
        for (int i = 0; i < DOTS.length; i++) {
            double angle = Math.toRadians(-160 + i * 52);
            float x = cx + (float) Math.cos(angle) * r * 0.58f;
            float y = cy + (float) Math.sin(angle) * r * 0.58f;
            paint.setColor(DOTS[i]);
            canvas.drawCircle(x, y, dotR, paint);
        }
        // Thumb hole lower right, punched in the panel colour.
        float hx = cx + r * 0.38f;
        float hy = cy + r * 0.42f;
        paint.setColor(holeColor);
        canvas.drawCircle(hx, hy, r * 0.24f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, r * 0.07f));
        paint.setColor(iconColor);
        canvas.drawCircle(hx, hy, r * 0.24f, paint);
    }
}
