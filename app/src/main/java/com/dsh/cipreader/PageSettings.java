package com.dsh.cipreader;

import android.app.AlertDialog;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import com.dsh.cip.CipClient;
import com.dsh.cip.TagChunk;
import com.dsh.cip.ValueType;

/** 设置页（内嵌内容页，底栏保持可见）。 */
public final class PageSettings {
    private final Context ctx;
    private final CipSession session;
    private final Runnable onSaved;
    private boolean destroyed;
    private TextView tvLevel;
    private EditText etIp;
    private EditText etPort;
    private Spinner spMode;
    private final TextView[] countChips = new TextView[8];

    public PageSettings(Context ctx, CipSession session, Runnable onSaved) {
        this.ctx = ctx;
        this.session = session;
        this.onSaved = onSaved;
    }

    public View build() {
        ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(true);
        LinearLayout column = new LinearLayout(ctx);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 12), Ui.dp(ctx, 16), Ui.dp(ctx, 16));
        scroll.addView(column, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        column.addView(buildLevelCard());
        column.addView(buildLaserCountCard());
        column.addView(buildConnectionCard());
        column.addView(buildAboutCard());
        return scroll;
    }

    private View buildLevelCard() {
        LinearLayout card = Ui.card(ctx);
        card.addView(Ui.cardTitle(ctx, "使用者分级"));
        tvLevel = Ui.secondary(ctx, "当前等级：未读取（共用 A[8]）", 12);
        tvLevel.setPadding(0, Ui.dp(ctx, 6), 0, 0);
        card.addView(tvLevel);
        Button btnRead = Ui.secondaryButton(ctx, "读取等级");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(ctx, 40));
        lp.setMargins(0, Ui.dp(ctx, 10), 0, 0);
        card.addView(btnRead, lp);
        btnRead.setOnClickListener(v -> readLevel());
        return card;
    }

    private View buildLaserCountCard() {
        LinearLayout card = Ui.card(ctx);
        card.addView(Ui.cardTitle(ctx, "激光数量（显示 L1~Ln）"));
        HorizontalScrollView hsv = new HorizontalScrollView(ctx);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.setMargins(0, Ui.dp(ctx, 8), 0, 0);
        hsv.addView(row);
        card.addView(hsv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int current = laserCount();
        for (int i = 0; i < 8; i++) {
            final int n = i + 1;
            TextView chip = new TextView(ctx);
            chip.setText("L" + n);
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(12);
            chip.setTextColor(n == current ? 0xFF0060DF : 0xFF6E6E73);
            chip.setBackgroundResource(n == current
                    ? R.drawable.bg_chip_active : R.drawable.bg_toolbar_chip);
            chip.setPadding(Ui.dp(ctx, 14), Ui.dp(ctx, 8), Ui.dp(ctx, 14), Ui.dp(ctx, 8));
            LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            chipLp.setMargins(0, 0, Ui.dp(ctx, 8), 0);
            row.addView(chip, chipLp);
            countChips[i] = chip;
            chip.setOnClickListener(v -> {
                CipSettings.prefs(ctx).edit().putInt("laser_count", n).apply();
                refreshCountChips();
                if (onSaved != null) onSaved.run();
            });
        }
        return card;
    }

    private View buildConnectionCard() {
        LinearLayout card = Ui.card(ctx);
        card.addView(Ui.cardTitle(ctx, "系统设定 · 通讯"));
        TextView ipLabel = Ui.secondary(ctx, "IP 地址", 11);
        ipLabel.setPadding(0, Ui.dp(ctx, 8), 0, 0);
        card.addView(ipLabel);
        etIp = new EditText(ctx);
        etIp.setSingleLine(true);
        etIp.setBackgroundResource(R.drawable.bg_input);
        etIp.setPadding(Ui.dp(ctx, 10), 0, Ui.dp(ctx, 10), 0);
        etIp.setTextSize(13);
        etIp.setTextColor(0xFF1D1D1F);
        etIp.setText(CipSettings.host(ctx));
        card.addView(etIp, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 40)));

        TextView portLabel = Ui.secondary(ctx, "端口", 11);
        portLabel.setPadding(0, Ui.dp(ctx, 8), 0, 0);
        card.addView(portLabel);
        etPort = new EditText(ctx);
        etPort.setSingleLine(true);
        etPort.setBackgroundResource(R.drawable.bg_input);
        etPort.setPadding(Ui.dp(ctx, 10), 0, Ui.dp(ctx, 10), 0);
        etPort.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        etPort.setTextSize(13);
        etPort.setTextColor(0xFF1D1D1F);
        etPort.setText(Integer.toString(CipSettings.port(ctx)));
        card.addView(etPort, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 40)));

        TextView modeLabel = Ui.secondary(ctx, "会话模式", 11);
        modeLabel.setPadding(0, Ui.dp(ctx, 8), 0, 0);
        card.addView(modeLabel);
        spMode = new Spinner(ctx);
        ArrayAdapter<String> modeAdapter = new ArrayAdapter<>(ctx,
                android.R.layout.simple_spinner_item,
                new String[]{"标准 UCMM", "连接型 Forward Open"});
        modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spMode.setAdapter(modeAdapter);
        spMode.setSelection(CipSettings.connectedMode(ctx) ? 1 : 0);
        GlassTheme.styleInput(spMode);
        card.addView(spMode, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 40)));

        LinearLayout buttons = new LinearLayout(ctx);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnRowLp.setMargins(0, Ui.dp(ctx, 12), 0, 0);
        card.addView(buttons, btnRowLp);
        Button btnSave = Ui.primary(ctx, "保存连接");
        buttons.addView(btnSave, new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f));
        Button btnTest = Ui.secondaryButton(ctx, "测试连接");
        LinearLayout.LayoutParams testLp = new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f);
        testLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        buttons.addView(btnTest, testLp);

        btnSave.setOnClickListener(v -> saveConnection());
        btnTest.setOnClickListener(v -> testConnection());
        return card;
    }

    private View buildAboutCard() {
        LinearLayout card = Ui.card(ctx);
        card.addView(Ui.cardTitle(ctx, "关于"));
        TextView about = Ui.secondary(ctx,
                "CIP激光通讯 v4.6\n协议：EtherNet/IP CIP（单地址读写，索引段 0x29+00+16位小端）\n"
                        + "写入：参数自动回读比对；套用 A[7] 不回读。", 12);
        about.setLineSpacing(Ui.dp(ctx, 4), 1f);
        about.setPadding(0, Ui.dp(ctx, 6), 0, 0);
        card.addView(about);
        return card;
    }

    private int laserCount() {
        return Math.max(1, Math.min(8, CipSettings.prefs(ctx).getInt("laser_count", 8)));
    }

    private void refreshCountChips() {
        int current = laserCount();
        for (int i = 0; i < 8; i++) {
            if (countChips[i] == null) continue;
            countChips[i].setTextColor(i + 1 == current ? 0xFF0060DF : 0xFF6E6E73);
            countChips[i].setBackgroundResource(i + 1 == current
                    ? R.drawable.bg_chip_active : R.drawable.bg_toolbar_chip);
        }
    }

    private void saveConnection() {
        try {
            String host = etIp.getText().toString().trim();
            int port = Integer.parseInt(etPort.getText().toString().trim());
            if (host.isEmpty()) throw new NumberFormatException();
            CipSettings.save(ctx, host, port, spMode.getSelectedItemPosition() == 1);
            Ui.toast(ctx, "连接设置已保存");
            if (onSaved != null) onSaved.run();
        } catch (NumberFormatException e) {
            Ui.toast(ctx, "请输入有效的 IP 和端口（1~65535）");
        }
    }

    private void testConnection() {
        saveConnectionQuiet();
        Ui.toast(ctx, "正在测试连接…");
        new Thread(() -> {
            CipClient c = null;
            String message;
            try {
                c = CipSettings.newClient(ctx);
                c.connect();
                message = "连接成功：" + CipSettings.host(ctx) + ":" + CipSettings.port(ctx);
            } catch (Throwable e) {
                String m = e.getMessage();
                message = "连接失败：" + (m == null ? e.getClass().getSimpleName() : m);
            } finally {
                if (c != null) c.close();
            }
            final String result = message;
            Ui.runOnMain(ctx, () -> {
                if (!destroyed) Ui.toast(ctx, result);
            });
        }).start();
    }

    private void saveConnectionQuiet() {
        try {
            String host = etIp.getText().toString().trim();
            int port = Integer.parseInt(etPort.getText().toString().trim());
            if (!host.isEmpty()) {
                CipSettings.save(ctx, host, port, spMode.getSelectedItemPosition() == 1);
            }
        } catch (NumberFormatException ignored) {
        }
    }

    private void readLevel() {
        if (!session.isConnected()) {
            Ui.toast(ctx, "尚未连接设备");
            return;
        }
        session.readRange("A", 8, 1, (tag, index, chunk) -> {
            if (destroyed) return;
            if (chunk != null && !chunk.values.isEmpty()) {
                int level = ((Number) chunk.values.get(0)).intValue();
                String name = level == 0 ? "操作员（只读）" : level == 1
                        ? "工程师（可写参数）" : level == 2 ? "管理员（全部权限）"
                        : "未知（" + level + "）";
                tvLevel.setText("当前等级：" + name + "（A[8]=" + level + "）");
            } else {
                tvLevel.setText("当前等级：未读取（共用 A[8]）");
            }
        });
    }

    public void onVisible(boolean visible) {
        if (visible && tvLevel != null) readLevel();
    }

    public void detach() {
        destroyed = true;
    }
}
