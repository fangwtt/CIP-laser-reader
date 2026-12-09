package com.dsh.cipreader;

import android.app.Activity;
import android.app.AlertDialog;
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

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Dedicated settings screen: connection, liquid-glass appearance and tools. */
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

        findViewById(R.id.tvBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnSave).setOnClickListener(v -> saveConnection());
        findViewById(R.id.btnTest).setOnClickListener(v -> testConnection());
        findViewById(R.id.btnApplyAppearance).setOnClickListener(v -> applyAppearance());
        findViewById(R.id.btnAuto).setOnClickListener(v ->
                startActivity(new Intent(this, AutoSwitchActivity.class)));

        ArrayAdapter<String> modeAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                new String[]{"标准 UCMM", "连接型 Forward Open"});
        modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spMode.setAdapter(modeAdapter);
        spMode.setSelection(CipSettings.connectedMode(this) ? 1 : 0);
        etIp.setText(CipSettings.host(this));
        etPort.setText(Integer.toString(CipSettings.port(this)));

        ArrayAdapter<String> glassAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                new String[]{"液态玻璃", "模糊", "亚克力", "纯色"});
        glassAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spGlassMode.setAdapter(glassAdapter);
        spGlassMode.setSelection(GlassTheme.mode(this));
        sbBlur.setProgress(GlassTheme.blur(this));
        sbConcentration.setProgress(GlassTheme.concentration(this));
        sbDepth.setProgress(GlassTheme.depth(this));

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
            }
        };
        sbBlur.setOnSeekBarChangeListener(listener);
        sbConcentration.setOnSeekBarChangeListener(listener);
        sbDepth.setOnSeekBarChangeListener(listener);
        updateLabels();

        GlassTheme.applyActivity(this);
        styleControls();
    }

    private void styleControls() {
        GlassTheme.styleCard(findViewById(R.id.cardConnection));
        GlassTheme.styleCard(findViewById(R.id.cardAppearance));
        GlassTheme.styleCard(findViewById(R.id.cardMore));
        GlassTheme.styleInput(etIp);
        GlassTheme.styleInput(etPort);
        GlassTheme.styleInput(spMode);
        GlassTheme.styleInput(spGlassMode);
        GlassTheme.styleButton(findViewById(R.id.btnSave), GlassDrawable.STYLE_PRIMARY);
        GlassTheme.styleButton(findViewById(R.id.btnTest), GlassDrawable.STYLE_SECONDARY);
        GlassTheme.styleButton(findViewById(R.id.btnApplyAppearance), GlassDrawable.STYLE_PRIMARY);
        GlassTheme.styleButton(findViewById(R.id.btnAuto), GlassDrawable.STYLE_SECONDARY);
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

    private void applyAppearance() {
        GlassTheme.save(this, spGlassMode.getSelectedItemPosition(),
                sbBlur.getProgress(), sbConcentration.getProgress(), sbDepth.getProgress());
        setResult(RESULT_OK);
        GlassTheme.applyActivity(this);
        styleControls();
        toast("外观已应用");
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
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }
}
