package com.dsh.cipreader;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/**
 * 首页趋势曲线（自绘，无 WebGL）：
 * 双线折线 —— 功率%（左轴固定 0–100）/ 流水线速度 m/min（右轴自动量程），
 * 浅灰网格 + mm:ss 时间轴，环形缓冲 180 点。
 * 性能：数据由采集线程（1–10s 一次）驱动，仅在新增点时整体重绘；
 * 网格与量程随尺寸/量程变化才重算，无逐帧动画、无逐行模糊。
 */
public final class TrendView extends View {
    public static final int MAX_POINTS = 180;

    private static final int COLOR_POWER = 0xFF0284C7;
    private static final int COLOR_SPEED = 0xFF0EA5E9;
    private static final int COLOR_GRID = 0xFFE2E8F0;
    private static final int COLOR_LABEL = 0xFF6E6E73;

    private final float[] power = new float[MAX_POINTS];
    private final float[] speed = new float[MAX_POINTS];
    private int count;
    private int intervalSec = 2;

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path linePath = new Path();
    private final Path fillPath = new Path();

    private float pl;
    private float pr;
    private float pt;
    private float pb;
    private float maxSpeed = 20f;

    public TrendView(Context context, AttributeSet attrs) {
        super(context, attrs);
        float density = context.getResources().getDisplayMetrics().density;
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f * density);
        gridPaint.setColor(COLOR_GRID);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2f * density);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        labelPaint.setTextSize(11f * density);
        labelPaint.setColor(COLOR_LABEL);
        dotRing.setStyle(Paint.Style.STROKE);
        dotRing.setStrokeWidth(1.5f * density);
        dotRing.setColor(Color.WHITE);
    }

    public void setIntervalSec(int sec) {
        if (sec > 0) intervalSec = sec;
        invalidate();
    }

    public void addPoint(float p, float s) {
        if (count == MAX_POINTS) {
            System.arraycopy(power, 1, power, 0, MAX_POINTS - 1);
            System.arraycopy(speed, 1, speed, 0, MAX_POINTS - 1);
            count = MAX_POINTS - 1;
        }
        power[count] = Math.max(0f, Math.min(100f, p));
        speed[count] = Math.max(0f, s);
        count++;
        recomputeScale();
        invalidate();
    }

    public void clear() {
        count = 0;
        maxSpeed = 20f;
        invalidate();
    }

    public int count() {
        return count;
    }

    private void recomputeScale() {
        float max = 0f;
        for (int i = 0; i < count; i++) max = Math.max(max, speed[i]);
        maxSpeed = Math.max(20f, (float) (Math.ceil(max * 1.2f / 20f) * 20f));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        pl = 40f * density;
        pr = 42f * density;
        pt = 14f * density;
        pb = 24f * density;
        float w = getWidth();
        float h = getHeight();
        float innerW = Math.max(1f, w - pl - pr);
        float innerH = Math.max(1f, h - pt - pb);
        float bottom = pt + innerH;

        // ---- 网格（5×5）----
        float[] ys = new float[5];
        for (int i = 0; i < 5; i++) {
            float y = pt + innerH * i / 4f;
            ys[i] = y;
            canvas.drawLine(pl, y, w - pr, y, gridPaint);
            labelPaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(String.valueOf(100 - i * 25), pl - 6f * density,
                    y + 4f * density, labelPaint);
            labelPaint.setColor(COLOR_SPEED);
            labelPaint.setTextAlign(Paint.Align.LEFT);
            int rightLabel = Math.round(maxSpeed * (4 - i) / 4f);
            canvas.drawText(String.valueOf(rightLabel), w - pr + 6f * density,
                    y + 4f * density, labelPaint);
            labelPaint.setColor(COLOR_LABEL);
        }
        DashPathEffect dash = new DashPathEffect(new float[]{3f * density, 4f * density}, 0);
        for (int i = 0; i < 5; i++) {
            float x = pl + innerW * i / 4f;
            gridPaint.setPathEffect(i == 0 || i == 4 ? null : dash);
            canvas.drawLine(x, pt, x, bottom, gridPaint);
            // 时间轴 mm:ss：自右向左按采样间隔回推
            int secBack = Math.round((4 - i) * (count - 1) * intervalSec / 4f);
            if (count >= 2 && secBack >= 0) {
                labelPaint.setTextAlign(i == 0 ? Paint.Align.LEFT
                        : i == 4 ? Paint.Align.RIGHT : Paint.Align.CENTER);
                canvas.drawText(Ui.mmss(secBack), x, bottom + 14f * density, labelPaint);
            }
        }
        gridPaint.setPathEffect(null);

        // ---- 轴单位 ----
        labelPaint.setTextAlign(Paint.Align.RIGHT);
        labelPaint.setColor(COLOR_LABEL);
        canvas.drawText("%", pl - 6f * density, pt - 5f * density, labelPaint);
        labelPaint.setTextAlign(Paint.Align.LEFT);
        labelPaint.setColor(COLOR_SPEED);
        canvas.drawText("m/min", w - pr + 6f * density, pt - 5f * density, labelPaint);
        labelPaint.setColor(COLOR_LABEL);

        if (count < 2) {
            labelPaint.setTextAlign(Paint.Align.CENTER);
            labelPaint.setTextSize(14f * density);
            canvas.drawText("暂无数据", w / 2f, h / 2f, labelPaint);
            labelPaint.setTextSize(11f * density);
            return;
        }

        drawSeries(canvas, power, true, COLOR_POWER, innerW, innerH, bottom, 0.14f);
        drawSeries(canvas, speed, false, COLOR_SPEED, innerW, innerH, bottom, 0.12f);

        // 末点
        float lastX = pl + innerW;
        float py = bottom - (power[count - 1] / 100f) * innerH;
        float sy = bottom - (Math.min(maxSpeed, speed[count - 1]) / maxSpeed) * innerH;
        dotPaint.setColor(COLOR_POWER);
        canvas.drawCircle(lastX, py, 3.5f * density, dotPaint);
        canvas.drawCircle(lastX, py, 3.5f * density, dotRing);
        dotPaint.setColor(COLOR_SPEED);
        canvas.drawCircle(lastX, sy, 3.5f * density, dotPaint);
        canvas.drawCircle(lastX, sy, 3.5f * density, dotRing);
    }

    private void drawSeries(Canvas canvas, float[] data, boolean isPower, int color,
                            float innerW, float innerH, float bottom, float fillPeak) {
        linePath.reset();
        for (int i = 0; i < count; i++) {
            float x = pl + (i / (float) (count - 1)) * innerW;
            float v = isPower ? Math.min(100f, data[i])
                    : Math.min(maxSpeed, data[i]);
            float y = bottom - (v / (isPower ? 100f : maxSpeed)) * innerH;
            if (i == 0) linePath.moveTo(x, y);
            else linePath.lineTo(x, y);
        }

        // 面积填充（顶部色 → 透明）
        fillPath.reset();
        fillPath.addPath(linePath);
        float lastX = pl + innerW;
        fillPath.lineTo(lastX, bottom);
        fillPath.lineTo(pl, bottom);
        fillPath.close();
        fillPaint.setShader(new LinearGradient(0, 0, 0, getHeight(),
                (color & 0x00FFFFFF) | ((int) (fillPeak * 255) << 24), 0x00000000,
                Shader.TileMode.CLAMP));
        canvas.drawPath(fillPath, fillPaint);
        fillPaint.setShader(null);

        linePaint.setColor(color);
        canvas.drawPath(linePath, linePaint);
    }
}
