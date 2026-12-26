package com.js.dfxplay;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/**
 * Programmatically drawn rotary wheel for the portrait play page.
 * The wheel really works (design decision): a finger circling on the
 * ring rotates it -- clockwise raises the volume, counter-clockwise
 * lowers it, one step per 15 degrees with a haptic tick per step.
 * Light taps on the four ring zones trigger MENU (top, opens the
 * playlist) / previous (left) / next (right) / play-pause (bottom);
 * the centre button is also play-pause. Rotation and tap are
 * arbitrated: only clear circular movement counts as rotation, a
 * light tap never changes the volume. No brand wording or marks --
 * just the generic wheel interaction form. No image assets.
 */
public class ClickWheelView extends View {
    public interface Listener {
        void onMenu();
        void onPrevious();
        void onNext();
        void onPlayPause();
        /** One detent step: +1 clockwise, -1 counter-clockwise. */
        void onRotateStep(int direction);
    }

    private static final float STEP_DEGREES = 15f;
    private static final float ROTATE_LOCK_DEGREES = 10f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private Listener listener;
    private boolean playing = false;

    private int wheelColor = 0xFFE3E4E6;
    private int centerColor = 0xFFF5F5F7;
    private int labelColor = 0xFF55575C;
    private int ringStrokeColor = 0x33000000;

    // Gesture state
    private float downX;
    private float downY;
    private long downTime;
    private float lastAngle;
    private float accumulated;   // degrees since last detent step
    private float totalRotation; // degrees this gesture, for lock-in
    private boolean rotating;

    public ClickWheelView(Context context) {
        super(context);
        setClickable(true);
        setFocusable(true);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setPlaying(boolean playing) {
        if (this.playing != playing) {
            this.playing = playing;
            invalidate();
        }
    }

    /** Panel-derived colours; contrast handled by the caller. */
    public void setColors(int wheel, int center, int label, int ringStroke) {
        wheelColor = wheel;
        centerColor = center;
        labelColor = label;
        ringStrokeColor = ringStroke;
        invalidate();
    }

    private float centerX() {
        return getWidth() / 2f;
    }

    private float centerY() {
        return getHeight() / 2f;
    }

    private float radius() {
        return Math.min(getWidth(), getHeight()) / 2f;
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
        // Wheel ring with a soft edge.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(wheelColor);
        paint.setShadowLayer(r * 0.045f, 0f, r * 0.02f, 0x55000000);
        canvas.drawCircle(cx, cy, r * 0.985f, paint);
        paint.clearShadowLayer();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, r * 0.008f));
        paint.setColor(ringStrokeColor);
        canvas.drawCircle(cx, cy, r * 0.985f, paint);
        canvas.drawCircle(cx, cy, r * 0.40f, paint);

        // Centre button.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(centerColor);
        paint.setShadowLayer(r * 0.03f, 0f, r * 0.012f, 0x44000000);
        canvas.drawCircle(cx, cy, r * 0.385f, paint);
        paint.clearShadowLayer();
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(ringStrokeColor);
        canvas.drawCircle(cx, cy, r * 0.385f, paint);

        // Zone labels / glyphs on the ring (mid-ring radius).
        float zoneR = r * 0.69f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(labelColor);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(r * 0.115f);
        canvas.drawText("MENU", cx, cy - zoneR + r * 0.04f, paint);
        paint.setTypeface(null);
        drawSkipGlyph(canvas, cx - zoneR, cy, r * 0.11f, false);
        drawSkipGlyph(canvas, cx + zoneR, cy, r * 0.11f, true);
        drawPlayPauseGlyph(canvas, cx, cy + zoneR, r * 0.11f);
    }

    /** |◀◀ or ▶▶| drawn with paths (no emoji font). */
    private void drawSkipGlyph(Canvas canvas, float cx, float cy,
                               float size, boolean next) {
        float dir = next ? 1f : -1f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(labelColor);
        // Bar on the outer side.
        float barX = cx + dir * size * 1.05f;
        canvas.drawRect(barX - size * 0.16f, cy - size * 0.85f,
                barX + size * 0.16f, cy + size * 0.85f, paint);
        for (int i = 0; i < 2; i++) {
            float tipX = cx + dir * size * (0.75f - i * 0.85f);
            float baseX = tipX - dir * size * 0.85f;
            path.reset();
            path.moveTo(tipX, cy);
            path.lineTo(baseX, cy - size * 0.85f);
            path.lineTo(baseX, cy + size * 0.85f);
            path.close();
            canvas.drawPath(path, paint);
        }
    }

    private void drawPlayPauseGlyph(Canvas canvas, float cx, float cy,
                                    float size) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(labelColor);
        if (playing) {
            canvas.drawRect(cx - size * 0.75f, cy - size * 0.85f,
                    cx - size * 0.25f, cy + size * 0.85f, paint);
            canvas.drawRect(cx + size * 0.25f, cy - size * 0.85f,
                    cx + size * 0.75f, cy + size * 0.85f, paint);
        } else {
            path.reset();
            path.moveTo(cx - size * 0.55f, cy - size * 0.9f);
            path.lineTo(cx + size * 0.85f, cy);
            path.lineTo(cx - size * 0.55f, cy + size * 0.9f);
            path.close();
            canvas.drawPath(path, paint);
        }
    }

    private float angleOf(float x, float y) {
        return (float) Math.toDegrees(
                Math.atan2(y - centerY(), x - centerX()));
    }

    private float distanceFromCenter(float x, float y) {
        float dx = x - centerX();
        float dy = y - centerY();
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        float x = ev.getX();
        float y = ev.getY();
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = x;
                downY = y;
                downTime = ev.getEventTime();
                lastAngle = angleOf(x, y);
                accumulated = 0f;
                totalRotation = 0f;
                rotating = false;
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dist = distanceFromCenter(x, y);
                float r = radius();
                // Rotation only from the ring, not the centre.
                if (dist > r * 0.42f && dist < r * 1.15f) {
                    float angle = angleOf(x, y);
                    float delta = angle - lastAngle;
                    while (delta > 180f) {
                        delta -= 360f;
                    }
                    while (delta < -180f) {
                        delta += 360f;
                    }
                    lastAngle = angle;
                    totalRotation += delta;
                    if (!rotating
                            && Math.abs(totalRotation) > ROTATE_LOCK_DEGREES) {
                        rotating = true;
                        accumulated = totalRotation;
                    } else if (rotating) {
                        accumulated += delta;
                    }
                    if (rotating) {
                        while (accumulated >= STEP_DEGREES) {
                            accumulated -= STEP_DEGREES;
                            fireStep(1);
                        }
                        while (accumulated <= -STEP_DEGREES) {
                            accumulated += STEP_DEGREES;
                            fireStep(-1);
                        }
                    }
                } else {
                    lastAngle = angleOf(x, y);
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (!rotating && listener != null
                        && ev.getEventTime() - downTime < 600) {
                    float move = (float) Math.hypot(x - downX, y - downY);
                    float r = radius();
                    if (move < r * 0.22f) {
                        fireTap(x, y);
                    }
                }
                rotating = false;
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                rotating = false;
                return true;
            default:
                return super.onTouchEvent(ev);
        }
    }

    private void fireStep(int direction) {
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if (listener != null) {
            listener.onRotateStep(direction);
        }
    }

    private void fireTap(float x, float y) {
        float dist = distanceFromCenter(x, y);
        float r = radius();
        if (dist <= r * 0.40f) {
            listener.onPlayPause();
            return;
        }
        if (dist > r * 1.05f) {
            return;
        }
        float angle = angleOf(x, y); // -180..180, 0 = right, -90 = top
        if (angle >= -135f && angle < -45f) {
            listener.onMenu();
        } else if (angle >= -45f && angle < 45f) {
            listener.onNext();
        } else if (angle >= 45f && angle < 135f) {
            listener.onPlayPause();
        } else {
            listener.onPrevious();
        }
    }
}
