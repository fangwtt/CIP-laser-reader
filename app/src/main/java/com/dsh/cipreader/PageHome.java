package com.dsh.cipreader;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 首页：三张玻璃指标卡（功率% A[421]、频率 kHz A[2]、流水线速度 m/min = A[0]mm/s÷1000×60）
 * + 趋势曲线（TrendView）+ 采集间隔 chips 1/2/5/10s（默认 2s，存 prefs "trend_interval"）。
 * 已连接且本页可见时按间隔后台采样（串行单地址读）；断开显示「未连接，暂停采集」。
 * 首页无表格。
 */
public final class PageHome {
    private static final int[] INTERVALS = {1, 2, 5, 10};
    private static final String PREFS_KEY = "trend_interval";

    private final Context ctx;
    private final CipSession session;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean sampling = new AtomicBoolean(false);

    private TextView tvPower;
    private TextView tvFreq;
    private TextView tvSpeed;
    private TextView tvAddrPower;
    private TextView tvAddrFreq;
    private TextView tvAddrSpeed;
    private TrendView trend;
    private TextView tvLegendPower;
    private TextView tvLegendSpeed;
    private TextView tvMeta;
    private TextView overlay;
    private final TextView[] intervalChips = new TextView[INTERVALS.length];
    private int intervalSec = 2;
    private boolean visible;
    private boolean destroyed;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            sampleNow();
            if (!destroyed) handler.postDelayed(tick, intervalSec * 1000L);
        }
    };

    public PageHome(Context ctx, CipSession session) {
        this.ctx = ctx;
        this.session = session;
        int saved = CipSettings.prefs(ctx).getInt(PREFS_KEY, 2);
        for (int v : INTERVALS) {
            if (v == saved) intervalSec = v;
        }
    }

    public View build() {
        ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 12), Ui.dp(ctx, 16), Ui.dp(ctx, 12));

        LinearLayout host = new LinearLayout(ctx);
        host.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(host, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        host.addView(buildIntervalCard());
        host.addView(buildMetricsRow(), marginTop(Ui.dp(ctx, 12)));
        host.addView(buildChartCard(), marginTop(Ui.dp(ctx, 12)));
        refreshAddressLabels();
        return scroll;
    }

    private LinearLayout.LayoutParams marginTop(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, top, 0, 0);
        return lp;
    }

    private View buildIntervalCard() {
        LinearLayout card = Ui.card(ctx);
        LinearLayout row1 = new LinearLayout(ctx);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = Ui.secondary(ctx, "采集间隔", 13);
        label.setTextColor(0xFF1D1D1F);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        row1.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout chipRow = new LinearLayout(ctx);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams chipRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(ctx, 32));
        chipRowLp.setMargins(Ui.dp(ctx, 10), 0, 0, 0);
        row1.addView(chipRow, chipRowLp);
        for (int i = 0; i < INTERVALS.length; i++) {
            final int v = INTERVALS[i];
            TextView chip = Ui.chip(ctx, v + "s", 44, v == intervalSec);
            chip.setOnClickListener(view -> {
                intervalSec = v;
                CipSettings.prefs(ctx).edit().putInt(PREFS_KEY, v).apply();
                updateIntervalChips();
                trend.setIntervalSec(v);
                restartSampling();
            });
            chipRow.addView(chip);
            intervalChips[i] = chip;
        }
        View spacer = new View(ctx);
        row1.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView btnApplyHome = Ui.primary(ctx, "套用");
        row1.addView(btnApplyHome, new LinearLayout.LayoutParams(
                Ui.dp(ctx, 76), Ui.dp(ctx, 40)));
        btnApplyHome.setOnClickListener(v -> {
            if (!session.isConnected()) {
                Ui.toast(ctx, "尚未连接设备，请先在设置中连接");
                return;
            }
            session.write("A", 7, 1.0d, (okCount, msg) -> {
                if (destroyed) return;
                Ui.toast(ctx, okCount > 0 ? "参数已套用" : "套用失败：" + msg);
            });
        });
        card.addView(row1);
        TextView hint = Ui.secondary(ctx, "默认 2s，选择保存在本机", 11);
        hint.setPadding(0, Ui.dp(ctx, 8), 0, 0);
        card.addView(hint);
        return card;
    }

    private View buildMetricsRow() {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        MetricHolder m1 = addMetric(row, R.drawable.ic_metric_power, "功率", 0);
        MetricHolder m2 = addMetric(row, R.drawable.ic_metric_freq, "频率", 1);
        MetricHolder m3 = addMetric(row, R.drawable.ic_metric_speed, "流水线速度", 2);
        tvPower = m1.value;
        tvFreq = m2.value;
        tvSpeed = m3.value;
        tvAddrPower = m1.addr;
        tvAddrFreq = m2.addr;
        tvAddrSpeed = m3.addr;
        return row;
    }

    private static final class MetricHolder {
        final TextView value;
        final TextView addr;

        MetricHolder(TextView value, TextView addr) {
            this.value = value;
            this.addr = addr;
        }
    }

    private MetricHolder addMetric(LinearLayout row, int iconRes, String label, int index) {
        LinearLayout card = Ui.card(ctx);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (index > 0) lp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        row.addView(card, lp);

        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout iconBg = new FrameLayout(ctx);
        GradientDrawable circle = new GradientDrawable();
        circle.setColor(0xFFE0F2FE);
        circle.setShape(GradientDrawable.OVAL);
        iconBg.setBackground(circle);
        head.addView(iconBg, new LinearLayout.LayoutParams(Ui.dp(ctx, 32), Ui.dp(ctx, 32)));
        ImageView icon = new ImageView(ctx);
        icon.setImageResource(iconRes);
        icon.setColorFilter(0xFF0284C7);
        iconBg.addView(icon, new FrameLayout.LayoutParams(
                Ui.dp(ctx, 16), Ui.dp(ctx, 16), Gravity.CENTER));
        TextView tvLabel = Ui.secondary(ctx, label, 12);
        tvLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tvLabel.setSingleLine(true);
        tvLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        head.addView(tvLabel, labelLp);
        card.addView(head);

        TextView value = new TextView(ctx);
        value.setText("—");
        value.setTextSize(22);
        value.setTypeface(Typeface.DEFAULT_BOLD);
        value.setTextColor(0xFF1D1D1F);
        value.setIncludeFontPadding(false);
        value.setSingleLine(true);
        LinearLayout.LayoutParams valueLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        valueLp.setMargins(0, Ui.dp(ctx, 10), 0, 0);
        card.addView(value, valueLp);

        TextView tvAddr = Ui.secondary(ctx, "", 11);
        LinearLayout.LayoutParams addrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addrLp.setMargins(0, Ui.dp(ctx, 4), 0, 0);
        card.addView(tvAddr, addrLp);
        return new MetricHolder(value, tvAddr);
    }

    private View buildChartCard() {
        LinearLayout card = Ui.card(ctx);

        LinearLayout legendRow = new LinearLayout(ctx);
        legendRow.setOrientation(LinearLayout.HORIZONTAL);
        legendRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.cardTitle(ctx, "趋势曲线");
        legendRow.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        tvLegendPower = legendDot(legendRow, 0xFF0284C7, "功率%", Ui.dp(ctx, 10));
        tvLegendSpeed = legendDot(legendRow, 0xFF0EA5E9, "流水线速度 m/min", Ui.dp(ctx, 10));
        View metaSpacer = new View(ctx);
        legendRow.addView(metaSpacer, new LinearLayout.LayoutParams(0, 1, 1f));
        tvMeta = Ui.secondary(ctx, "环形缓冲 180 点 · 已采 0 点", 11);
        legendRow.addView(tvMeta, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(legendRow);

        FrameLayout chartHost = new FrameLayout(ctx);
        LinearLayout.LayoutParams chartLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 190));
        chartLp.setMargins(0, Ui.dp(ctx, 10), 0, 0);
        card.addView(chartHost, chartLp);

        trend = new TrendView(ctx, null);
        trend.setIntervalSec(intervalSec);
        chartHost.addView(trend, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        overlay = new TextView(ctx);
        overlay.setText("未连接，暂停采集");
        overlay.setTextSize(14);
        overlay.setTextColor(0xFF6E6E73);
        overlay.setGravity(Gravity.CENTER);
        GradientDrawable overlayBg = new GradientDrawable();
        overlayBg.setColor(0x73FFFFFF);
        overlayBg.setCornerRadius(Ui.dp(ctx, 16));
        overlay.setBackground(overlayBg);
        chartHost.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.setVisibility(View.GONE);
        return card;
    }

    private TextView legendDot(LinearLayout row, int color, String text, int marginStart) {
        View dot = new View(ctx);
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setShape(GradientDrawable.OVAL);
        dot.setBackground(d);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(
                Ui.dp(ctx, 10), Ui.dp(ctx, 10));
        dotLp.setMargins(marginStart, 0, Ui.dp(ctx, 6), 0);
        row.addView(dot, dotLp);
        TextView tv = Ui.secondary(ctx, text, 11);
        tv.setTextColor(0xFF1D1D1F);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        row.addView(tv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return tv;
    }

    // ------------------------------------------------------------------ 生命周期

    public void onVisible(boolean v) {
        visible = v;
        updateSampling();
    }

    public void onStatusChanged(int status) {
        updateSampling();
    }

    public void onLaserChanged() {
        refreshAddressLabels();
        updateSampling();
    }

    private void refreshAddressLabels() {
        String tagA = session.tagA();
        if (tvAddrPower != null) tvAddrPower.setText(tagA + "[421]");
        if (tvAddrFreq != null) tvAddrFreq.setText(tagA + "[2]");
        if (tvAddrSpeed != null) tvAddrSpeed.setText(tagA + "[0] mm/s");
    }

    public void detach() {
        destroyed = true;
        handler.removeCallbacks(tick);
    }

    private void updateIntervalChips() {
        for (int i = 0; i < intervalChips.length; i++) {
            boolean selected = INTERVALS[i] == intervalSec;
            intervalChips[i].setTextColor(selected ? 0xFF0060DF : 0xFF6E6E73);
            intervalChips[i].setBackgroundResource(selected
                    ? R.drawable.bg_chip_active : R.drawable.bg_toolbar_chip);
        }
    }

    private void restartSampling() {
        handler.removeCallbacks(tick);
        updateSampling();
    }

    private void updateSampling() {
        handler.removeCallbacks(tick);
        boolean connected = session.isConnected();
        if (overlay != null) overlay.setVisibility(connected ? View.GONE : View.VISIBLE);
        if (connected && visible) {
            sampleNow();
            handler.postDelayed(tick, intervalSec * 1000L);
        }
    }

    private void sampleNow() {
        if (destroyed || !session.isConnected()) return;
        if (!sampling.compareAndSet(false, true)) return;
        final String tagA = session.tagA();
        session.sample(tagA, (power, freq, mmps) -> {
            sampling.set(false);
            if (destroyed) return;
            Double speedValue = mmps == null ? null : mmps / 1000.0d * 60.0d;
            setMetric(tvPower, power);
            setMetric(tvFreq, freq);
            setMetric(tvSpeed, speedValue);
            if (power != null && speedValue != null) {
                trend.addPoint(power.floatValue(), speedValue.floatValue());
            }
            tvMeta.setText("环形缓冲 180 点 · 已采 " + trend.count() + " 点");
            tvLegendPower.setText(power == null ? "功率%" : "功率% " + Ui.fmt2(power));
            tvLegendSpeed.setText(speedValue == null ? "流水线速度 m/min"
                    : "流水线速度 m/min " + Ui.fmt2(speedValue));
        });
    }

    private void setMetric(TextView tv, Double value) {
        tv.setText(value == null ? "—" : Ui.fmt2(value));
    }
}
