package com.dsh.cipreader;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * 浅冷蓝玻璃表面（DESIGN-UI §2.1 / §2.2 双配方）：
 * 液态玻璃 = 玻璃体 + 顶部高光带 + 亮描边 + 冷蓝折射暗边 + 左上镜面光斑；
 * 小米磨砂 = 均匀霜白（无高光/无光斑/无暗边）+ 0.5dp 细描边；
 * 亚克力 = 更实的白 + 极淡颗粒；纯色 = 不透明白。
 * 阴影由 View elevation 提供（GlassTheme.setDepth），不在这里绘制。
 */
public final class GlassDrawable extends Drawable {
    public static final int STYLE_CARD = 0;
    public static final int STYLE_INPUT = 1;
    public static final int STYLE_SECONDARY = 2;
    public static final int STYLE_PRIMARY = 3;
    public static final int STYLE_ACCENT = 4;
    public static final int STYLE_BAR = 5;
    public static final int STYLE_SHEET = 6;
    public static final int STYLE_DIALOG = 7;
    public static final int STYLE_INDICATOR = 8;
    public static final int STYLE_TABLE_HEAD = 9;
    public static final int STYLE_TABLE_BODY = 10;
    public static final int STYLE_CHIP = 11;

    /** 折射暗边 / 阴影统一使用冷蓝系 */
    private static final int EDGE_BLUE = 0xFF2F6BB4;
    private static final int RIM_WHITE = 0xFFFFFFFF;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint overlay = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path clip = new Path();

    private final int style;
    private final int mode;
    private final float concentration;
    private final float radius;

    public GlassDrawable(int style, int mode, float concentration, float radius) {
        this.style = style;
        this.mode = mode;
        this.concentration = Math.max(0f, Math.min(1f, concentration));
        this.radius = radius;
    }

    @Override
    public void draw(Canvas canvas) {
        RectF r = rect;
        r.set(getBounds());
        if (r.isEmpty()) return;
        float rad = Math.min(radius, Math.min(r.width(), r.height()) / 2f);
        float density = 1f; // radius/insets are already in px by callers

        clip.reset();
        clip.addRoundRect(r, rad, rad, Path.Direction.CW);
        int save = canvas.save();
        canvas.clipPath(clip);

        if (mode == GlassTheme.MODE_FROSTED) {
            drawFrosted(canvas, r, rad);
        } else if (mode == GlassTheme.MODE_SOLID) {
            drawSolid(canvas, r, rad);
        } else {
            drawLiquid(canvas, r, rad, density);
        }
        if (mode == GlassTheme.MODE_ACRYLIC) {
            drawGrain(canvas, r);
        }
        canvas.restoreToCount(save);

        drawRim(canvas, r, rad);
    }

    /** §2.1 液态玻璃七层配方（阴影走 elevation）。 */
    private void drawLiquid(Canvas canvas, RectF r, float rad, float density) {
        if (style == STYLE_PRIMARY || style == STYLE_ACCENT) {
            // 主按钮：不透明蓝渐变 + 顶部白 @18% + 底部 accent_dark @25%
            fill.setShader(new LinearGradient(r.left, r.top, r.left, r.bottom,
                    0xFF4CA1FF, 0xFF3291FF, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(r, rad, rad, fill);
            drawBand(canvas, r, rad, 0.3f, 0.18f);
            drawBottomEdge(canvas, r, rad, 1f * density, 0xFF0060DF, 0.25f);
            return;
        }

        // 玻璃体
        fill.setShader(null);
        fill.setColor(Color.argb(bodyAlpha(), 253, 253, 254));
        canvas.drawRoundRect(r, rad, rad, fill);

        boolean highlight = style == STYLE_CARD || style == STYLE_SECONDARY
                || style == STYLE_BAR || style == STYLE_TABLE_HEAD
                || style == STYLE_TABLE_BODY || style == STYLE_INDICATOR
                || style == STYLE_SHEET || style == STYLE_DIALOG;
        boolean specular = style == STYLE_CARD || style == STYLE_SECONDARY
                || style == STYLE_TABLE_BODY || style == STYLE_INDICATOR
                || style == STYLE_DIALOG;
        boolean bottom = style == STYLE_CARD || style == STYLE_SECONDARY
                || style == STYLE_TABLE_HEAD || style == STYLE_TABLE_BODY
                || style == STYLE_INDICATOR;

        if (highlight) {
            float extent = style == STYLE_BAR ? 0.2f : style == STYLE_SHEET
                    || style == STYLE_DIALOG ? 0.25f : style == STYLE_TABLE_HEAD
                    || style == STYLE_TABLE_BODY ? 0.25f : 0.3f;
            float peak = style == STYLE_BAR ? 0.40f : style == STYLE_TABLE_HEAD
                    || style == STYLE_TABLE_BODY ? 0.45f : style == STYLE_INDICATOR
                    ? 0.45f : style == STYLE_SHEET ? 0.50f : style == STYLE_DIALOG
                    ? 0.45f : 0.50f;
            drawBand(canvas, r, rad, extent, peak);
        }
        if (specular) {
            float cx = style == STYLE_TABLE_BODY ? 0.08f : style == STYLE_INDICATOR
                    ? 0.15f : style == STYLE_DIALOG ? 0.10f : style == STYLE_SECONDARY
                    ? 0.10f : 0.12f;
            float cy = style == STYLE_TABLE_BODY ? 0.12f : style == STYLE_INDICATOR
                    ? 0.22f : style == STYLE_DIALOG ? 0.15f : style == STYLE_SECONDARY
                    ? 0.18f : 0.20f;
            float radius = style == STYLE_TABLE_BODY ? 0.40f : style == STYLE_INDICATOR
                    ? 0.40f : style == STYLE_DIALOG ? 0.45f : style == STYLE_SECONDARY
                    ? 0.45f : 0.55f;
            float alpha = style == STYLE_TABLE_BODY ? 0.22f : style == STYLE_INDICATOR
                    ? 0.28f : style == STYLE_DIALOG ? 0.25f : style == STYLE_SECONDARY
                    ? 0.25f : 0.30f;
            drawSpecular(canvas, r, cx, cy, radius, alpha);
        }
        if (bottom) {
            float height = style == STYLE_TABLE_HEAD || style == STYLE_TABLE_BODY
                    || style == STYLE_INDICATOR ? 1.5f : 2f;
            float alpha = style == STYLE_TABLE_HEAD || style == STYLE_TABLE_BODY
                    || style == STYLE_INDICATOR ? 0.08f : 0.10f;
            drawBottomEdge(canvas, r, rad, height * density, EDGE_BLUE, alpha);
        }
    }

    /** §2.2 小米磨砂：均匀霜白，无高光/无光斑/无暗边。 */
    private void drawFrosted(Canvas canvas, RectF r, float rad) {
        if (style == STYLE_PRIMARY || style == STYLE_ACCENT) {
            // 主按钮与液态玻璃完全相同
            fill.setShader(new LinearGradient(r.left, r.top, r.left, r.bottom,
                    0xFF4CA1FF, 0xFF3291FF, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(r, rad, rad, fill);
            drawBand(canvas, r, rad, 0.3f, 0.18f);
            drawBottomEdge(canvas, r, rad, 1f, 0xFF0060DF, 0.25f);
            return;
        }
        fill.setShader(null);
        fill.setColor(Color.argb(frostAlpha(), 254, 254, 255));
        canvas.drawRoundRect(r, rad, rad, fill);
    }

    private void drawSolid(Canvas canvas, RectF r, float rad) {
        fill.setShader(null);
        if (style == STYLE_PRIMARY || style == STYLE_ACCENT) {
            fill.setColor(0xFF3291FF);
        } else {
            fill.setColor(0xFFFFFFFF);
        }
        canvas.drawRoundRect(r, rad, rad, fill);
    }

    private void drawRim(Canvas canvas, RectF r, float rad) {
        rim.setStyle(Paint.Style.STROKE);
        if (style == STYLE_PRIMARY || style == STYLE_ACCENT) {
            // 主按钮：内描边 1dp 白 @60
            rim.setStrokeWidth(1f);
            rim.setColor(Color.argb(153, 255, 255, 255));
            RectF inset = new RectF(r.left + 1f, r.top + 1f, r.right - 1f, r.bottom - 1f);
            canvas.drawRoundRect(inset, Math.max(1f, rad - 1f),
                    Math.max(1f, rad - 1f), rim);
            return;
        }
        if (style == STYLE_INPUT) {
            rim.setStrokeWidth(1f);
            rim.setColor(0xFFE3E9F5); // input_border
            canvas.drawRoundRect(r, rad, rad, rim);
            return;
        }
        if (mode == GlassTheme.MODE_FROSTED) {
            rim.setStrokeWidth(0.5f);
            rim.setColor(Color.argb(style == STYLE_BAR || style == STYLE_SHEET
                    || style == STYLE_DIALOG || style == STYLE_INDICATOR ? 179 : 153,
                    255, 255, 255));
            canvas.drawRoundRect(r, rad, rad, rim);
            return;
        }
        float alpha = rimAlpha();
        rim.setStrokeWidth(1f);
        rim.setColor(Color.argb(alpha, 255, 255, 255));
        canvas.drawRoundRect(r, rad, rad, rim);
    }

    private int rimAlpha() {
        switch (style) {
            case STYLE_CARD: return 215;
            case STYLE_BAR: return 230;
            case STYLE_SECONDARY: return 200;
            case STYLE_TABLE_HEAD:
            case STYLE_TABLE_BODY: return 200;
            case STYLE_INDICATOR: return 220;
            case STYLE_SHEET: return 225;
            case STYLE_DIALOG: return 220;
            case STYLE_CHIP: return 180;
            default: return 200;
        }
    }

    private int bodyAlpha() {
        int base;
        switch (style) {
            case STYLE_INPUT: base = 245; break;          // 96%
            case STYLE_BAR: base = 235; break;            // 92%
            case STYLE_TABLE_HEAD: base = 240; break;     // 94%
            case STYLE_TABLE_BODY: base = 230; break;     // 90%
            case STYLE_SECONDARY: base = 235; break;      // 92%
            case STYLE_INDICATOR: base = 245; break;      // 96%
            case STYLE_SHEET: base = 240; break;          // 94%
            case STYLE_DIALOG: base = 245; break;         // 96%
            case STYLE_CHIP: base = 224; break;           // 88%
            case STYLE_CARD:
            default: base = 219; break;                   // 86%
        }
        if (mode == GlassTheme.MODE_ACRYLIC) base = Math.min(250, base + 14);
        // 玻璃浓度滑杆：α 在 0.68–0.96 之间随浓度微调
        base = Math.round(base * (0.86f + 0.18f * concentration));
        return Math.max(173, Math.min(250, base));
    }

    private int frostAlpha() {
        int base;
        switch (style) {
            case STYLE_INPUT: base = 240; break;          // 94%
            case STYLE_BAR: base = 219; break;            // 86%
            case STYLE_TABLE_HEAD: base = 219; break;     // 86%
            case STYLE_TABLE_BODY: base = 204; break;     // 80%
            case STYLE_SECONDARY: base = 224; break;      // 88%
            case STYLE_INDICATOR: base = 229; break;      // 90%
            case STYLE_SHEET: base = 224; break;          // 88%
            case STYLE_DIALOG: base = 235; break;         // 92%
            case STYLE_CHIP: base = 209; break;           // 82%
            case STYLE_CARD:
            default: base = 199; break;                   // 78%
        }
        if (android.os.Build.VERSION.SDK_INT < 31) {
            // 无系统级模糊：降采样柔化 + 白透明度 +8% 补偿
            base = Math.min(250, base + 20);
        }
        base = Math.round(base * (0.86f + 0.18f * concentration));
        return Math.max(158, Math.min(250, base));
    }

    private void drawBand(Canvas canvas, RectF r, float rad, float extent, float peak) {
        float stop = r.height() * extent;
        overlay.setShader(new LinearGradient(r.left, r.top, r.left, r.top + stop,
                new int[]{Color.argb((int) (peak * 255), 255, 255, 255),
                        Color.argb(0, 255, 255, 255)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(r, rad, rad, overlay);
    }

    private void drawSpecular(Canvas canvas, RectF r, float cx, float cy,
                              float radiusFraction, float alpha) {
        float radius = Math.max(r.width(), r.height()) * radiusFraction;
        overlay.setShader(new RadialGradient(r.left + r.width() * cx, r.top + r.height() * cy,
                radius,
                new int[]{Color.argb((int) (alpha * 255), 255, 255, 255),
                        Color.argb(0, 255, 255, 255)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(r, overlay);
    }

    private void drawBottomEdge(Canvas canvas, RectF r, float rad,
                                float heightPx, int color, float alpha) {
        float top = r.bottom - heightPx;
        if (top <= r.top) top = r.top + 1;
        overlay.setShader(new LinearGradient(r.left, top, r.left, r.bottom,
                new int[]{Color.argb(0, Color.red(color), Color.green(color), Color.blue(color)),
                        Color.argb((int) (alpha * 255), Color.red(color),
                                Color.green(color), Color.blue(color))},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(r, overlay);
    }

    private void drawGrain(Canvas canvas, RectF r) {
        Paint grain = new Paint();
        grain.setColor(Color.argb(10, 47, 107, 180));
        for (int y = (int) r.top; y < r.bottom; y += 7) {
            for (int x = (int) r.left; x < r.right; x += 7) {
                if (((x * 31 + y * 17) & 7) == 0) {
                    canvas.drawCircle(x, y, 0.7f, grain);
                }
            }
        }
    }

    @Override
    public void setAlpha(int alpha) {
        fill.setAlpha(alpha);
        overlay.setAlpha(alpha);
        rim.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        fill.setColorFilter(colorFilter);
        overlay.setColorFilter(colorFilter);
        rim.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
