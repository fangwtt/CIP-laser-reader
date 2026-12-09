package com.dsh.cipreader;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 通用底部动作面板（DESIGN-UI §3.6）：
 * 深藏青 scrim @18% + 玻璃底片 + 顶部把手 + 标题/取消，最大 70% 屏高内部滚动。
 */
public final class SheetDialog {

    private SheetDialog() {
    }

    public static Dialog show(Activity activity, String title, View content) {
        final Dialog dialog = new Dialog(activity);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setGravity(Gravity.BOTTOM);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.18f);
            window.setWindowAnimations(R.style.SheetAnim);
            if (Build.VERSION.SDK_INT >= 31 && GlassTheme.mode(activity) == GlassTheme.MODE_FROSTED) {
                BackdropEffect.applyWindowBlur(window, GlassTheme.dp(activity, 30));
            }
        }

        float density = activity.getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(GlassTheme.getSurface(activity, GlassDrawable.STYLE_SHEET));
        root.setPadding(Math.round(16 * density), Math.round(8 * density),
                Math.round(16 * density), Math.round(8 * density));
        root.setElevation(Math.round(12 * density));

        // 把手
        LinearLayout handleRow = new LinearLayout(activity);
        handleRow.setGravity(Gravity.CENTER_HORIZONTAL);
        View handle = new View(activity);
        handle.setBackgroundResource(R.drawable.bg_handle);
        handleRow.addView(handle, new LinearLayout.LayoutParams(
                Math.round(36 * density), Math.round(4 * density)));
        root.addView(handleRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(14 * density)));

        // 标题 + 取消
        LinearLayout titleRow = new LinearLayout(activity);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView titleView = new TextView(activity);
        titleView.setText(title);
        titleView.setTextSize(17);
        titleView.setTextColor(0xFF1D1D1F);
        titleView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        titleView.setIncludeFontPadding(false);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleRow.addView(titleView, titleParams);

        TextView cancel = new TextView(activity);
        cancel.setText("取消");
        cancel.setTextSize(13);
        cancel.setTextColor(0xFF3291FF);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(Math.round(12 * density), Math.round(8 * density),
                0, Math.round(8 * density));
        cancel.setOnClickListener(v -> dialog.dismiss());
        titleRow.addView(cancel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(titleRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(40 * density)));

        // 内容（高度自适应，最大 70% 屏高，超出滚动）
        int maxHeight = Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.7f);
        int desired = measureHeight(content) + Math.round(56 * density);
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(0, Math.min(maxHeight, desired))));

        dialog.setContentView(root);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setCancelable(true);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
        if (window != null) {
            lp.copyFrom(window.getAttributes());
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(lp);
        }
        dialog.show();
        return dialog;
    }

    private static int measureHeight(View content) {
        int spec = View.MeasureSpec.makeMeasureSpec(
                Math.round(content.getResources().getDisplayMetrics().widthPixels),
                View.MeasureSpec.AT_MOST);
        content.measure(spec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        return content.getMeasuredHeight();
    }
}
