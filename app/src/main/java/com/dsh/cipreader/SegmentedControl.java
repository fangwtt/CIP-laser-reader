package com.dsh.cipreader;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/** Four-segment iOS style control with a spring-driven selection pill. */
public final class SegmentedControl extends View {
    public interface Listener {
        void onSegmentSelected(int index);
    }

    private static final String[] LABELS = {"A", "B", "C", "D"};
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final SpringAnimator spring;
    private int selected;
    private int preview;
    private float center;
    private boolean dragging;
    private Listener listener;

    public SegmentedControl(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        float density = context.getResources().getDisplayMetrics().density;
        track.setColor((int) 0xFFE0FFFFFFL);
        pill.setColor((int) 0xFFF5FFFFFFL);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(Math.max(1f, density));
        border.setColor((int) 0xFFDCFFFFFFL);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(12f * density);
        text.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        // 阴影基色：深藏青 #0A1E3C（不是纯黑）
        pill.setShadowLayer(3f * density, 0f, 1.5f * density, 0x1F0A1E3C);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        spring = new SpringAnimator(value -> {
            center = value;
            invalidate();
        });
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public int getSelected() {
        return selected;
    }

    public void setSelected(int index, boolean notify) {
        if (index < 0 || index >= LABELS.length) return;
        selected = index;
        preview = index;
        spring.animateTo(centerFor(index));
        if (notify && listener != null) listener.onSegmentSelected(index);
    }

    private float segmentWidth() {
        return (getWidth() - getPaddingLeft() - getPaddingRight()) / (float) LABELS.length;
    }

    private float centerFor(int index) {
        return getPaddingLeft() + segmentWidth() * (index + 0.5f);
    }

    private int indexFor(float x) {
        float width = segmentWidth();
        if (width <= 0) return 0;
        return Math.max(0, Math.min(LABELS.length - 1,
                (int) ((x - getPaddingLeft()) / width)));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        center = centerFor(selected);
        spring.snapTo(center);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float width = segmentWidth();
        if (width <= 0) return;
        rect.set(0, 0, getWidth(), getHeight());
        canvas.drawRoundRect(rect, 12f * density, 12f * density, track);
        border.setColor((int) 0xFFC8FFFFFFL);
        canvas.drawRoundRect(rect, 12f * density, 12f * density, border);

        float pillWidth = width - 4f * density;
        pill.setColor((int) 0xFFF5FFFFFFL);
        RectF pillRect = new RectF(center - pillWidth / 2f, 2f * density,
                center + pillWidth / 2f, getHeight() - 2f * density);
        canvas.drawRoundRect(pillRect, 10f * density, 10f * density, pill);
        border.setColor((int) 0xFFDCFFFFFFL);
        canvas.drawRoundRect(pillRect, 10f * density, 10f * density, border);

        float baseline = (getHeight() - (text.ascent() + text.descent())) / 2f;
        for (int i = 0; i < LABELS.length; i++) {
            text.setColor(i == preview ? 0xFF1D1D1F : isEnabled() ? 0xFF6E6E73 : 0xFFA3ADBD);
            canvas.drawText(LABELS[i], centerFor(i), baseline, text);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = true;
                getParent().requestDisallowInterceptTouchEvent(true);
                updateTouch(event.getX());
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) updateTouch(event.getX());
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    dragging = false;
                    finish(indexFor(event.getX()));
                    performClick();
                }
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                preview = selected;
                spring.animateTo(centerFor(selected));
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void updateTouch(float x) {
        float min = centerFor(0);
        float max = centerFor(LABELS.length - 1);
        center = Math.max(min, Math.min(max, x));
        preview = indexFor(center);
        invalidate();
    }

    private void finish(int index) {
        selected = index;
        preview = index;
        spring.animateTo(centerFor(index));
        if (listener != null) listener.onSegmentSelected(index);
    }
}
