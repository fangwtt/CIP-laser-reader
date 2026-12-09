package com.dsh.cipreader;

import android.annotation.TargetApi;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.widget.ImageView;

/** API 31+ backdrop blur, isolated so older Android never loads RenderEffect. */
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
}
