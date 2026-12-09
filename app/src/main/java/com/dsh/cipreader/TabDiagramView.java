package com.dsh.cipreader;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.View;

/**
 * 极耳示意图（Canvas 重绘，1:1 复刻 webapp 的 SVG）：
 * 两段式梯形（主体 + 防焊阶梯），13 个标注，标签旁显示当前 C/D 组已读值（未读 —）。
 * 白卡圆角 24、形状描边 #4CA1FF、标注文字 11sp。
 */
public final class TabDiagramView extends View {
    private static final int DIM = 0xFF64748B;
    private static final int MAIN = 0xFF4CA1FF;
    private static final int STEP = 0xFF0EA5E9;
    private static final int INK = 0xFF1D1D1F;
    private static final int AXIS = 0xFF94A3B8;
    private static final int VALUE_COLOR = 0xFF0284C7;

    private final Double[] values = new Double[13];
    private final Paint shapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private float s;

    public TabDiagramView(Context context, AttributeSet attrs) {
        super(context, attrs);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFFFFFFF);
        bg.setCornerRadius(dp(24));
        setBackground(bg);
        setPadding(Math.round(dp(14)), Math.round(dp(12)),
                Math.round(dp(14)), Math.round(dp(12)));
        shapePaint.setStyle(Paint.Style.STROKE);
        shapePaint.setStrokeJoin(Paint.Join.ROUND);
        dimPaint.setStyle(Paint.Style.STROKE);
        textPaint.setTextSize(11f * context.getResources().getDisplayMetrics().scaledDensity);
    }

    public void setValues(Double[] v) {
        int n = Math.min(values.length, v == null ? 0 : v.length);
        for (int i = 0; i < values.length; i++) {
            values[i] = i < n ? v[i] : null;
        }
        invalidate();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = Math.round(width * 420f / 760f);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float availW = getWidth() - getPaddingLeft() - getPaddingRight();
        float availH = getHeight() - getPaddingTop() - getPaddingBottom();
        s = Math.min(availW / 760f, availH / 420f);

        shapePaint.setStrokeWidth(Math.max(1f, 2f * dp(1f)));
        dimPaint.setStrokeWidth(Math.max(0.8f, 1f * dp(1f)));

        // 中心线
        dimPaint.setColor(AXIS);
        dimPaint.setPathEffect(new DashPathEffect(new float[]{4f * s, 5f * s}, 0));
        canvas.drawLine(x(380), y(60), x(380), y(360), dimPaint);
        dimPaint.setPathEffect(null);
        dimPaint.setColor(DIM);

        // 主体梯形
        drawPolygon(canvas, new float[]{250, 60, 510, 60, 620, 360, 140, 360},
                0x99E0F2FE, MAIN);
        // 防焊阶梯
        drawPolygon(canvas, new float[]{340, 170, 420, 170, 470, 230, 290, 230},
                0x99BAE6FD, STEP);

        // ---- 13 标注 ----
        dimV(canvas, 104, 60, 360, "H", 0, 140, true);
        dimH(canvas, 250, 510, 40, "N", 1, true, 0);
        dimH(canvas, 140, 620, 386, "M", 2, false, 0);
        dimV(canvas, 500, 170, 230, "Hs", 7, 470, false);
        dimH(canvas, 340, 420, 148, "Ns", 8, true, 8);
        dimH(canvas, 290, 380, 254, "Ms1", 9, false, 0);
        dimH(canvas, 380, 470, 254, "Ms2", 10, false, 0);
        corner(canvas, 250, 60, 220, 88, false, "Rt1", 3);
        corner(canvas, 510, 60, 540, 88, true, "Rt2", 4);
        corner(canvas, 140, 360, 112, 332, false, "Rb1", 5);
        corner(canvas, 620, 360, 648, 332, true, "Rb2", 6);
        corner(canvas, 340, 170, 308, 198, false, "Rs1", 11);
        corner(canvas, 420, 170, 452, 198, true, "Rs2", 12);
    }

    private float x(float v) {
        return getPaddingLeft() + v * s
                + (getWidth() - getPaddingLeft() - getPaddingRight() - 760f * s) / 2f;
    }

    private float y(float v) {
        return getPaddingTop() + v * s
                + (getHeight() - getPaddingTop() - getPaddingBottom() - 420f * s) / 2f;
    }

    private void drawPolygon(Canvas canvas, float[] xy, int fillArgb, int strokeColor) {
        path.reset();
        path.moveTo(x(xy[0]), y(xy[1]));
        for (int i = 2; i + 1 < xy.length; i += 2) {
            path.lineTo(x(xy[i]), y(xy[i + 1]));
        }
        path.close();
        shapePaint.setStyle(Paint.Style.FILL);
        shapePaint.setColor(fillArgb);
        canvas.drawPath(path, shapePaint);
        shapePaint.setStyle(Paint.Style.STROKE);
        shapePaint.setColor(strokeColor);
        shapePaint.setStrokeWidth(Math.max(1f, 2f * dp(1f)));
        canvas.drawPath(path, shapePaint);
    }

    private void tick(Canvas canvas, float cx, float cy) {
        dimPaint.setColor(DIM);
        canvas.drawLine(x(cx - 4), y(cy - 6), x(cx + 4), y(cy + 6), dimPaint);
        canvas.drawLine(x(cx - 4), y(cy + 6), x(cx + 4), y(cy - 6), dimPaint);
    }

    private void dimH(Canvas canvas, float x1, float x2, float yy, String label,
                      int slot, boolean above, float offset) {
        dimPaint.setColor(DIM);
        canvas.drawLine(x(x1), y(yy), x(x2), y(yy), dimPaint);
        tick(canvas, x1, yy);
        tick(canvas, x2, yy);
        float mid = (x(x1) + x(x2)) / 2f;
        drawLabel(canvas, mid + offset * s, above ? y(yy) - 10f * s : y(yy) + 16f * s,
                label, slot, Paint.Align.CENTER);
    }

    private void dimV(Canvas canvas, float xx, float y1, float y2, String label,
                      int slot, float extX, boolean alignLeft) {
        dimPaint.setColor(DIM);
        canvas.drawLine(x(xx), y(y1), x(xx), y(y2), dimPaint);
        tick(canvas, xx, y1);
        tick(canvas, xx, y2);
        dimPaint.setPathEffect(new DashPathEffect(new float[]{2f * s, 3f * s}, 0));
        canvas.drawLine(x(xx), y(y1), x(extX), y(y1), dimPaint);
        canvas.drawLine(x(xx), y(y2), x(extX), y(y2), dimPaint);
        dimPaint.setPathEffect(null);
        float mid = (y(y1) + y(y2)) / 2f;
        drawLabel(canvas, alignLeft ? x(xx) + 8f * s : x(xx) - 8f * s, mid + 4f * s,
                label, slot, alignLeft ? Paint.Align.LEFT : Paint.Align.RIGHT);
    }

    private void corner(Canvas canvas, float cx, float cy, float tx, float ty,
                        boolean anchorStart, String label, int slot) {
        dimPaint.setColor(MAIN);
        canvas.drawCircle(x(cx), y(cy), 2.5f * s, dimPaint);
        dimPaint.setColor(DIM);
        canvas.drawLine(x(cx), y(cy), x(tx), y(ty), dimPaint);
        drawLabel(canvas, anchorStart ? x(tx) + 5f * s : x(tx) - 5f * s, y(ty) + 4f * s,
                label, slot, anchorStart ? Paint.Align.LEFT : Paint.Align.RIGHT);
    }

    /** 标注 = 标签（11sp 深色）+ 值（蓝色，未读 —）。 */
    private void drawLabel(Canvas canvas, float tx, float ty, String label,
                           int slot, Paint.Align align) {
        textPaint.setTextAlign(align);
        textPaint.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        textPaint.setColor(INK);
        float labelW = textPaint.measureText(label + " ");
        float startX = align == Paint.Align.CENTER ? tx - labelW / 2f
                : align == Paint.Align.RIGHT ? tx - labelW : tx;
        canvas.drawText(label, startX, ty, textPaint);
        String value = Ui.trimNum(values[slot]);
        textPaint.setColor(VALUE_COLOR);
        canvas.drawText(value, startX + textPaint.measureText(label) + 4f * s, ty, textPaint);
        textPaint.setTypeface(android.graphics.Typeface.DEFAULT);
    }
}
