package com.dsh.cipreader;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/** 页面构建小工具：玻璃卡片/胶囊/按钮、弹窗、文案与数值格式化（无 AndroidX）。 */
public final class Ui {
    private Ui() {
    }

    public static void toast(Context c, String msg) {
        Toast.makeText(c, msg, Toast.LENGTH_SHORT).show();
    }

    public static void toastLong(Context c, String msg) {
        Toast.makeText(c, msg, Toast.LENGTH_LONG).show();
    }

    public static int dp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    /** 玻璃卡片（GlassTheme 按当前材质接管表面 + 圆角外轮廓）。 */
    public static LinearLayout card(Context c) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        GlassTheme.styleCard(card);
        return card;
    }

    public static TextView cardTitle(Context c, String text) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextSize(14);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setTextColor(0xFF1D1D1F);
        tv.setIncludeFontPadding(false);
        return tv;
    }

    public static TextView secondary(Context c, String text, float sizeSp) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextSize(sizeSp);
        tv.setTextColor(0xFF6E6E73);
        tv.setIncludeFontPadding(false);
        return tv;
    }

    /** 主按钮（不透明蓝渐变，全模式一致）。 */
    public static Button primary(Context c, String text) {
        Button b = new Button(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(0xFFFFFFFF);
        b.setMinHeight(dp(c, 40));
        b.setMinimumHeight(dp(c, 40));
        b.setPadding(dp(c, 12), 0, dp(c, 12), 0);
        b.setStateListAnimator(null);
        GlassTheme.styleButton(b, GlassDrawable.STYLE_PRIMARY);
        return b;
    }

    /** 次级玻璃按钮。 */
    public static Button secondaryButton(Context c, String text) {
        Button b = new Button(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(0xFF1D1D1F);
        b.setMinHeight(dp(c, 40));
        b.setMinimumHeight(dp(c, 40));
        b.setPadding(dp(c, 12), 0, dp(c, 12), 0);
        b.setStateListAnimator(null);
        GlassTheme.styleButton(b, GlassDrawable.STYLE_SECONDARY);
        return b;
    }

    /** 小 chip（激光/配方号等选择），选中态 accent_soft + 蓝字。 */
    public static TextView chip(Context c, String text, int widthDp, boolean selected) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(12);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setIncludeFontPadding(false);
        tv.setTextColor(selected ? 0xFF0060DF : 0xFF6E6E73);
        tv.setBackgroundResource(selected ? R.drawable.bg_chip_active : R.drawable.bg_toolbar_chip);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                widthDp > 0 ? dp(c, widthDp) : ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(c, 32));
        lp.setMargins(0, 0, dp(c, 8), 0);
        tv.setLayoutParams(lp);
        tv.setMinWidth(dp(c, 40));
        return tv;
    }

    /** 玻璃弹窗容器：白 96% r24 圆角 + 标题。 */
    public static LinearLayout dialogBody(Context c, String title) {
        LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_dialog);
        root.setPadding(dp(c, 20), dp(c, 18), dp(c, 20), dp(c, 18));
        TextView t = new TextView(c);
        t.setText(title);
        t.setTextSize(17);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(0xFF1D1D1F);
        t.setIncludeFontPadding(false);
        root.addView(t, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return root;
    }

    public static AlertDialog showDialog(Context c, LinearLayout body) {
        AlertDialog dialog = new AlertDialog.Builder(c).setView(body).create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            // 固定弹窗宽度（左右各留 32dp），保证内部 weight 布局正常展开
            int width = c.getResources().getDisplayMetrics().widthPixels - dp(c, 64);
            dialog.getWindow().setLayout(width,
                    android.view.WindowManager.LayoutParams.WRAP_CONTENT);
        }
        return dialog;
    }

    // ------------------------------------------------------------- 格式化

    /** 恰好 4 位小数；空值显示 —。 */
    public static String fmt4(Double v) {
        return v == null ? "—" : String.format(Locale.US, "%.4f", v);
    }

    /** 恰好 2 位小数；空值显示 —。 */
    public static String fmt2(Double v) {
        return v == null ? "—" : String.format(Locale.US, "%.2f", v);
    }

    /** 最多 4 位小数并去掉末尾多余的 0。 */
    /** 主线程执行（页面回调辅助）。 */
    public static void runOnMain(Context ctx, Runnable r) {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(r);
    }

    public static String trimNum(Double v) {
        if (v == null) return "—";
        String s = String.format(Locale.US, "%.4f", v);
        s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s;
    }

    /** 参数页数值显示：4 位小数；0/1 字段显示 开/关；区间语义字段显示整数。 */
    public static String valueText(Double v, String unit) {
        if (v == null) return "—";
        if ("0/1".equals(unit)) {
            if (v == 1.0d) return "开";
            if (v == 0.0d) return "关";
            return trimNum(v);
        }
        if (unit != null && unit.matches("\\d+~\\d+")) {
            return String.valueOf(Math.round(v));
        }
        return String.format(Locale.US, "%.4f", v);
    }

    /** 安全解析小数。 */
    public static Double parseNumber(String text) {
        if (text == null) return null;
        try {
            double v = Double.parseDouble(text.trim());
            return Double.isNaN(v) || Double.isInfinite(v) ? null : v;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** mm:ss 时间轴标签。 */
    public static String mmss(int totalSeconds) {
        int m = totalSeconds / 60;
        int s = totalSeconds % 60;
        return String.format(Locale.US, "-%d:%02d", m, s);
    }
}
