package com.dsh.cipreader;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * 视觉系统（DESIGN-UI §2）：
 * SurfaceMaterial 语义 = liquidGlass(液态玻璃) / frostedGlass(小米磨砂) / acrylic(亚克力) / solid(纯色)。
 * 背景恒定：浅冷蓝渐变 + 三个冷蓝光斑，任何模式下不变灰不变深。
 */
public final class GlassTheme {
    public static final int MODE_LIQUID = 0;
    public static final int MODE_FROSTED = 1;
    public static final int MODE_ACRYLIC = 2;
    public static final int MODE_SOLID = 3;

    /** 兼容旧命名 */
    public static final int MODE_GLASS = MODE_LIQUID;
    public static final int MODE_BLUR = MODE_FROSTED;

    private static final String PREFS = CipSettings.PREFS;
    private static final String KEY_MODE = "glass_mode";
    private static final String KEY_BLUR = "glass_blur";
    private static final String KEY_CONCENTRATION = "glass_concentration";
    private static final String KEY_DEPTH = "glass_depth";

    /** §2.4 四模式默认参数 {b, c, d}（0–100 整数） */
    private static final int[][] MODE_DEFAULTS = {
            {50, 60, 50},  // 液态玻璃 {b0.5, c0.6, d0.5}
            {60, 55, 35},  // 小米磨砂 {b0.6, c0.55, d0.35}
            {35, 80, 40},  // 亚克力   {b0.35, c0.8, d0.4}
            {0, 100, 30},  // 纯色     {b0, c1, d0.3}
    };

    private GlassTheme() {
    }

    public static int mode(Context context) {
        return CipSettings.prefs(context).getInt(KEY_MODE, MODE_LIQUID);
    }

    public static int blur(Context context) {
        return CipSettings.prefs(context).getInt(KEY_BLUR, MODE_DEFAULTS[0][0]);
    }

    public static int concentration(Context context) {
        return CipSettings.prefs(context).getInt(KEY_CONCENTRATION, MODE_DEFAULTS[0][1]);
    }

    public static int depth(Context context) {
        return CipSettings.prefs(context).getInt(KEY_DEPTH, MODE_DEFAULTS[0][2]);
    }

    public static int[] modeDefaults(int mode) {
        int index = Math.max(0, Math.min(3, mode));
        return MODE_DEFAULTS[index].clone();
    }

    public static void save(Context context, int mode, int blur, int concentration, int depth) {
        CipSettings.prefs(context).edit()
                .putInt(KEY_MODE, mode)
                .putInt(KEY_BLUR, blur)
                .putInt(KEY_CONCENTRATION, concentration)
                .putInt(KEY_DEPTH, depth)
                .apply();
    }

    public static String modeLabel(Context context, int mode) {
        switch (mode) {
            case MODE_FROSTED: return context.getString(R.string.glass_frosted);
            case MODE_ACRYLIC: return context.getString(R.string.glass_acrylic);
            case MODE_SOLID: return context.getString(R.string.glass_solid);
            case MODE_LIQUID:
            default: return context.getString(R.string.glass_liquid);
        }
    }

    /** SurfaceMaterial 工厂：按角色 + 当前材质返回玻璃表面。 */
    public static Drawable getSurface(Context context, int role) {
        int m = mode(context);
        float conc = concentration(context) / 100f;
        int radius = role == GlassDrawable.STYLE_INPUT ? 12 : role == GlassDrawable.STYLE_CHIP
                ? 8 : role == GlassDrawable.STYLE_INDICATOR ? 16 : role == GlassDrawable.STYLE_CARD
                || role == GlassDrawable.STYLE_TABLE_HEAD || role == GlassDrawable.STYLE_TABLE_BODY
                ? 16 : role == GlassDrawable.STYLE_BAR || role == GlassDrawable.STYLE_SHEET
                ? 20 : role == GlassDrawable.STYLE_DIALOG ? 24 : 12;
        return new GlassDrawable(role, m, conc, dp(context, radius));
    }

    /** Apply system bars and all named surfaces in an activity. */
    public static void applyActivity(Activity activity) {
        Window window = activity.getWindow();
        window.setStatusBarColor(0xFFFFFFFF);
        window.setNavigationBarColor(0xFFEFF7FF);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        window.getDecorView().setSystemUiVisibility(flags);

        View root = activity.findViewById(R.id.root);
        if (root != null) root.setBackgroundColor(0xFFF6FAFF);
        ImageView backdrop = activity.findViewById(R.id.ivBackdrop);
        if (backdrop != null) applyBackdrop(activity, backdrop);

        int m = mode(activity);
        if (Build.VERSION.SDK_INT >= 31) {
            if (m == MODE_FROSTED) {
                BackdropEffect.applyWindowBlur(window, dp(activity, 30));
            } else {
                BackdropEffect.clearWindowBlur(window);
            }
        }

        View topBar = activity.findViewById(R.id.topBar);
        if (topBar != null) {
            topBar.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            topBar.setElevation(0f);
        }
        View autoCard = activity.findViewById(R.id.cardAuto);
        if (autoCard != null) styleCard(autoCard);
        View selector = activity.findViewById(R.id.selectorCard);
        if (selector != null) styleCard(selector);

        styleIfPresent(activity, R.id.btnPrimary, GlassDrawable.STYLE_PRIMARY);
        styleIfPresent(activity, R.id.btnSecondary, GlassDrawable.STYLE_SECONDARY);
        styleIfPresent(activity, R.id.btnApply, GlassDrawable.STYLE_ACCENT);
        styleIfPresent(activity, R.id.btnReadAll, GlassDrawable.STYLE_SECONDARY);
        styleIfPresent(activity, R.id.btnStart, GlassDrawable.STYLE_PRIMARY);
        styleIfPresent(activity, R.id.btnPrev, GlassDrawable.STYLE_SECONDARY);
        styleIfPresent(activity, R.id.btnNext, GlassDrawable.STYLE_SECONDARY);
        styleIfPresent(activity, R.id.spSubtype, GlassDrawable.STYLE_INPUT);
        styleIfPresent(activity, R.id.spSection, GlassDrawable.STYLE_INPUT);
        styleIfPresent(activity, R.id.etIndex, GlassDrawable.STYLE_INPUT);
        styleIfPresent(activity, R.id.etInterval, GlassDrawable.STYLE_INPUT);
        styleIfPresent(activity, R.id.etValue, GlassDrawable.STYLE_INPUT);

        TextView title = activity.findViewById(R.id.tvTitle);
        if (title != null) title.setTextColor(0xFF1D1D1F);
        TextView subtitle = activity.findViewById(R.id.tvSubtitle);
        if (subtitle != null) subtitle.setTextColor(0xFF6E6E73);
        TextView export = activity.findViewById(R.id.tvExport);
        if (export != null) export.setTextColor(0xFF3291FF);
    }

    private static void styleIfPresent(Activity activity, int id, int style) {
        View view = activity.findViewById(id);
        if (view != null) styleButton(view, style);
    }

    public static void styleCard(View view) {
        apply(view, GlassDrawable.STYLE_CARD, 16);
        setDepth(view, 1.0f);
    }

    public static void styleBar(View view) {
        apply(view, GlassDrawable.STYLE_BAR, 20);
        setDepth(view, 0.7f);
    }

    public static void styleInput(View view) {
        apply(view, GlassDrawable.STYLE_INPUT, 12);
        setDepth(view, 0.25f);
    }

    public static void styleChip(View view) {
        apply(view, GlassDrawable.STYLE_CHIP, 8);
        setDepth(view, 0.15f);
    }

    public static void styleButton(View view, int style) {
        apply(view, style, style == GlassDrawable.STYLE_INPUT ? 12 : 12);
        setDepth(view, style == GlassDrawable.STYLE_PRIMARY
                || style == GlassDrawable.STYLE_ACCENT ? 0.5f : 0.3f);
    }

    private static void apply(View view, int style, int radiusDp) {
        Context context = view.getContext();
        int m = mode(context);
        float conc = concentration(context) / 100f;
        view.setBackground(new GlassDrawable(style, m, conc, dp(context, radiusDp)));
        final int radius = dp(context, radiusDp);
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
            }
        });
        view.setClipToOutline(false);
    }

    private static void setDepth(View view, float factor) {
        Context context = view.getContext();
        float d = depth(context) / 100f;
        // §2.4：阴影深度 d → α=4%+12d、y=2+6d、blur=8+16d；用 elevation 近似
        view.setElevation(dp(context, (2f + 6f * d) * factor * 1.2f));
    }

    /** 背景：竖屏 #F6FAFF→#EFF7FF 渐变 + 三个冷蓝光斑（色相 205°–225°）。 */
    public static void applyBackdrop(Context context, ImageView target) {
        int screenW = context.getResources().getDisplayMetrics().widthPixels;
        int screenH = context.getResources().getDisplayMetrics().heightPixels;
        int m = mode(context);
        int blurPercent = blur(context);
        if (m == MODE_FROSTED) blurPercent = Math.max(60, blurPercent);
        if (m == MODE_ACRYLIC) blurPercent = Math.min(35, blurPercent);
        Bitmap bitmap = createBackdrop(Math.max(360, screenW / 2),
                Math.max(640, screenH / 2));
        if (Build.VERSION.SDK_INT >= 31) {
            target.setImageBitmap(bitmap);
            if (m == MODE_SOLID || blurPercent <= 0) {
                BackdropEffect.clear(target);
            } else {
                float radius = dp(context, 3f + blurPercent / 100f * 26f);
                BackdropEffect.apply(target, radius);
            }
        } else {
            if (m == MODE_SOLID || blurPercent <= 0) {
                target.setImageBitmap(bitmap);
            } else {
                target.setImageBitmap(softBlur(bitmap, blurPercent));
            }
        }
        target.setScaleType(ImageView.ScaleType.CENTER_CROP);
    }

    private static Bitmap createBackdrop(int w, int h) {
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xFFF6FAFF, 0xFFEFF7FF},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);

        // 三个冷蓝光斑（§1.1：圆心 8%,4% / 95%,30% / 30%,92%）
        drawBlob(canvas, w * 0.08f, h * 0.04f, w * 0.30f, 0xFFD6E8FF, 115);  // @45%
        drawBlob(canvas, w * 0.95f, h * 0.30f, w * 0.40f, 0xFFBFD9FF, 89);   // @35%
        drawBlob(canvas, w * 0.30f, h * 0.92f, w * 0.34f, 0xFFCDE4FF, 128);  // @50%

        Paint veil = new Paint();
        veil.setColor(Color.argb(24, 255, 255, 255));
        canvas.drawRect(0, 0, w, h, veil);
        return bitmap;
    }

    private static void drawBlob(Canvas canvas, float cx, float cy, float radius,
                                 int color, int alpha) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(cx, cy, radius,
                new int[]{Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color)),
                        Color.argb(0, Color.red(color), Color.green(color), Color.blue(color))},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, p);
    }

    /** API 24–30 降采样柔化（1/8 抽稀 + FILTER_BITMAP 放大）。 */
    private static Bitmap softBlur(Bitmap source, int percent) {
        int w = Math.max(180, source.getWidth() / 8);
        int h = Math.max(320, source.getHeight() / 8);
        Bitmap small = Bitmap.createScaledBitmap(source, w, h, true);
        return Bitmap.createScaledBitmap(small, source.getWidth(), source.getHeight(), true);
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
