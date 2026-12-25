package com.js.dfxplay;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

/**
 * Programmatically drawn cassette for the landscape play page,
 * modelled on the approved preview: dark shell with bevelled edges,
 * handwritten label (file name, 8964 mark, teal stripe), clear
 * window nearly filled by two large tape packs with white gear hubs.
 * The shell colour is customisable (lower-left palette button on
 * the landscape page, HSV picker): the picked colour drives the
 * shell body and its derived shades/borders, while cover art,
 * label, reels and print stay as they are. 0 = default dark shell.
 * When the track has embedded cover art, one centre-cropped cover
 * image runs continuously behind both the label and the window
 * (reels and print overlaid); without cover the label is cream and
 * the window dark,
 * "NORMAL POSITION" print, bottom trapezoid with capstan holes and
 * metal screws. No image assets.
 *
 * Animation: while playing and the play page is visible, both reels
 * rotate continuously. Reel angular speed is inversely proportional
 * to the tape-pack radius (the pack with less tape spins faster, like
 * a real cassette). Tape-pack radii follow playback progress: the
 * left pack shrinks, the right pack grows; seeking jumps the radii
 * immediately because they are derived from the progress value.
 * Pause/stop freeze the angles. Only this view is invalidated, at
 * roughly 30 fps; switching pages stops the animation loop.
 */
public class CassetteView extends View {
    private static final int COLOR_SHELL = 0xFF26272B;
    private static final int COLOR_SHELL_LIGHT = 0xFF3A3C42;
    private static final int COLOR_SHELL_DARK = 0xFF17181B;
    private static final int COLOR_SHELL_EDGE = 0xFF0C0D0F;
    private static final int COLOR_LABEL = 0xFFF3EAD6;
    private static final int COLOR_LABEL_SHADE = 0xFFE2D4B8;
    private static final int COLOR_WINDOW = 0xFF101114;
    private static final int COLOR_TAPE = 0xFF6B4226;
    private static final int COLOR_TAPE_LIGHT = 0xFF8A5A36;
    private static final int COLOR_TAPE_DARK = 0xFF402613;
    private static final int COLOR_HUB = 0xFFF7F3EA;
    private static final int COLOR_HUB_SHADE = 0xFFD8D2C4;
    private static final int COLOR_TEXT = 0xFF2B2B2B;
    private static final int COLOR_ACCENT = 0xFF35B5A5;

    /** Default shell colour (the original dark shell). */
    public static final int DEFAULT_SHELL_COLOR = COLOR_SHELL;

    // Shell palette, derived from the picked shell colour;
    // defaults reproduce the original dark shell exactly.
    private int shellLight = COLOR_SHELL_LIGHT;
    private int shellDark = COLOR_SHELL_DARK;
    private int shellEdge = COLOR_SHELL_EDGE;
    private int shellBevel = 0xFF4B4D54;
    private int shellSeam = 0x66000000;
    private int frameFill = 0xFF1B1C20;
    private int frameStroke = 0xFF55575F;
    private int glassTop = 0xFF1E2026;
    private int glassBottom = COLOR_WINDOW;
    private int windowEdge = 0xFF3E4046;
    private int normalText = 0xFF8E9096;
    private int trapTopColor = 0xFF2E2F34;
    private int trapBottomColor = 0xFF1A1B1F;
    private int trapStroke = 0xFF4B4D54;
    private int holeColor = 0xFF0A0B0D;
    private int recessStroke = 0xFF3A3B41;
    private int tabStroke = 0xFF43454C;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();

    private String title = "";
    private String artist = "";
    private Bitmap coverBitmap = null;
    // Trimmed content bounds of coverBitmap (baked-in black bars
    // removed), cached per bitmap instance.
    private Bitmap trimSource = null;
    private final Rect trimBounds = new Rect();
    private float progress = 0f; // 0..1
    private boolean playing = false;
    private boolean pageVisible = true;
    private float leftAngle = 0f;
    private float rightAngle = 0f;
    private long lastFrameMs = 0L;

    private final Runnable frame = new Runnable() {
        @Override
        public void run() {
            if (!playing || !pageVisible) {
                return;
            }
            long now = System.currentTimeMillis();
            float dt = lastFrameMs == 0L ? 0.033f : (now - lastFrameMs) / 1000f;
            lastFrameMs = now;
            if (dt > 0.25f) {
                dt = 0.25f;
            }
            // Angular speed inversely proportional to pack radius.
            float baseDegPerSec = 140f;
            float leftR = packRadius(true);
            float rightR = packRadius(false);
            float ref = 0.72f;
            leftAngle = (leftAngle + baseDegPerSec * dt * ref / Math.max(leftR, 0.30f)) % 360f;
            rightAngle = (rightAngle + baseDegPerSec * dt * ref / Math.max(rightR, 0.30f)) % 360f;
            invalidate();
            postDelayed(this, 33);
        }
    };

    public CassetteView(Context context) {
        super(context);
    }

    public void setTitle(String title) {
        this.title = title == null ? "" : title;
        invalidate();
    }

    /**
     * Custom shell colour (ARGB), or 0 for the default dark shell.
     * Only the shell body and its derived shades/borders change;
     * cover, label, reels and print are untouched. Border/print
     * tones derive from the shell luminance so they stay readable
     * on light and dark shells alike.
     */
    public void setShellColor(int color) {
        if (color == 0) {
            shellLight = COLOR_SHELL_LIGHT;
            shellDark = COLOR_SHELL_DARK;
            shellEdge = COLOR_SHELL_EDGE;
            shellBevel = 0xFF4B4D54;
            shellSeam = 0x66000000;
            frameFill = 0xFF1B1C20;
            frameStroke = 0xFF55575F;
            glassTop = 0xFF1E2026;
            glassBottom = COLOR_WINDOW;
            windowEdge = 0xFF3E4046;
            normalText = 0xFF8E9096;
            trapTopColor = 0xFF2E2F34;
            trapBottomColor = 0xFF1A1B1F;
            trapStroke = 0xFF4B4D54;
            holeColor = 0xFF0A0B0D;
            recessStroke = 0xFF3A3B41;
            tabStroke = 0xFF43454C;
        } else {
            int base = color | 0xFF000000;
            boolean light = luminance(base) > 0.55f;
            // Contrast tone for bevels/borders: darker than a light
            // shell, lighter than a dark one.
            int contrast = light ? shade(base, 0.68f)
                    : blend(base, 0xFFFFFFFF, 0.40f);
            shellLight = blend(base, 0xFFFFFFFF, 0.22f);
            shellDark = shade(base, 0.55f);
            shellEdge = shade(base, 0.35f);
            shellBevel = contrast;
            shellSeam = light ? 0x33000000 : 0x66000000;
            frameFill = shade(base, 0.70f);
            frameStroke = contrast;
            glassTop = shade(base, 0.62f);
            glassBottom = shade(base, 0.38f);
            windowEdge = contrast;
            // Print sits on the darkened glass: keep it light.
            normalText = blend(base, 0xFFFFFFFF, 0.68f);
            trapTopColor = blend(base, 0xFFFFFFFF, 0.08f);
            trapBottomColor = shade(base, 0.62f);
            trapStroke = contrast;
            holeColor = shade(base, 0.22f);
            recessStroke = contrast;
            tabStroke = contrast;
        }
        invalidate();
    }

    private static float luminance(int color) {
        float r = ((color >> 16) & 0xFF) / 255f;
        float g = ((color >> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;
        return 0.2126f * r + 0.7152f * g + 0.0722f * b;
    }

    private static int shade(int color, float factor) {
        int r = Math.min(255, Math.round(((color >> 16) & 0xFF) * factor));
        int g = Math.min(255, Math.round(((color >> 8) & 0xFF) * factor));
        int b = Math.min(255, Math.round((color & 0xFF) * factor));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int blend(int color, int other, float amount) {
        int r = Math.round(((color >> 16) & 0xFF) * (1f - amount)
                + ((other >> 16) & 0xFF) * amount);
        int g = Math.round(((color >> 8) & 0xFF) * (1f - amount)
                + ((other >> 8) & 0xFF) * amount);
        int b = Math.round((color & 0xFF) * (1f - amount)
                + (other & 0xFF) * amount);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Artist name under the title on the label; "" hides it. */
    public void setArtist(String artist) {
        String value = artist == null ? "" : artist;
        if (!value.equals(this.artist)) {
            this.artist = value;
            invalidate();
        }
    }

    /** Embedded cover art behind label + window; null = cream label. */
    public void setCoverBitmap(Bitmap bitmap) {
        if (coverBitmap != bitmap) {
            coverBitmap = bitmap;
            invalidate();
        }
    }

    /** Progress 0..1; tape-pack radii derive from this immediately. */
    public void setProgress(float progress) {
        float clamped = Math.max(0f, Math.min(1f, progress));
        if (Math.abs(clamped - this.progress) > 0.0005f) {
            this.progress = clamped;
            invalidate();
        }
    }

    public void setPlaying(boolean playing) {
        if (this.playing == playing) {
            return;
        }
        this.playing = playing;
        removeCallbacks(frame);
        if (playing && pageVisible) {
            lastFrameMs = 0L;
            post(frame);
        }
        invalidate();
    }

    /** Called when the play page is shown/hidden; stops the loop off-page. */
    public void setPageVisible(boolean visible) {
        pageVisible = visible;
        removeCallbacks(frame);
        if (visible && playing) {
            lastFrameMs = 0L;
            post(frame);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(frame);
        super.onDetachedFromWindow();
    }

    /** Normalized pack radius (0.42 empty .. 1.0 full), area-based. */
    private float packRadius(boolean left) {
        float min = 0.42f;
        float max = 1.0f;
        float t = left ? progress : 1f - progress;
        // Area shrinks linearly with tape used: r = sqrt(lerp(max^2, min^2, t))
        return (float) Math.sqrt(max * max + (min * min - max * max) * t);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        // Cassette nearly fills the landscape board.
        float margin = Math.min(w, h) * 0.010f;
        float shellW = w - margin * 2;
        float shellH = Math.min(h - margin * 2, shellW * 0.635f);
        float left = (w - shellW) / 2f;
        float top = (h - shellH) / 2f;
        float right = left + shellW;
        float bottom = top + shellH;
        float radius = shellH * 0.045f;

        drawShell(canvas, left, top, right, bottom, shellW, shellH, radius);
        drawCoverBackdrop(canvas, left, top, shellW, shellH, radius);
        drawLabel(canvas, left, top, shellW, shellH, radius);
        drawWindow(canvas, left, top, shellW, shellH, radius);
        drawBottomDetail(canvas, left, top, shellW, shellH);
        drawScrews(canvas, left, top, shellW, shellH);
    }

    private void drawShell(Canvas canvas, float left, float top, float right,
                           float bottom, float shellW, float shellH, float radius) {
        // Drop shadow + shell body with vertical gradient.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(left, top, left, bottom,
                shellLight, shellDark, Shader.TileMode.CLAMP));
        paint.setShadowLayer(shellH * 0.035f, 0f, shellH * 0.018f, 0xB3000000);
        rect.set(left, top, right, bottom);
        canvas.drawRoundRect(rect, radius, radius, paint);
        paint.clearShadowLayer();
        paint.setShader(null);

        // Outer edge, then a bevel highlight just inside it.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2f, shellH * 0.007f));
        paint.setColor(shellEdge);
        canvas.drawRoundRect(rect, radius, radius, paint);
        float inset = shellH * 0.016f;
        rect.set(left + inset, top + inset, right - inset, bottom - inset);
        paint.setStrokeWidth(Math.max(1f, shellH * 0.004f));
        paint.setColor(shellBevel);
        canvas.drawRoundRect(rect, radius * 0.8f, radius * 0.8f, paint);
        // Top seam line of the two shell halves.
        paint.setColor(shellSeam);
        canvas.drawLine(left + shellW * 0.06f, top + shellH * 0.045f,
                right - shellW * 0.06f, top + shellH * 0.045f, paint);
    }

    private boolean hasCover() {
        return coverBitmap != null && !coverBitmap.isRecycled();
    }

    /**
     * One cover image spanning label + window as a single backdrop:
     * centre-cropped once over the union rectangle (label top edge
     * down to the window bottom edge), so the picture is continuous
     * with no seam between the two areas. Label print, window frame,
     * reels and NORMAL POSITION are drawn over it afterwards. The
     * cover is full-colour with no wash; title readability comes
     * from text shadow.
     */
    private void drawCoverBackdrop(Canvas canvas, float left, float top,
                                   float shellW, float shellH, float radius) {
        if (!hasCover()) {
            return;
        }
        float coverLeft = left + shellW * 0.045f;
        float coverRight = left + shellW * 0.955f;
        float coverTop = top + shellH * 0.065f;
        float coverBottom = top + shellH * (0.345f + 0.395f);
        float chamfer = shellH * 0.045f;
        float corner = radius * 0.55f;

        // Chamfered top corners (label shape), rounded bottom
        // corners (window shape), straight sides between.
        path.reset();
        path.moveTo(coverLeft + chamfer, coverTop);
        path.lineTo(coverRight - chamfer, coverTop);
        path.lineTo(coverRight, coverTop + chamfer);
        path.lineTo(coverRight, coverBottom - corner);
        path.quadTo(coverRight, coverBottom, coverRight - corner, coverBottom);
        path.lineTo(coverLeft + corner, coverBottom);
        path.quadTo(coverLeft, coverBottom, coverLeft, coverBottom - corner);
        path.lineTo(coverLeft, coverTop + chamfer);
        path.close();

        canvas.save();
        canvas.clipPath(path);
        float coverW = coverRight - coverLeft;
        float coverH = coverBottom - coverTop;
        // Explicit source-rect crop (like CoverView) so the union
        // rectangle is always filled edge to edge, never pillar-
        // boxed: crop the artwork to the union aspect first, with
        // the focal point in the upper third (faces sit high on
        // most covers). Baked-in near-black bars are trimmed off
        // the source before cropping, so letterboxed artwork also
        // fills the width.
        Rect bounds = trimmedBounds(coverBitmap);
        float srcW = bounds.width();
        float srcH = bounds.height();
        float unionAspect = coverW / coverH;
        int cropW;
        int cropH;
        if (srcW / srcH > unionAspect) {
            cropH = bounds.height();
            cropW = Math.max(1, Math.round(cropH * unionAspect));
        } else {
            cropW = bounds.width();
            cropH = Math.max(1, Math.round(cropW / unionAspect));
        }
        int cropLeft = bounds.left + (bounds.width() - cropW) / 2;
        // Upper-third focal point, clamped inside the bounds.
        int cropTop = bounds.top + Math.round(bounds.height() / 3f
                - cropH / 2f);
        cropTop = Math.max(bounds.top,
                Math.min(bounds.bottom - cropH, cropTop));
        Rect src = new Rect(cropLeft, cropTop,
                cropLeft + cropW, cropTop + cropH);
        rect.set(coverLeft, coverTop, coverRight, coverBottom);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setFilterBitmap(true);
        // Full-colour cover at 100%: no wash, no tint over it, and
        // the shell colour must never show through it. The paint
        // colour has to be reset to opaque here: drawShell leaves
        // the translucent seam colour (alpha 0x66) in the paint,
        // and a bitmap drawn with that alpha lets the shell bleed
        // through, dyeing the whole cover the shell colour (a red
        // shell turned the artwork red). Title/artist readability
        // comes from text shadow only.
        paint.setColor(0xFFFFFFFF);
        canvas.drawBitmap(coverBitmap, src, rect, paint);
        paint.setFilterBitmap(false);
        canvas.restore();
    }

    /**
     * Content bounds of the artwork with uniform near-black edge
     * bars trimmed (some embedded covers carry baked-in pillarbox /
     * letterbox bars, which would otherwise show as black bands at
     * the sides). At most a quarter of each side is trimmed, and a
     * column/row only counts as bar when ~98% of its sampled pixels
     * are near-black. Cached per bitmap; result is never empty.
     */
    private Rect trimmedBounds(Bitmap bmp) {
        if (trimSource == bmp) {
            return trimBounds;
        }
        trimSource = bmp;
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        trimBounds.set(0, 0, w, h);
        try {
            int maxTrimX = w / 4;
            int maxTrimY = h / 4;
            int left = 0;
            while (left < maxTrimX && isBarColumn(bmp, left)) {
                left++;
            }
            int right = w;
            while (right > w - maxTrimX && isBarColumn(bmp, right - 1)) {
                right--;
            }
            int top = 0;
            while (top < maxTrimY && isBarRow(bmp, top)) {
                top++;
            }
            int bottom = h;
            while (bottom > h - maxTrimY && isBarRow(bmp, bottom - 1)) {
                bottom--;
            }
            if (right - left >= w / 4 && bottom - top >= h / 4) {
                trimBounds.set(left, top, right, bottom);
            }
        } catch (Exception ignored) {
            trimBounds.set(0, 0, w, h);
        }
        return trimBounds;
    }

    private static boolean isNearBlack(int pixel) {
        return ((pixel >> 16) & 0xFF) < 14
                && ((pixel >> 8) & 0xFF) < 14
                && (pixel & 0xFF) < 14;
    }

    private static boolean isBarColumn(Bitmap bmp, int x) {
        int h = bmp.getHeight();
        int step = Math.max(1, h / 64);
        int sampled = 0;
        int dark = 0;
        for (int y = 0; y < h; y += step) {
            sampled++;
            if (isNearBlack(bmp.getPixel(x, y))) {
                dark++;
            }
        }
        return sampled > 0 && dark * 50 >= sampled * 49;
    }

    private static boolean isBarRow(Bitmap bmp, int y) {
        int w = bmp.getWidth();
        int step = Math.max(1, w / 64);
        int sampled = 0;
        int dark = 0;
        for (int x = 0; x < w; x += step) {
            sampled++;
            if (isNearBlack(bmp.getPixel(x, y))) {
                dark++;
            }
        }
        return sampled > 0 && dark * 50 >= sampled * 49;
    }

    private void drawLabel(Canvas canvas, float left, float top,
                           float shellW, float shellH, float radius) {
        float labelLeft = left + shellW * 0.045f;
        float labelRight = left + shellW * 0.955f;
        float labelTop = top + shellH * 0.065f;
        float labelH = shellH * 0.235f;
        float labelBottom = labelTop + labelH;
        float chamfer = shellH * 0.045f;

        boolean hasCover = hasCover();

        // Chamfered label outline. With cover art the backdrop image
        // (drawCoverBackdrop) already fills this area as part of the
        // label+window span, so only the cream paper is drawn here
        // when there is no cover.
        path.reset();
        path.moveTo(labelLeft + chamfer, labelTop);
        path.lineTo(labelRight - chamfer, labelTop);
        path.lineTo(labelRight, labelTop + chamfer);
        path.lineTo(labelRight, labelBottom);
        path.lineTo(labelLeft, labelBottom);
        path.lineTo(labelLeft, labelTop + chamfer);
        path.close();
        if (!hasCover) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(labelLeft, labelTop, labelLeft, labelBottom,
                    COLOR_LABEL, COLOR_LABEL_SHADE, Shader.TileMode.CLAMP));
            canvas.drawPath(path, paint);
            paint.setShader(null);
            // Faint ruled lines on the cream paper.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, shellH * 0.003f));
            paint.setColor(0x1F000000);
            for (int i = 1; i <= 2; i++) {
                float ly = labelTop + labelH * i / 3f;
                canvas.drawLine(labelLeft + shellW * 0.03f, ly,
                        labelRight - shellW * 0.03f, ly, paint);
            }
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, shellH * 0.003f));
        paint.setColor(hasCover ? 0x66000000 : 0x33000000);
        canvas.drawPath(path, paint);

        // Teal stripe along the label's lower edge.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(COLOR_ACCENT);
        rect.set(labelLeft, labelBottom - shellH * 0.020f, labelRight, labelBottom);
        canvas.drawRect(rect, paint);

        // Handwritten-style title, centred slightly left to leave room
        // for the 8964 mark on the right. White with shadow over a
        // cover, dark ink on the cream label.
        boolean hasArtist = !artist.isEmpty();
        paint.setColor(hasCover ? 0xFFFFFFFF : COLOR_TEXT);
        if (hasCover) {
            // Double-strength shadow carries readability over
            // the full-colour cover.
            paint.setShadowLayer(shellH * 0.016f, 0f, shellH * 0.007f,
                    0xE6000000);
        }
        paint.setTypeface(Typeface.create("cursive", Typeface.NORMAL));
        paint.setTextAlign(Paint.Align.CENTER);
        float textSize = labelH * (hasArtist ? 0.40f : 0.46f);
        paint.setTextSize(textSize);
        String shown = TextUtils.ellipsize(title, new TextPaint(paint),
                shellW * 0.72f, TextUtils.TruncateAt.END).toString();
        float titleBaseline = hasArtist
                ? labelTop + labelH * 0.46f
                : labelTop + labelH / 2f + textSize * 0.34f;
        canvas.drawText(shown, left + shellW * 0.47f, titleBaseline, paint);
        if (hasArtist) {
            // Artist under the title, a size down, same shadow.
            paint.setTypeface(Typeface.DEFAULT);
            float artistSize = labelH * 0.21f;
            paint.setTextSize(artistSize);
            String shownArtist = TextUtils.ellipsize(artist,
                    new TextPaint(paint), shellW * 0.72f,
                    TextUtils.TruncateAt.END).toString();
            canvas.drawText(shownArtist, left + shellW * 0.47f,
                    labelTop + labelH * 0.78f, paint);
        }
        paint.clearShadowLayer();

        // "8964" print at 60% opacity (alpha 0x99) + teal dot,
        // top-right of the label. Same position/size as the old
        // C-60 mark; the dot below stays fully opaque.
        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextAlign(Paint.Align.RIGHT);
        paint.setTextSize(labelH * 0.20f);
        paint.setColor(hasCover ? 0x99FFFFFF : 0x994A4A4A);
        if (hasCover) {
            paint.setShadowLayer(shellH * 0.010f, 0f, shellH * 0.005f,
                    0x7A000000);
        }
        canvas.drawText("8964", labelRight - shellW * 0.025f,
                labelTop + labelH * 0.34f, paint);
        paint.clearShadowLayer();
        paint.setColor(COLOR_ACCENT);
        canvas.drawCircle(labelRight - shellW * 0.038f,
                labelTop + labelH * 0.62f, labelH * 0.075f, paint);
        paint.setTypeface(null);
    }

    private void drawWindow(Canvas canvas, float left, float top,
                            float shellW, float shellH, float radius) {
        float winLeft = left + shellW * 0.055f;
        float winRight = left + shellW * 0.945f;
        float winTop = top + shellH * 0.345f;
        float winH = shellH * 0.395f;
        float winBottom = winTop + winH;

        boolean hasCover = hasCover();

        // Recessed frame around the clear window. With cover art
        // behind it the frame fill is not drawn at all (not even
        // transparent: a zero-alpha paint colour would leak into
        // the reels drawn next), so no shell-derived colour ever
        // covers the artwork; only the frame edge stroke remains.
        rect.set(winLeft - shellH * 0.018f, winTop - shellH * 0.018f,
                winRight + shellH * 0.018f, winBottom + shellH * 0.018f);
        if (!hasCover) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(frameFill);
            canvas.drawRoundRect(rect, radius * 0.7f, radius * 0.7f, paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, shellH * 0.004f));
        paint.setColor(frameStroke);
        canvas.drawRoundRect(rect, radius * 0.7f, radius * 0.7f, paint);

        // Window glass: shell-derived dark gradient only without
        // cover; with cover, nothing over the artwork at all
        // (reels are drawn on top of the picture itself).
        if (!hasCover) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(winLeft, winTop, winLeft, winBottom,
                    glassTop, glassBottom, Shader.TileMode.CLAMP));
            rect.set(winLeft, winTop, winRight, winBottom);
            canvas.drawRoundRect(rect, radius * 0.55f, radius * 0.55f, paint);
            paint.setShader(null);
        }

        float cy = winTop + winH / 2f;
        float leftCx = left + shellW * 0.295f;
        float rightCx = left + shellW * 0.705f;
        // Packs nearly fill the window height, as in the preview.
        float maxPackR = winH * 0.485f;
        float hubR = maxPackR * 0.54f;

        canvas.save();
        canvas.clipRect(winLeft, winTop, winRight, winBottom);

        drawReel(canvas, leftCx, cy, maxPackR * packRadius(true), hubR, leftAngle);
        drawReel(canvas, rightCx, cy, maxPackR * packRadius(false), hubR, rightAngle);

        // Glass glare diagonal (only over the dark no-cover
        // window; the cover itself stays full-colour, untinted).
        if (!hasCover) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x12FFFFFF);
        path.reset();
        path.moveTo(winLeft + shellW * 0.10f, winBottom);
        path.lineTo(winLeft + shellW * 0.38f, winTop);
        path.lineTo(winLeft + shellW * 0.55f, winTop);
        path.lineTo(winLeft + shellW * 0.27f, winBottom);
        path.close();
        canvas.drawPath(path, paint);
        }
        canvas.restore();

        // Window edge + NORMAL POSITION print.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.5f, shellH * 0.005f));
        paint.setColor(windowEdge);
        rect.set(winLeft, winTop, winRight, winBottom);
        canvas.drawRoundRect(rect, radius * 0.55f, radius * 0.55f, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(hasCover ? 0xFFFFFFFF : normalText);
        if (hasCover) {
            paint.setShadowLayer(shellH * 0.010f, 0f, shellH * 0.005f,
                    0xCC000000);
        }
        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextAlign(Paint.Align.RIGHT);
        paint.setTextSize(shellH * 0.032f);
        paint.setLetterSpacing(0.12f);
        canvas.drawText("NORMAL POSITION", winRight - shellW * 0.02f,
                winBottom - shellH * 0.025f, paint);
        paint.clearShadowLayer();
        paint.setLetterSpacing(0f);
        paint.setTypeface(null);
    }

    private void drawBottomDetail(Canvas canvas, float left, float top,
                                  float shellW, float shellH) {
        float bottom = top + shellH;
        float trapTop = top + shellH * 0.795f;

        // Bottom trapezoid (head access area), bevelled.
        path.reset();
        path.moveTo(left + shellW * 0.205f, bottom);
        path.lineTo(left + shellW * 0.285f, trapTop);
        path.lineTo(left + shellW * 0.715f, trapTop);
        path.lineTo(left + shellW * 0.795f, bottom);
        path.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(left, trapTop, left, bottom,
                trapTopColor, trapBottomColor, Shader.TileMode.CLAMP));
        canvas.drawPath(path, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.5f, shellH * 0.005f));
        paint.setColor(trapStroke);
        canvas.drawPath(path, paint);

        // Holes: two round capstan holes, two square windows, centre dot.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(holeColor);
        float holeY = top + shellH * 0.925f;
        float holeR = shellH * 0.042f;
        canvas.drawCircle(left + shellW * 0.335f, holeY, holeR, paint);
        canvas.drawCircle(left + shellW * 0.665f, holeY, holeR, paint);
        float sq = shellH * 0.055f;
        rect.set(left + shellW * 0.415f - sq / 2f, holeY - sq / 2f,
                left + shellW * 0.415f + sq / 2f, holeY + sq / 2f);
        canvas.drawRoundRect(rect, sq * 0.18f, sq * 0.18f, paint);
        rect.set(left + shellW * 0.585f - sq / 2f, holeY - sq / 2f,
                left + shellW * 0.585f + sq / 2f, holeY + sq / 2f);
        canvas.drawRoundRect(rect, sq * 0.18f, sq * 0.18f, paint);
        canvas.drawCircle(left + shellW * 0.50f, top + shellH * 0.865f,
                shellH * 0.026f, paint);
        // Centre label recess.
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(recessStroke);
        rect.set(left + shellW * 0.455f, top + shellH * 0.895f,
                left + shellW * 0.545f, bottom - shellH * 0.012f);
        canvas.drawRoundRect(rect, shellH * 0.012f, shellH * 0.012f, paint);

        // Write-protect tabs at the lower corners.
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(tabStroke);
        float tabW = shellW * 0.055f;
        float tabH = shellH * 0.055f;
        rect.set(left + shellW * 0.085f, bottom - shellH * 0.085f,
                left + shellW * 0.085f + tabW, bottom - shellH * 0.085f + tabH);
        canvas.drawRoundRect(rect, tabH * 0.25f, tabH * 0.25f, paint);
        rect.set(left + shellW * 0.86f, bottom - shellH * 0.085f,
                left + shellW * 0.86f + tabW, bottom - shellH * 0.085f + tabH);
        canvas.drawRoundRect(rect, tabH * 0.25f, tabH * 0.25f, paint);
    }

    private void drawScrews(Canvas canvas, float left, float top,
                            float shellW, float shellH) {
        float screwR = shellH * 0.027f;
        float[][] screws = {
                {left + shellW * 0.030f, top + shellH * 0.055f},
                {left + shellW * 0.970f, top + shellH * 0.055f},
                {left + shellW * 0.030f, top + shellH * 0.945f},
                {left + shellW * 0.970f, top + shellH * 0.945f},
        };
        for (int i = 0; i < screws.length; i++) {
            float cx = screws[i][0];
            float cy = screws[i][1];
            // Metallic head.
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(cx - screwR * 0.35f, cy - screwR * 0.35f,
                    screwR * 1.5f, 0xFFC9CCD2, 0xFF5A5C62, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, screwR, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, screwR * 0.14f));
            paint.setColor(0xFF2A2B2F);
            canvas.drawCircle(cx, cy, screwR, paint);
            // Cross slot, each screw at a slightly different angle.
            canvas.save();
            canvas.rotate(i * 37f, cx, cy);
            paint.setStrokeWidth(Math.max(1.5f, screwR * 0.30f));
            paint.setColor(0xFF33353B);
            canvas.drawLine(cx - screwR * 0.62f, cy, cx + screwR * 0.62f, cy, paint);
            canvas.drawLine(cx, cy - screwR * 0.62f, cx, cy + screwR * 0.62f, paint);
            canvas.restore();
        }
    }

    private void drawReel(Canvas canvas, float cx, float cy,
                          float packR, float hubR, float angleDeg) {
        // Tape pack: brown disc with many wound-tape rings.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx, cy, Math.max(packR, 1f),
                COLOR_TAPE_LIGHT, COLOR_TAPE_DARK, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, packR, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, packR * 0.012f));
        for (float f = 0.30f; f < 1.0f; f += 0.055f) {
            if (packR * f > hubR * 1.02f) {
                paint.setColor((Math.round(f * 100) % 11 < 6)
                        ? 0x553B2519 : 0x44A9744A);
                canvas.drawCircle(cx, cy, packR * f, paint);
            }
        }
        // Pack outer edge highlight.
        paint.setColor(0xFF2E1B0F);
        paint.setStrokeWidth(Math.max(1.5f, packR * 0.02f));
        canvas.drawCircle(cx, cy, packR, paint);

        // White gear hub: outer ring with spokes and a dark toothed centre.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(cx - hubR * 0.3f, cy - hubR * 0.3f,
                hubR * 1.6f, COLOR_HUB, COLOR_HUB_SHADE, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, hubR, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, hubR * 0.035f));
        paint.setColor(0xFFB9B2A2);
        canvas.drawCircle(cx, cy, hubR, paint);
        canvas.drawCircle(cx, cy, hubR * 0.78f, paint);

        canvas.save();
        canvas.rotate(angleDeg, cx, cy);
        // Spokes between centre and outer ring.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2f, hubR * 0.10f));
        paint.setColor(COLOR_HUB);
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(i * 60f + 30f);
            canvas.drawLine(cx + (float) Math.cos(a) * hubR * 0.52f,
                    cy + (float) Math.sin(a) * hubR * 0.52f,
                    cx + (float) Math.cos(a) * hubR * 0.97f,
                    cy + (float) Math.sin(a) * hubR * 0.97f, paint);
        }
        // Dark centre with six gear teeth (white notches pointing in).
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(COLOR_WINDOW);
        canvas.drawCircle(cx, cy, hubR * 0.52f, paint);
        paint.setColor(COLOR_HUB);
        float toothW = hubR * 0.20f;
        for (int i = 0; i < 6; i++) {
            canvas.save();
            canvas.rotate(i * 60f, cx, cy);
            rect.set(cx - toothW / 2f, cy - hubR * 0.56f,
                    cx + toothW / 2f, cy - hubR * 0.34f);
            canvas.drawRect(rect, paint);
            canvas.restore();
        }
        canvas.restore();
    }
}
