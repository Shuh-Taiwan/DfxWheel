package com.js.dfxplay;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/**
 * HSV colour picker (design decision): an outer hue ring plus a
 * saturation/value triangle in the middle that rotates with the
 * hue -- the triangle picker familiar from drawing software.
 * Dragging on the ring picks the hue, dragging inside the triangle
 * picks saturation and value; every change is reported at once so
 * the caller can live-preview the panel colour. Programmatically
 * drawn, no image assets.
 *
 * Triangle vertices (inscribed in the inner circle, rotating with
 * the hue): pure hue (S=1, V=1) pointing along the hue direction,
 * white (S=0, V=1) at +120 degrees, black (V=0) at +240 degrees.
 * A point's barycentric weights (a, b, c) over those vertices map
 * to V = a + b and S = a / (a + b); inversely c = 1 - V,
 * a = S * V, b = V - a.
 */
public class HsvColorPickerView extends View {
    public interface Listener {
        void onColorChanged(int color);
    }

    private static final int TRIANGLE_BITMAP = 288;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final float[] hsv = {0f, 0f, 1f};
    private Listener listener;
    private Bitmap triangleBitmap;
    private float bitmapHue = -1f;
    private int dragMode = 0; // 0 none, 1 hue ring, 2 triangle

    public HsvColorPickerView(Context context) {
        super(context);
        setClickable(true);
        setFocusable(true);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setColor(int color) {
        Color.colorToHSV(color, hsv);
        bitmapHue = -1f;
        invalidate();
    }

    public int getColor() {
        return Color.HSVToColor(hsv);
    }

    private float centerX() {
        return getWidth() / 2f;
    }

    private float centerY() {
        return getHeight() / 2f;
    }

    private float radius() {
        return Math.min(getWidth(), getHeight()) / 2f * 0.96f;
    }

    /** Triangle vertex at angle offset from the hue direction. */
    private float[] vertex(float angleOffsetDeg) {
        double angle = Math.toRadians(hsv[0] + angleOffsetDeg);
        float r = radius() * 0.70f;
        return new float[]{
                centerX() + (float) Math.cos(angle) * r,
                centerY() + (float) Math.sin(angle) * r};
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = centerX();
        float cy = centerY();
        float r = radius();
        if (r <= 0) {
            return;
        }
        // Hue ring: one arc segment per degree at full S/V.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(r * 0.20f);
        float ringR = r * 0.88f;
        oval.set(cx - ringR, cy - ringR, cx + ringR, cy + ringR);
        float[] ringHsv = {0f, 1f, 1f};
        for (int deg = 0; deg < 360; deg += 2) {
            ringHsv[0] = deg;
            paint.setColor(Color.HSVToColor(ringHsv));
            canvas.drawArc(oval, deg, 2.5f, false, paint);
        }
        // Saturation/value triangle (cached raster per hue).
        Bitmap triangle = triangleBitmap();
        float triR = r * 0.70f;
        oval.set(cx - triR, cy - triR, cx + triR, cy + triR);
        paint.setStyle(Paint.Style.FILL);
        paint.setFilterBitmap(true);
        canvas.drawBitmap(triangle, null, oval, paint);

        // Hue marker on the ring.
        double hueAngle = Math.toRadians(hsv[0]);
        float hx = cx + (float) Math.cos(hueAngle) * ringR;
        float hy = cy + (float) Math.sin(hueAngle) * ringR;
        drawMarker(canvas, hx, hy, r * 0.085f, Color.HSVToColor(
                new float[]{hsv[0], 1f, 1f}));

        // Saturation/value marker inside the triangle.
        float[] vh = vertex(0f);
        float[] vw = vertex(120f);
        float[] vk = vertex(240f);
        float a = hsv[1] * hsv[2];
        float b = hsv[2] - a;
        float c = 1f - hsv[2];
        float sx = a * vh[0] + b * vw[0] + c * vk[0];
        float sy = a * vh[1] + b * vw[1] + c * vk[1];
        drawMarker(canvas, sx, sy, r * 0.07f, getColor());
    }

    private void drawMarker(Canvas canvas, float x, float y,
                            float markerR, int fill) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(fill);
        canvas.drawCircle(x, y, markerR, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2f, markerR * 0.28f));
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(x, y, markerR, paint);
        paint.setStrokeWidth(Math.max(1f, markerR * 0.14f));
        paint.setColor(0xFF333333);
        canvas.drawCircle(x, y, markerR * 1.18f, paint);
    }

    /**
     * Rasterises the SV triangle for the current hue. The bitmap
     * covers the inscribed circle's bounding square; pixels outside
     * the triangle stay transparent. Regenerated only when the hue
     * moves, at a modest resolution scaled up smoothly.
     */
    private Bitmap triangleBitmap() {
        if (triangleBitmap != null
                && Math.abs(bitmapHue - hsv[0]) < 0.5f) {
            return triangleBitmap;
        }
        int size = TRIANGLE_BITMAP;
        if (triangleBitmap == null) {
            triangleBitmap = Bitmap.createBitmap(size, size,
                    Bitmap.Config.ARGB_8888);
        }
        // Vertices in bitmap space (centre, radius = size/2).
        double base = Math.toRadians(hsv[0]);
        float[][] v = new float[3][2];
        for (int i = 0; i < 3; i++) {
            double angle = base + Math.toRadians(i * 120);
            v[i][0] = size / 2f + (float) Math.cos(angle) * size / 2f;
            v[i][1] = size / 2f + (float) Math.sin(angle) * size / 2f;
        }
        int[] pixels = new int[size * size];
        float[] pixelHsv = {hsv[0], 0f, 1f};
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float[] w = barycentric(x + 0.5f, y + 0.5f, v);
                if (w == null) {
                    continue;
                }
                float value = w[0] + w[1];
                float saturation = value > 0f ? w[0] / value : 0f;
                pixelHsv[1] = saturation;
                pixelHsv[2] = value;
                pixels[y * size + x] = Color.HSVToColor(pixelHsv);
            }
        }
        triangleBitmap.setPixels(pixels, 0, size, 0, 0, size, size);
        bitmapHue = hsv[0];
        return triangleBitmap;
    }

    /** Barycentric weights, or null when outside the triangle. */
    private static float[] barycentric(float x, float y, float[][] v) {
        float denom = (v[1][1] - v[2][1]) * (v[0][0] - v[2][0])
                + (v[2][0] - v[1][0]) * (v[0][1] - v[2][1]);
        if (denom == 0f) {
            return null;
        }
        float a = ((v[1][1] - v[2][1]) * (x - v[2][0])
                + (v[2][0] - v[1][0]) * (y - v[2][1])) / denom;
        float b = ((v[2][1] - v[0][1]) * (x - v[2][0])
                + (v[0][0] - v[2][0]) * (y - v[2][1])) / denom;
        float c = 1f - a - b;
        if (a < -0.001f || b < -0.001f || c < -0.001f) {
            return null;
        }
        return new float[]{a, b, c};
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        float x = ev.getX();
        float y = ev.getY();
        float dx = x - centerX();
        float dy = y - centerY();
        float dist = (float) Math.hypot(dx, dy);
        float r = radius();
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                // Ring band picks hue; anywhere inside picks S/V.
                dragMode = dist > r * 0.74f ? 1 : 2;
                applyTouch(x, y, dx, dy);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragMode != 0) {
                    applyTouch(x, y, dx, dy);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragMode = 0;
                return true;
            default:
                return super.onTouchEvent(ev);
        }
    }

    private void applyTouch(float x, float y, float dx, float dy) {
        if (dragMode == 1) {
            float hue = (float) Math.toDegrees(Math.atan2(dy, dx));
            hsv[0] = (hue + 360f) % 360f;
        } else {
            float[][] v = {vertex(0f), vertex(120f), vertex(240f)};
            float[] w = barycentric(x, y, v);
            if (w == null) {
                // Clamp an outside point into the triangle so
                // dragging past an edge pins to that edge.
                w = clampedBarycentric(x, y, v);
            }
            float value = Math.max(0f, Math.min(1f, w[0] + w[1]));
            float saturation = value > 0f
                    ? Math.max(0f, Math.min(1f, w[0] / value)) : 0f;
            hsv[1] = saturation;
            hsv[2] = value;
        }
        invalidate();
        if (listener != null) {
            listener.onColorChanged(getColor());
        }
    }

    private static float[] clampedBarycentric(float x, float y,
                                              float[][] v) {
        float denom = (v[1][1] - v[2][1]) * (v[0][0] - v[2][0])
                + (v[2][0] - v[1][0]) * (v[0][1] - v[2][1]);
        float a = ((v[1][1] - v[2][1]) * (x - v[2][0])
                + (v[2][0] - v[1][0]) * (y - v[2][1])) / denom;
        float b = ((v[2][1] - v[0][1]) * (x - v[2][0])
                + (v[0][0] - v[2][0]) * (y - v[2][1])) / denom;
        float c = 1f - a - b;
        a = Math.max(0f, a);
        b = Math.max(0f, b);
        c = Math.max(0f, c);
        float sum = a + b + c;
        if (sum <= 0f) {
            return new float[]{0f, 1f, 0f};
        }
        return new float[]{a / sum, b / sum, c / sum};
    }
}
