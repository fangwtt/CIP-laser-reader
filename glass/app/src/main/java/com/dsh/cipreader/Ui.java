package com.dsh.cipreader;

import android.content.Context;
import android.widget.Toast;

import java.util.Locale;

/**
 * 页面构建小工具（Compose 重制版保留部分）：
 * 格式化函数与 toast，供 Kotlin/Compose 页面直接调用。
 */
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

    /** 恰好 4 位小数；空值显示 —。 */
    public static String fmt4(Double v) {
        return v == null ? "—" : String.format(Locale.US, "%.4f", v);
    }

    /** 恰好 2 位小数；空值显示 —。 */
    public static String fmt2(Double v) {
        return v == null ? "—" : String.format(Locale.US, "%.2f", v);
    }

    /** 最多 4 位小数并去掉末尾多余的 0。 */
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

    /** 主线程执行（页面回调辅助）。 */
    /** 导出文本到 Download/DSH-Go（API29+ 用 MediaStore，无需权限）。 */
    public static boolean saveToDownloads(Context ctx, String fileName, String content) {
        try {
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName);
            cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/plain");
            cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                    android.os.Environment.DIRECTORY_DOWNLOADS + "/DSH-Go");
            android.net.Uri uri = ctx.getContentResolver().insert(
                    android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) return false;
            java.io.OutputStream os = ctx.getContentResolver().openOutputStream(uri);
            if (os == null) return false;
            os.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            os.close();
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    public static void runOnMain(Context ctx, Runnable r) {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(r);
    }
}
