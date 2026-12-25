package com.js.dfxplay;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/**
 * Album-cover view. Two modes:
 *  - square (portrait play page): rounded corners, centre-cropped
 *    embedded artwork, dark-gradient placeholder with a music note
 *    when the track has no cover;
 *  - fullscreen (double-tap cover): fills the whole portrait
 *    screen, cover centre-cropped to the screen aspect, black
 *    behind, no rounded corners.
 * Track changes crossfade old -> new over ~0.6 s (placeholder
 * included), never a hard cut. No image assets.
 */
public class CoverView extends View {
    private static final long FADE_MS = 600;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Rect src = new Rect();
    private Bitmap bitmap;
    private Bitmap previousBitmap;
    private boolean hasPrevious = false;
    private long fadeStartMs = 0;
    private boolean fullscreen = false;

    public CoverView(Context context) {
        super(context);
    }

    public void setFullscreen(boolean fullscreen) {
        if (this.fullscreen != fullscreen) {
            this.fullscreen = fullscreen;
            requestLayout();
            invalidate();
        }
    }

    /** Sets the cover without a transition (first show, rotation). */
    public void setBitmap(Bitmap bitmap) {
        setBitmap(bitmap, false);
    }

    /**
     * Sets the cover; with animate, crossfades from whatever is
     * currently shown (old cover or placeholder) over ~0.6 s.
     */
    public void setBitmap(Bitmap bitmap, boolean animate) {
        if (this.bitmap == bitmap) {
            return;
        }
        if (animate && getWidth() > 0) {
            previousBitmap = this.bitmap;
            hasPrevious = true;
            fadeStartMs = SystemClock.uptimeMillis();
        } else {
            previousBitmap = null;
            hasPrevious = false;
        }
        this.bitmap = bitmap;
        invalidate();
    }

    public Bitmap getBitmap() {
        return bitmap;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        if (fullscreen) {
            setMeasuredDimension(width, height);
            return;
        }
        int size = Math.min(width, height);
        if (size <= 0) {
            size = Math.max(width, height);
        }
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        float radius = fullscreen ? 0f : Math.min(w, h) * 0.055f;
        rect.set(0, 0, w, h);

        if (fullscreen) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF000000);
            canvas.drawRect(rect, paint);
        } else {
            // Soft shadow under the cover.
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF141518);
            paint.setShadowLayer(h * 0.035f, 0f, h * 0.018f, 0x99000000);
            canvas.drawRoundRect(rect, radius, radius, paint);
            paint.clearShadowLayer();
        }

        float fade = 1f;
        if (hasPrevious) {
            fade = Math.min(1f,
                    (SystemClock.uptimeMillis() - fadeStartMs) / (float) FADE_MS);
        }

        canvas.save();
        android.graphics.Path clip = new android.graphics.Path();
        clip.addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW);
        canvas.clipPath(clip);
        if (hasPrevious && fade < 1f) {
            drawCover(canvas, previousBitmap, w, h, 1f);
            drawCover(canvas, bitmap, w, h, fade);
            postInvalidateOnAnimation();
        } else {
            if (hasPrevious) {
                hasPrevious = false;
                previousBitmap = null;
            }
            drawCover(canvas, bitmap, w, h, 1f);
        }
        canvas.restore();

        if (!fullscreen) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, h * 0.003f));
            paint.setColor(0x33FFFFFF);
            paint.setAlpha(255);
            canvas.drawRoundRect(rect, radius, radius, paint);
        }
        paint.setAlpha(255);
    }

    /** Draws one cover (or the placeholder) at the given alpha 0..1. */
    private void drawCover(Canvas canvas, Bitmap bmp, float w, float h,
                           float alpha) {
        int a = Math.round(255f * Math.max(0f, Math.min(1f, alpha)));
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        if (bmp != null && !bmp.isRecycled()) {
            // Centre-crop the artwork into the view aspect.
            int bw = bmp.getWidth();
            int bh = bmp.getHeight();
            float viewAspect = w / h;
            float bmpAspect = (float) bw / bh;
            int cropW;
            int cropH;
            if (bmpAspect > viewAspect) {
                cropH = bh;
                cropW = Math.round(bh * viewAspect);
            } else {
                cropW = bw;
                cropH = Math.round(bw / viewAspect);
            }
            src.set((bw - cropW) / 2, (bh - cropH) / 2,
                    (bw + cropW) / 2, (bh + cropH) / 2);
            paint.setFilterBitmap(true);
            paint.setAlpha(a);
            canvas.drawBitmap(bmp, src, rect, paint);
            paint.setFilterBitmap(false);
        } else {
            // Placeholder: dark gradient + music note.
            paint.setShader(new LinearGradient(0, 0, w, h,
                    0xFF2E3138, 0xFF1B1D21, Shader.TileMode.CLAMP));
            paint.setAlpha(a);
            canvas.drawRect(rect, paint);
            paint.setShader(null);
            paint.setColor(0xFF35B5A5);
            paint.setAlpha(a);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(Math.min(w, h) * 0.34f);
            canvas.drawText("\u266B", w / 2f,
                    h / 2f + Math.min(w, h) * 0.12f, paint);
        }
        paint.setAlpha(255);
    }
}
