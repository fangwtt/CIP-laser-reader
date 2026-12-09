package com.dsh.cipreader;

import android.annotation.TargetApi;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.view.Window;
import android.widget.ImageView;

/**
 * API 31+ 模糊隔离封装：RenderEffect 背景模糊 + Window 系统级背景模糊（小米磨砂）。
 * 旧版本从不加载该类中的 API 31 方法。
 */
@TargetApi(Build.VERSION_CODES.S)
public final class BackdropEffect {
    private BackdropEffect() {
    }

    public static void apply(ImageView view, float radius) {
        view.setRenderEffect(RenderEffect.createBlurEffect(radius, radius,
                Shader.TileMode.CLAMP));
    }

    public static void clear(ImageView view) {
        view.setRenderEffect(null);
    }

    /** 小米磨砂：系统级 Window 背景模糊（API 31+，调用方必须先做 SDK 判断）。 */
    public static void applyWindowBlur(Window window, int radiusPx) {
        try {
            window.setBackgroundBlurRadius(radiusPx);
        } catch (Throwable ignored) {
            // 部分设备不渲染系统背景模糊，回退到普通降采样柔化
        }
    }

    public static void clearWindowBlur(Window window) {
        try {
            window.setBackgroundBlurRadius(0);
        } catch (Throwable ignored) {
        }
    }
}
