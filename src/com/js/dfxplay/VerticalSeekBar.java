package com.js.dfxplay;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/**
 * Minimal vertical slider for the 10-band EQ. Value range is
 * -12..+12 dB in 0.5 dB steps; center (0 dB) is marked.
 */
public class VerticalSeekBar extends View {
    public interface OnValueChangeListener {
        void onValueChanged(VerticalSeekBar bar, float valueDb, boolean fromUser);
    }

    private static final int COLOR_TRACK = 0xFF3A3B3F;
    private static final int COLOR_FILL = 0xFF35B5A5;
    private static final int COLOR_THUMB = 0xFFE8E8E8;
    private static final int COLOR_CENTER = 0xFF9AA0A6;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float valueDb = 0f;
    private OnValueChangeListener listener;

    public VerticalSeekBar(Context context) {
        super(context);
        setMinimumWidth(dp(40));
        setMinimumHeight(dp(160));
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    public void setOnValueChangeListener(OnValueChangeListener listener) {
        this.listener = listener;
    }

    public float getValueDb() {
        return valueDb;
    }

    public void setValueDb(float valueDb) {
        setValueDbInternal(valueDb, false);
    }

    private void setValueDbInternal(float v, boolean fromUser) {
        float clamped = Math.max(-12f, Math.min(12f, Math.round(v * 2f) / 2f));
        if (clamped != valueDb) {
            valueDb = clamped;
            invalidate();
            if (listener != null) {
                listener.onValueChanged(this, valueDb, fromUser);
            }
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = resolveSize(dp(44), widthSpec);
        int h = resolveSize(dp(180), heightSpec);
        setMeasuredDimension(w, h);
    }

    private float trackTop() {
        return dp(14);
    }

    private float trackBottom() {
        return getHeight() - dp(14);
    }

    private float yForValue(float v) {
        float t = (v + 12f) / 24f; // 0 bottom .. 1 top
        return trackBottom() - t * (trackBottom() - trackTop());
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float top = trackTop();
        float bottom = trackBottom();
        float centerY = yForValue(0f);
        float valueY = yForValue(valueDb);

        paint.setStrokeCap(Paint.Cap.ROUND);
        // Track
        paint.setColor(COLOR_TRACK);
        paint.setStrokeWidth(dp(4));
        canvas.drawLine(cx, top, cx, bottom, paint);
        // Fill from center to value
        paint.setColor(COLOR_FILL);
        canvas.drawLine(cx, centerY, cx, valueY, paint);
        // Center tick
        paint.setColor(COLOR_CENTER);
        paint.setStrokeWidth(dp(2));
        canvas.drawLine(cx - dp(8), centerY, cx + dp(8), centerY, paint);
        // Thumb
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(COLOR_THUMB);
        canvas.drawCircle(cx, valueY, dp(9), paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE: {
                float y = Math.max(trackTop(), Math.min(trackBottom(), event.getY()));
                float t = (trackBottom() - y) / (trackBottom() - trackTop());
                setValueDbInternal(t * 24f - 12f, true);
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                performClick();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
