package com.dsh.cipreader;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 配方页：配方号 chips 1~10；
 * 「载入配方」= 写 A[9]=n → 300ms → 写 A[7]=1；
 * 「保存当前为配方」= 写 A[10]=n → 300ms → 写 A[7]=1。
 * 两步串行、第一步失败即中止；确认弹窗写明两步序列。
 * 小字：配方地址按文档 A[9]/A[10]，映射待现场确认。
 */
public final class PageRecipe {
    private static final int RECIPE_COUNT = 10;

    private final Context ctx;
    private final CipSession session;
    private final TextView[] recipeChips = new TextView[RECIPE_COUNT];
    private int recipe = 1;
    private boolean destroyed;

    public PageRecipe(Context ctx, CipSession session) {
        this.ctx = ctx;
        this.session = session;
    }

    public View build() {
        ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 12), Ui.dp(ctx, 16), Ui.dp(ctx, 12));

        LinearLayout card = Ui.card(ctx);
        scroll.addView(card, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        card.addView(Ui.cardTitle(ctx, "配方号"));

        HorizontalScrollView hsv = new HorizontalScrollView(ctx);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams hsvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hsvLp.setMargins(0, Ui.dp(ctx, 10), 0, 0);
        card.addView(hsv, hsvLp);
        LinearLayout chipRow = new LinearLayout(ctx);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setGravity(Gravity.CENTER_VERTICAL);
        hsv.addView(chipRow, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < RECIPE_COUNT; i++) {
            final int n = i + 1;
            TextView chip = Ui.chip(ctx, String.valueOf(n), 40, n == recipe);
            chip.setOnClickListener(v -> {
                recipe = n;
                updateChips();
            });
            chipRow.addView(chip);
            recipeChips[i] = chip;
        }

        LinearLayout buttons = new LinearLayout(ctx);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams btnRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnRowLp.setMargins(0, Ui.dp(ctx, 14), 0, 0);
        card.addView(buttons, btnRowLp);
        Button btnLoad = Ui.secondaryButton(ctx, "载入配方");
        buttons.addView(btnLoad, new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f));
        Button btnSave = Ui.secondaryButton(ctx, "保存当前为配方");
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f);
        saveLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        buttons.addView(btnSave, saveLp);
        Button btnApply = Ui.primary(ctx, "套用");
        LinearLayout.LayoutParams applyLp = new LinearLayout.LayoutParams(
                Ui.dp(ctx, 76), Ui.dp(ctx, 40));
        applyLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        buttons.addView(btnApply, applyLp);

        TextView note = Ui.secondary(ctx, "载入/保存均为两步序列：先写 A[9] / A[10]，等待 300ms "
                + "后再写 A[7]=1（套用）。配方地址按文档 A[9]/A[10]，映射待现场确认。", 11);
        note.setLineSpacing(Ui.dp(ctx, 2), 1f);
        note.setPadding(0, Ui.dp(ctx, 10), 0, 0);
        card.addView(note);

        btnLoad.setOnClickListener(v -> confirm(0));
        btnSave.setOnClickListener(v -> confirm(1));
        btnApply.setOnClickListener(v -> applyNow());
        return scroll;
    }

    private void updateChips() {
        for (int i = 0; i < RECIPE_COUNT; i++) {
            boolean selected = (i + 1) == recipe;
            recipeChips[i].setTextColor(selected ? 0xFF0060DF : 0xFF6E6E73);
            recipeChips[i].setBackgroundResource(selected
                    ? R.drawable.bg_chip_active : R.drawable.bg_toolbar_chip);
        }
    }

    /** kind：0 = 载入（A[9]），1 = 保存（A[10]）。 */
    private void confirm(final int kind) {
        if (!session.isConnected()) {
            Ui.toast(ctx, "尚未连接设备，请先在设置中连接");
            return;
        }
        String title = kind == 0 ? "载入配方 " + recipe : "保存当前为配方 " + recipe;
        int reg = kind == 0 ? 9 : 10;
        String action = kind == 0 ? "确认载入" : "确认保存";

        LinearLayout body = Ui.dialogBody(ctx, title);
        TextView desc = Ui.secondary(ctx, "将按序执行两步序列：\n① 写 A[" + reg + "] = " + recipe
                + "\n② 等待 300ms 后写 A[7] = 1（套用）", 12);
        desc.setLineSpacing(Ui.dp(ctx, 3), 1f);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descLp.setMargins(0, Ui.dp(ctx, 8), 0, 0);
        body.addView(desc, descLp);

        LinearLayout buttons = new LinearLayout(ctx);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnRowLp.setMargins(0, Ui.dp(ctx, 14), 0, 0);
        body.addView(buttons, btnRowLp);

        final AlertDialog dialog = Ui.showDialog(ctx, body);
        final Button cancel = Ui.secondaryButton(ctx, "取消");
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f));
        final Button ok = Ui.primary(ctx, action);
        LinearLayout.LayoutParams okLp = new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f);
        okLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        buttons.addView(ok, okLp);

        cancel.setOnClickListener(v -> {
            if (ok.isEnabled()) dialog.dismiss();
        });
        ok.setOnClickListener(v -> {
            ok.setText("执行中…");
            ok.setEnabled(false);
            cancel.setEnabled(false);
            // 两步序列：写 A[9]/A[10]=n → 300ms → 写 A[7]=1；第一步失败即中止
            session.writePair("A", reg, recipe, "A", 7, 1.0d, (okCount, msg) -> {
                if (destroyed) return;
                if (okCount == 2) {
                    Ui.toastLong(ctx, (kind == 0 ? "已载入配方 " : "已保存当前为配方 ") + recipe
                            + "（两步序列：写 A[" + reg + "]=" + recipe
                            + " → 300ms → 写 A[7]=1）");
                    dialog.dismiss();
                } else {
                    ok.setText(action);
                    ok.setEnabled(true);
                    cancel.setEnabled(true);
                    Ui.toast(ctx, "失败：" + msg);
                }
            });
        });
        dialog.show();
    }

    private void applyNow() {
        if (!session.isConnected()) {
            Ui.toast(ctx, "尚未连接设备，请先在设置中连接");
            return;
        }
        session.write("A", 7, 1.0d, (okCount, msg) -> {
            if (destroyed) return;
            Ui.toast(ctx, okCount > 0 ? "参数已套用" : "套用失败：" + msg);
        });
    }

    public void onLaserChanged() {
        // 配方地址为共用 A，不随激光变化
    }

    public void detach() {
        destroyed = true;
    }
}
