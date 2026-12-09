package com.dsh.cipreader;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/** Three-item bottom bar whose selection pill follows the finger while dragging. */
public final class SlidingTabBar extends View {
    public interface Listener {
        void onTabSelected(int index);
    }

    private static final int COUNT = 3;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pill = new RectF();
    private final String[] labels = {"主页", "读写", "设置"};
    private final Drawable[] icons = new Drawable[COUNT];

    private int selected = 0;
    private int preview = 0;
    private float indicatorCenter;
    private boolean dragging;
    private float downX;
    private Listener listener;
    private final SpringAnimator spring;

    public SlidingTabBar(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        setFocusable(true);
        icons[0] = context.getDrawable(R.drawable.ic_tab_home);
        icons[1] = context.getDrawable(R.drawable.ic_tab_data);
        icons[2] = context.getDrawable(R.drawable.ic_tab_settings);
        float density = context.getResources().getDisplayMetrics().density;
        textPaint.setTextSize(10f * density);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        fill.setColor(0xEBFFFFFF);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1f, density));
        stroke.setColor((int) 0xFFC8FFFFFFL);
        fill.setShadowLayer(7f * density, 0f, 3f * density, 0x1F0A1E3C);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        spring = new SpringAnimator(value -> {
            indicatorCenter = value;
            preview = indexFor(value);
            invalidate();
        });
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setSelectedTab(int index) {
        if (index < 0 || index >= COUNT) return;
        selected = index;
        preview = index;
        animateTo(centerFor(index));
    }

    private float tabWidth() {
        return (getWidth() - getPaddingLeft() - getPaddingRight()) / (float) COUNT;
    }

    private float centerFor(int index) {
        return getPaddingLeft() + tabWidth() * (index + 0.5f);
    }

    private int indexFor(float x) {
        float width = tabWidth();
        if (width <= 0) return 0;
        int index = (int) ((x - getPaddingLeft()) / width);
        return Math.max(0, Math.min(COUNT - 1, index));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        indicatorCenter = centerFor(selected);
        spring.snapTo(indicatorCenter);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float width = tabWidth();
        if (width <= 0) return;
        if (indicatorCenter == 0f) indicatorCenter = centerFor(selected);

        float pillWidth = width - 10f * density;
        float top = 5f * density;
        float bottom = getHeight() - 5f * density;
        float center = Math.max(centerFor(0), Math.min(centerFor(COUNT - 1), indicatorCenter));
        pill.set(center - pillWidth / 2f, top, center + pillWidth / 2f, bottom);
        fill.setColor(0xEBFFFFFF);
        canvas.drawRoundRect(pill, 18f * density, 18f * density, fill);
        stroke.setColor((int) 0xFFDCFFFFFFL);
        canvas.drawRoundRect(pill, 18f * density, 18f * density, stroke);

        for (int i = 0; i < COUNT; i++) {
            float cx = centerFor(i);
            int color = (i == preview) ? 0xFF3291FF : isEnabled() ? 0xFF6E6E73 : 0xFFA3ADBD;
            Drawable icon = icons[i];
            if (icon != null) {
                int size = Math.round(20f * density);
                icon.setBounds(Math.round(cx - size / 2f),
                        Math.round(8f * density),
                        Math.round(cx + size / 2f),
                        Math.round(8f * density) + size);
                icon.setTint(color);
                icon.draw(canvas);
            }
            textPaint.setColor(color);
            canvas.drawText(labels[i], cx,
                    getHeight() - 9f * density, textPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = true;
                downX = event.getX();
                getParent().requestDisallowInterceptTouchEvent(true);
                updateIndicator(event.getX());
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) updateIndicator(event.getX());
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    dragging = false;
                    int next = indexFor(event.getX());
                    if (Math.abs(event.getX() - downX) < getResources()
                            .getDisplayMetrics().density * 4f) {
                        next = indexFor(event.getX());
                    }
                    finishSelection(next);
                    performClick();
                }
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                getParent().requestDisallowInterceptTouchEvent(false);
                animateTo(centerFor(selected));
                preview = selected;
                invalidate();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void updateIndicator(float x) {
        float min = centerFor(0);
        float max = centerFor(COUNT - 1);
        indicatorCenter = Math.max(min, Math.min(max, x));
        preview = indexFor(indicatorCenter);
        invalidate();
    }

    private void finishSelection(int index) {
        selected = index;
        preview = index;
        animateTo(centerFor(index));
        if (listener != null) listener.onTabSelected(index);
    }

    private void animateTo(float target) {
        spring.animateTo(target);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }
}
