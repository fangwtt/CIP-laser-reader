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
import android.os.Build;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * Visual system for the "liquid glass" build.
 * Uses a blurred aurora backdrop, translucent layered cards, specular rims,
 * optional acrylic grain, and configurable blur/tint/depth.
 */
public final class GlassTheme {
    public static final int MODE_GLASS = 0;
    public static final int MODE_BLUR = 1;
    public static final int MODE_ACRYLIC = 2;
    public static final int MODE_SOLID = 3;

    private static final String PREFS = CipSettings.PREFS;
    private static final String KEY_MODE = "glass_mode";
    private static final String KEY_BLUR = "glass_blur";
    private static final String KEY_CONCENTRATION = "glass_concentration";
    private static final String KEY_DEPTH = "glass_depth";

    private GlassTheme() {
    }

    public static int mode(Context context) {
        return CipSettings.prefs(context).getInt(KEY_MODE, MODE_GLASS);
    }

    public static int blur(Context context) {
        return CipSettings.prefs(context).getInt(KEY_BLUR, 55);
    }

    public static int concentration(Context context) {
        return CipSettings.prefs(context).getInt(KEY_CONCENTRATION, 52);
    }

    public static int depth(Context context) {
        return CipSettings.prefs(context).getInt(KEY_DEPTH, 45);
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
            case MODE_BLUR: return "模糊";
            case MODE_ACRYLIC: return "亚克力";
            case MODE_SOLID: return "纯色";
            case MODE_GLASS:
            default: return "液态玻璃";
        }
    }

    /** Apply system bars and all named surfaces in an activity. */
    public static void applyActivity(Activity activity) {
        Window window = activity.getWindow();
        window.setStatusBarColor(0xFFFFFFFF);
        window.setNavigationBarColor(0xFFEFEFF4);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        window.getDecorView().setSystemUiVisibility(flags);

        View root = activity.findViewById(R.id.root);
        if (root != null) root.setBackgroundColor(0xFFEFEFF4);
        ImageView backdrop = activity.findViewById(R.id.ivBackdrop);
        if (backdrop != null) applyBackdrop(activity, backdrop);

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
        styleIfPresent(activity, R.id.spLaser, GlassDrawable.STYLE_INPUT);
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
        apply(view, GlassDrawable.STYLE_CARD, 24);
        setDepth(view, 1.0f);
    }

    public static void styleBar(View view) {
        apply(view, GlassDrawable.STYLE_BAR, 22);
        setDepth(view, 0.7f);
    }

    public static void styleInput(View view) {
        apply(view, GlassDrawable.STYLE_INPUT, 12);
        setDepth(view, 0.25f);
    }

    public static void styleButton(View view, int style) {
        apply(view, style, style == GlassDrawable.STYLE_INPUT ? 12 : 14);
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
        // 8–14dp shadow at max depth, soft; default depth ~45% gives ~4–6dp.
        view.setElevation(dp(context, d * 12f * factor));
    }

    /** Draw a blurred aurora-like bitmap behind the UI. */
    public static void applyBackdrop(Context context, ImageView target) {
        int screenW = context.getResources().getDisplayMetrics().widthPixels;
        int screenH = context.getResources().getDisplayMetrics().heightPixels;
        int mode = mode(context);
        int blurPercent = blur(context);
        if (mode == MODE_BLUR) blurPercent = Math.max(60, blurPercent);
        if (mode == MODE_ACRYLIC) blurPercent = Math.min(35, blurPercent);
        Bitmap bitmap = createBackdrop(Math.max(360, screenW / 2),
                Math.max(640, screenH / 2));
        if (Build.VERSION.SDK_INT >= 31) {
            target.setImageBitmap(bitmap);
            if (mode == MODE_SOLID || blurPercent <= 0) {
                BackdropEffect.clear(target);
            } else {
                float radius = dp(context, 3f + blurPercent / 100f * 26f);
                BackdropEffect.apply(target, radius);
            }
        } else {
            if (mode == MODE_SOLID || blurPercent <= 0) {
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
        paint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xFFF6FAFF, 0xFFE9F3FF, 0xFFEFF7FF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);

        // 4 very soft, low-saturation light spots (no neon)
        drawBlob(canvas, w * 0.16f, h * 0.18f, w * 0.58f, 0xFFA8CDFF, 96);
        drawBlob(canvas, w * 0.88f, h * 0.30f, w * 0.46f, 0xFF9ED3FF, 72);
        drawBlob(canvas, w * 0.52f, h * 0.94f, w * 0.62f, 0xFFC2ECDF, 46);
        drawBlob(canvas, w * 0.14f, h * 0.74f, w * 0.34f, 0xFFD6E9FF, 30);

        Paint veil = new Paint();
        veil.setColor(Color.argb(30, 255, 255, 255));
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
