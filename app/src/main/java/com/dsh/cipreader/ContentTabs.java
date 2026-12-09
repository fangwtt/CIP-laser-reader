package com.dsh.cipreader;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 软件六页签条：横向滚动 + 白色玻璃指示块（跟手 + 弹簧归位）+ 右端渐隐。
 * 指示块宽 = 文字宽 + 16dp，选中文字 text_primary semibold。
 */
public final class ContentTabs extends HorizontalScrollView {
    public interface Listener {
        void onTabSelected(int index);
    }

    private final LinearLayout host;
    private final List<TextView> tabs = new ArrayList<>();
    private final Paint pillFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pillRect = new RectF();
    private final SpringAnimator spring;
    private final float density;
    private int selected;
    private int preview;
    private float indicatorCenter;
    private boolean dragging;
    private float downX;
    private float downY;
    private Listener listener;

    public ContentTabs(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        setHorizontalScrollBarEnabled(false);
        setFillViewport(false);
        setClipToPadding(false);
        host = new LinearLayout(context);
        host.setOrientation(LinearLayout.HORIZONTAL);
        host.setGravity(Gravity.CENTER_VERTICAL);
        addView(host, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        pillFill.setColor((int) 0xFFF5FFFFFFL);
        pillFill.setShadowLayer(2.5f * density, 0f, 1.2f * density, 0x1F0A1E3C);
        pillStroke.setStyle(Paint.Style.STROKE);
        pillStroke.setStrokeWidth(Math.max(1f, density));
        pillStroke.setColor((int) 0xFFDCFFFFFFL);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        setClickable(true);
        spring = new SpringAnimator(value -> {
            indicatorCenter = value;
            preview = indexForCenter(value);
            invalidate();
        });
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setTabs(String[] labels) {
        host.removeAllViews();
        tabs.clear();
        for (int i = 0; i < labels.length; i++) {
            TextView tv = new TextView(getContext());
            tv.setText(labels[i]);
            tv.setTextSize(12);
            tv.setGravity(Gravity.CENTER);
            tv.setMinWidth(Math.round(64 * density));
            tv.setIncludeFontPadding(false);
            int padH = Math.round(8 * density);
            tv.setPadding(padH, 0, padH, 0);
            tv.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, Math.round(36 * density)));
            host.addView(tv);
            tabs.add(tv);
        }
        selected = 0;
        preview = 0;
        updateLabelStyle();
    }

    public int getSelected() {
        return selected;
    }

    public void setSelected(int index, boolean notify) {
        if (index < 0 || index >= tabs.size()) return;
        selected = index;
        preview = index;
        updateLabelStyle();
        animateTo(centerFor(index));
        ensureVisible(index);
        if (notify && listener != null) listener.onTabSelected(index);
    }

    private void updateLabelStyle() {
        for (int i = 0; i < tabs.size(); i++) {
            TextView tv = tabs.get(i);
            if (i == selected) {
                tv.setTextColor(isEnabled() ? 0xFF1D1D1F : 0xFFA3ADBD);
                tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            } else {
                tv.setTextColor(isEnabled() ? 0xFF6E6E73 : 0xFFA3ADBD);
                tv.setTypeface(Typeface.DEFAULT);
            }
        }
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        updateLabelStyle();
        invalidate();
    }

    private void ensureVisible(int index) {
        TextView tv = tabs.get(index);
        int cx = tv.getLeft() + tv.getWidth() / 2;
        int target = Math.max(0, Math.min(host.getWidth() - getWidth(), cx - getWidth() / 2));
        smoothScrollTo(target, 0);
    }

    private float centerFor(int index) {
        if (index < 0 || index >= tabs.size()) return indicatorCenter;
        TextView tv = tabs.get(index);
        return tv.getLeft() + tv.getWidth() / 2f;
    }

    private int indexForCenter(float center) {
        if (tabs.isEmpty()) return 0;
        int best = 0;
        float bestDist = Float.MAX_VALUE;
        for (int i = 0; i < tabs.size(); i++) {
            float d = Math.abs(center - centerFor(i));
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        return best;
    }

    private void animateTo(float target) {
        spring.animateTo(target);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        indicatorCenter = centerFor(selected);
        spring.snapTo(indicatorCenter);
        invalidate();
    }

    @Override
    protected void onScrollChanged(int l, int t, int oldl, int oldt) {
        super.onScrollChanged(l, t, oldl, oldt);
        invalidate();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        // 指示块（内容坐标系 → 视图坐标）
        if (!tabs.isEmpty() && indicatorCenter > 0) {
            TextView tv = tabs.get(Math.max(0, Math.min(tabs.size() - 1, preview)));
            float textWidth = tv.getPaint() == null ? 0 : tv.getPaint().measureText(
                    tv.getText().toString());
            float pillW = textWidth + 16f * density;
            float top = (getHeight() - 32f * density) / 2f;
            float bottom = top + 32f * density;
            float center = indicatorCenter - getScrollX();
            float minC = centerFor(0) - getScrollX();
            float maxC = centerFor(tabs.size() - 1) - getScrollX();
            center = Math.max(minC, Math.min(maxC, center));
            pillRect.set(center - pillW / 2f, top, center + pillW / 2f, bottom);
            float radius = pillRect.height() / 2f;
            canvas.drawRoundRect(pillRect, radius, radius, pillFill);
            canvas.drawRoundRect(pillRect, radius, radius, pillStroke);
        }
        super.dispatchDraw(canvas);

        // 右端 24dp 渐隐
        int width = getWidth();
        boolean canRight = getScrollX() + width < host.getWidth() - 1;
        boolean canLeft = getScrollX() > 0;
        if (canRight) {
            float fadeW = 24f * density;
            fade.setShader(new LinearGradient(width - fadeW, 0, width, 0,
                    new int[]{Color.argb(0, 246, 250, 255), Color.argb(255, 246, 250, 255)},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(width - fadeW, 0, width, getHeight(), fade);
        }
        if (canLeft) {
            float fadeW = 24f * density;
            fade.setShader(new LinearGradient(0, 0, fadeW, 0,
                    new int[]{Color.argb(255, 246, 250, 255), Color.argb(0, 246, 250, 255)},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, fadeW, getHeight(), fade);
        }
    }

    private boolean isOnIndicator(float xView) {
        if (indicatorCenter <= 0 || pillRect.isEmpty()) return false;
        return xView >= pillRect.left - 8f * density && xView <= pillRect.right + 8f * density;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                dragging = isOnIndicator(event.getX());
                if (dragging) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                    updateIndicator(event.getX() + getScrollX());
                    return true;
                }
                return super.onTouchEvent(event);
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    updateIndicator(event.getX() + getScrollX());
                    return true;
                }
                return super.onTouchEvent(event);
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    dragging = false;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    int index = indexForCenter(event.getX() + getScrollX());
                    setSelected(index, true);
                    performClick();
                    return true;
                }
                if (Math.abs(event.getX() - downX) < 6f * density
                        && Math.abs(event.getY() - downY) < 6f * density) {
                    int index = indexForCenter(event.getX() + getScrollX());
                    if (index != selected) {
                        setSelected(index, true);
                        performClick();
                        return true;
                    }
                }
                return super.onTouchEvent(event);
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    dragging = false;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    animateTo(centerFor(selected));
                    preview = selected;
                    updateLabelStyle();
                    invalidate();
                    return true;
                }
                return super.onTouchEvent(event);
            default:
                return super.onTouchEvent(event);
        }
    }

    private void updateIndicator(float xContent) {
        float min = centerFor(0);
        float max = centerFor(tabs.size() - 1);
        indicatorCenter = Math.max(min, Math.min(max, xContent));
        preview = indexForCenter(indicatorCenter);
        updateLabelStyle();
        invalidate();
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }
}
