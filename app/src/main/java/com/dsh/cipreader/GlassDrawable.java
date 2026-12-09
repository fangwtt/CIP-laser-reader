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
 * Light liquid-glass surface per the visual spec:
 * milk-white translucent body, top highlight band, 1dp bright rim,
 * darker refractive bottom edge, soft specular bloom. No gray, no neon.
 */
public final class GlassDrawable extends Drawable {
    public static final int STYLE_CARD = 0;
    public static final int STYLE_INPUT = 1;
    public static final int STYLE_SECONDARY = 2;
    public static final int STYLE_PRIMARY = 3;
    public static final int STYLE_ACCENT = 4;
    public static final int STYLE_BAR = 5;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlight = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bottomEdge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path clip = new Path();

    private int style;
    private int mode;
    private float concentration;
    private float radius;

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

        clip.reset();
        clip.addRoundRect(r, rad, rad, Path.Direction.CW);
        int save = canvas.save();
        canvas.clipPath(clip);

        // milk-white body with a gentle top-to-bottom falloff
        int base = baseColor();
        int top = lighten(base, 10);
        fill.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                top, base, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(r, rad, rad, fill);

        // broad specular bloom in the upper-left
        highlight.setShader(new RadialGradient(
                r.left + r.width() * 0.18f, r.top + r.height() * 0.08f,
                Math.max(r.width(), r.height()) * 0.85f,
                new int[]{Color.argb(66, 255, 255, 255),
                        Color.argb(0, 255, 255, 255)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(r, highlight);

        // top highlight band (stronger near the top edge)
        highlight.setShader(new LinearGradient(r.left, r.top, r.left, r.top + r.height() * 0.42f,
                new int[]{Color.argb(150, 255, 255, 255),
                        Color.argb(0, 255, 255, 255)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(r, highlight);

        // darker refractive bottom edge
        bottomEdge.setShader(new LinearGradient(r.left, r.bottom - r.height() * 0.16f,
                r.left, r.bottom,
                new int[]{Color.argb(0, 60, 80, 120),
                        Color.argb(20, 60, 80, 120)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(r, bottomEdge);

        canvas.restoreToCount(save);

        // 1dp rim: bright on top, light gray on bottom
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(1f);
        rim.setShader(new LinearGradient(r.left, r.top, r.left, r.bottom,
                Color.argb(225, 255, 255, 255),
                Color.argb(40, 0, 0, 0), Shader.TileMode.CLAMP));
        canvas.drawRoundRect(r, rad, rad, rim);

        // glass: a thin inner light line along the top edge
        if (mode == GlassTheme.MODE_GLASS || mode == GlassTheme.MODE_BLUR) {
            float inset = Math.max(1f, r.height() * 0.045f);
            shine.setStyle(Paint.Style.STROKE);
            shine.setStrokeWidth(1f);
            shine.setShader(new LinearGradient(r.left, 0, r.right, 0,
                    new int[]{Color.argb(0, 255, 255, 255),
                            Color.argb(120, 255, 255, 255),
                            Color.argb(0, 255, 255, 255)},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawLine(r.left + rad * 0.6f, r.top + inset,
                    r.right - rad * 0.6f, r.top + inset, shine);
        }

        // acrylic mode: faint frosted grain, kept very subtle
        if (mode == GlassTheme.MODE_ACRYLIC) {
            save = canvas.save();
            canvas.clipPath(clip);
            Paint grain = new Paint();
            grain.setColor(Color.argb(10, 70, 90, 120));
            for (int y = (int) r.top; y < r.bottom; y += 7) {
                for (int x = (int) r.left; x < r.right; x += 7) {
                    if (((x * 31 + y * 17) & 7) == 0) {
                        canvas.drawCircle(x, y, 0.7f, grain);
                    }
                }
            }
            canvas.restoreToCount(save);
        }
    }

    private int baseColor() {
        int alpha;
        switch (style) {
            case STYLE_PRIMARY:
                return Color.argb(255, 50, 145, 255);
            case STYLE_ACCENT:
                return Color.argb(255, 232, 241, 255);
            case STYLE_SECONDARY:
                alpha = (int) (150 + concentration * 55);
                break;
            case STYLE_INPUT:
                alpha = (int) (135 + concentration * 45);
                break;
            case STYLE_BAR:
                alpha = (int) (150 + concentration * 45);
                break;
            case STYLE_CARD:
            default:
                alpha = (int) (205 + concentration * 35);
                break;
        }
        if (mode == GlassTheme.MODE_BLUR) alpha -= 12;
        if (mode == GlassTheme.MODE_ACRYLIC) alpha += 22;
        if (mode == GlassTheme.MODE_SOLID) alpha = 250;
        alpha = Math.max(60, Math.min(248, alpha));
        return Color.argb(alpha, 253, 253, 254);
    }

    private static int lighten(int color, int amount) {
        int a = Color.alpha(color);
        int r = Math.min(255, Color.red(color) + amount);
        int g = Math.min(255, Color.green(color) + amount);
        int b = Math.min(255, Color.blue(color) + amount);
        return Color.argb(a, r, g, b);
    }

    @Override
    public void setAlpha(int alpha) {
        fill.setAlpha(alpha);
        highlight.setAlpha(alpha);
        rim.setAlpha(alpha);
        bottomEdge.setAlpha(alpha);
        shine.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        fill.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
