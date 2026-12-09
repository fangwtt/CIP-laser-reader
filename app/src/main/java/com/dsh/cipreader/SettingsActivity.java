package com.dsh.cipreader;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.dsh.cip.CipClient;
import com.dsh.cip.TagChunk;
import com.dsh.cip.ValueType;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 设置页（DESIGN-LOGIC §6）：软件底部三页签折叠为三个分组区块
 * 「使用者分级 / 系统设定 / 进阶设定」+ 关于。
 */
public final class SettingsActivity extends Activity {
    private EditText etIp;
    private EditText etPort;
    private Spinner spMode;
    private Spinner spGlassMode;
    private SeekBar sbBlur;
    private SeekBar sbConcentration;
    private SeekBar sbDepth;
    private TextView tvBlur;
    private TextView tvConc;
    private TextView tvDepth;
    private TextView tvUserLevel;
    private LinearLayout laserCountHost;
    private final TextView[] laserCountChips = new TextView[8];
    private int laserCount;
    private boolean destroyed;
    private boolean initializingGlass = true;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        etIp = findViewById(R.id.etIp);
        etPort = findViewById(R.id.etPort);
        spMode = findViewById(R.id.spMode);
        spGlassMode = findViewById(R.id.spGlassMode);
        sbBlur = findViewById(R.id.sbBlur);
        sbConcentration = findViewById(R.id.sbConcentration);
        sbDepth = findViewById(R.id.sbDepth);
        tvBlur = findViewById(R.id.tvBlurValue);
        tvConc = findViewById(R.id.tvConcValue);
        tvDepth = findViewById(R.id.tvDepthValue);
        tvUserLevel = findViewById(R.id.tvUserLevel);
        laserCountHost = findViewById(R.id.laserCountHost);

        findViewById(R.id.tvBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnSave).setOnClickListener(v -> saveConnection());
        findViewById(R.id.btnTest).setOnClickListener(v -> testConnection());
        findViewById(R.id.btnApplyAppearance).setOnClickListener(v -> applyAppearance());
        findViewById(R.id.btnAuto).setOnClickListener(v ->
                startActivity(new Intent(this, AutoSwitchActivity.class)));
        findViewById(R.id.btnReadLevel).setOnClickListener(v -> readUserLevel());

        ArrayAdapter<String> modeAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                new String[]{"标准 UCMM", "连接型 Forward Open"});
        modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spMode.setAdapter(modeAdapter);
        spMode.setSelection(CipSettings.connectedMode(this) ? 1 : 0);
        etIp.setText(CipSettings.host(this));
        etPort.setText(Integer.toString(CipSettings.port(this)));

        // 激光数量 1~8（chips，存 prefs "laser_count"）
        laserCount = Math.max(1, Math.min(8,
                CipSettings.prefs(this).getInt("laser_count", 8)));
        for (int i = 0; i < 8; i++) {
            final int n = i + 1;
            TextView chip = Ui.chip(this, String.valueOf(n), 40, n == laserCount);
            chip.setOnClickListener(v -> {
                laserCount = n;
                CipSettings.prefs(this).edit().putInt("laser_count", n).apply();
                // 激光数量减少时收紧当前激光
                int current = Math.max(1, Math.min(n,
                        CipSettings.prefs(this).getInt("ui_laser", 1)));
                CipSettings.prefs(this).edit().putInt("ui_laser", current).apply();
                setResult(RESULT_OK);
                updateLaserCountChips();
            });
            laserCountHost.addView(chip);
            laserCountChips[i] = chip;
        }

        final String[] glassLabels = {getString(R.string.glass_liquid),
                getString(R.string.glass_frosted), getString(R.string.glass_acrylic),
                getString(R.string.glass_solid)};
        ArrayAdapter<String> glassAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, glassLabels);
        glassAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spGlassMode.setAdapter(glassAdapter);
        spGlassMode.setSelection(GlassTheme.mode(this));
        // 切换材质 → 自动落到该材质的默认参数（§2.4）
        spGlassMode.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                       int position, long id) {
                if (initializingGlass) return;
                int[] defaults = GlassTheme.modeDefaults(position);
                sbBlur.setProgress(defaults[0]);
                sbConcentration.setProgress(defaults[1]);
                sbDepth.setProgress(defaults[2]);
                updateLabels();
                applyAppearance();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });
        sbBlur.setProgress(GlassTheme.blur(this));
        sbConcentration.setProgress(GlassTheme.concentration(this));
        sbDepth.setProgress(GlassTheme.depth(this));
        initializingGlass = false;

        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                updateLabels();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                // 拉杆松手实时换肤：设置页本身即预览面
                applyAppearance();
            }
        };
        sbBlur.setOnSeekBarChangeListener(listener);
        sbConcentration.setOnSeekBarChangeListener(listener);
        sbDepth.setOnSeekBarChangeListener(listener);
        updateLabels();

        GlassTheme.applyActivity(this);
        styleControls();
        overridePendingTransition(0, 0);
    }

    private void styleControls() {
        GlassTheme.styleCard(findViewById(R.id.cardLevel));
        GlassTheme.styleCard(findViewById(R.id.cardConnection));
        GlassTheme.styleCard(findViewById(R.id.cardAppearance));
        GlassTheme.styleCard(findViewById(R.id.cardMore));
        GlassTheme.styleCard(findViewById(R.id.cardAbout));
        GlassTheme.styleInput(etIp);
        GlassTheme.styleInput(etPort);
        GlassTheme.styleInput(spMode);
        GlassTheme.styleInput(spGlassMode);
        GlassTheme.styleButton(findViewById(R.id.btnSave), GlassDrawable.STYLE_PRIMARY);
        GlassTheme.styleButton(findViewById(R.id.btnTest), GlassDrawable.STYLE_SECONDARY);
        GlassTheme.styleButton(findViewById(R.id.btnApplyAppearance), GlassDrawable.STYLE_PRIMARY);
        GlassTheme.styleButton(findViewById(R.id.btnAuto), GlassDrawable.STYLE_SECONDARY);
        GlassTheme.styleButton(findViewById(R.id.btnReadLevel), GlassDrawable.STYLE_SECONDARY);
    }

    private void updateLaserCountChips() {
        for (int i = 0; i < laserCountChips.length; i++) {
            boolean selected = (i + 1) == laserCount;
            laserCountChips[i].setTextColor(selected ? 0xFF0060DF : 0xFF6E6E73);
            laserCountChips[i].setBackgroundResource(selected
                    ? R.drawable.bg_chip_active : R.drawable.bg_toolbar_chip);
        }
    }

    private void updateLabels() {
        tvBlur.setText(sbBlur.getProgress() + "%");
        tvConc.setText(sbConcentration.getProgress() + "%");
        tvDepth.setText(sbDepth.getProgress() + "%");
    }

    private void saveConnection() {
        try {
            String host = etIp.getText().toString().trim();
            int port = parsePort(etPort.getText().toString());
            if (host.isEmpty()) throw new IllegalArgumentException("请输入 IP 地址");
            CipSettings.save(this, host, port, spMode.getSelectedItemPosition() == 1);
            setResult(RESULT_OK);
            toast("连接设置已保存");
        } catch (IllegalArgumentException e) {
            toast(e.getMessage());
        }
    }

    private int parsePort(String text) {
        try {
            int port = Integer.parseInt(text.trim());
            if (port < 1 || port > 65535) throw new NumberFormatException();
            return port;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("端口号范围为 1–65535");
        }
    }

    private void testConnection() {
        try {
            String host = etIp.getText().toString().trim();
            int port = parsePort(etPort.getText().toString());
            if (host.isEmpty()) throw new IllegalArgumentException("请输入 IP 地址");
            boolean connected = spMode.getSelectedItemPosition() == 1;
            CipSettings.save(this, host, port, connected);
            setResult(RESULT_OK);
            toast("正在测试连接…");
            io.execute(() -> {
                CipClient test = null;
                String message;
                try {
                    test = new CipClient(host, port, 4000, connected);
                    test.connect();
                    message = "连接成功：" + host + ":" + port;
                } catch (Throwable e) {
                    message = "连接失败：" + friendly(e);
                } finally {
                    if (test != null) test.close();
                }
                final String result = message;
                runOnUiThread(() -> toast(result));
            });
        } catch (IllegalArgumentException e) {
            toast(e.getMessage());
        }
    }

    /** 使用者分级：读共用 A[8]（0 操作员 / 1 工程师 / 2 管理员）。 */
    private void readUserLevel() {
        saveConnectionQuiet();
        toast("正在读取使用者分级…");
        io.execute(() -> {
            CipClient c = null;
            try {
                c = CipSettings.newClient(this);
                c.connect();
                TagChunk chunk = c.readTag("A", 8, 1, ValueType.AUTO);
                final String text;
                if (chunk != null && !chunk.values.isEmpty()) {
                    int level = ((Number) chunk.values.get(0)).intValue();
                    String name = level == 0 ? "操作员（只读）" : level == 1
                            ? "工程师（可写参数）" : level == 2 ? "管理员（全部权限）"
                            : "未知（" + level + "）";
                    text = "当前等级：" + name + "（A[8]=" + level + "）";
                } else {
                    text = "当前等级：未读取";
                }
                runOnUiThread(() -> {
                    if (!destroyed) tvUserLevel.setText(text);
                });
            } catch (Throwable e) {
                runOnUiThread(() -> {
                    if (!destroyed) {
                        tvUserLevel.setText("当前等级：未读取");
                        toast("尚未连接设备，请先在连接设置中测试连接");
                    }
                });
            } finally {
                if (c != null) c.close();
            }
        });
    }

    private void saveConnectionQuiet() {
        try {
            String host = etIp.getText().toString().trim();
            int port = parsePort(etPort.getText().toString());
            if (!host.isEmpty()) {
                CipSettings.save(this, host, port, spMode.getSelectedItemPosition() == 1);
                setResult(RESULT_OK);
            }
        } catch (IllegalArgumentException ignored) {
        }
    }

    private void applyAppearance() {
        GlassTheme.save(this, spGlassMode.getSelectedItemPosition(),
                sbBlur.getProgress(), sbConcentration.getProgress(), sbDepth.getProgress());
        setResult(RESULT_OK);
        GlassTheme.applyActivity(this);
        styleControls();
        overridePendingTransition(0, 0);
    }

    private String friendly(Throwable e) {
        String message = e == null ? null : e.getMessage();
        return message == null || message.trim().isEmpty()
                ? (e == null ? "未知错误" : e.getClass().getSimpleName()) : message;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(0, 0);
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        io.shutdownNow();
        super.onDestroy();
    }
}
