package com.dsh.cipreader;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.dsh.cip.CipClient;
import com.dsh.cip.TagChunk;
import com.dsh.cip.ValueType;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Separate page that walks A1..A8 (or B1..B8) at one parameter index.
 * It reads only; no writes from this page.
 */
public final class AutoSwitchActivity extends Activity {
    private static final int STATUS_IDLE = 0;
    private static final int STATUS_CONNECTING = 1;
    private static final int STATUS_OK = 2;
    private static final int STATUS_ERROR = 3;

    private TextView tvStatus;
    private TextView tvParam;
    private TextView tvFooter;
    private Spinner spSection;
    private EditText etIndex;
    private EditText etInterval;
    private Button btnReadAll;
    private Button btnStart;
    private ListView listLasers;

    private Catalog catalog;
    private LaserAdapter adapter;
    private CipClient client;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private String section = CatalogEntry.SECTION_A;
    private int index = 0;
    private int intervalMs = 1000;
    private int current = 1;
    private boolean active;
    private boolean busy;
    private boolean destroyed;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!active || destroyed) return;
            readOne(current, true);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_auto_switch);

        catalog = Catalog.get(this);
        tvStatus = findViewById(R.id.tvStatus);
        tvParam = findViewById(R.id.tvParam);
        tvFooter = findViewById(R.id.tvFooter);
        spSection = findViewById(R.id.spSection);
        etIndex = findViewById(R.id.etIndex);
        etInterval = findViewById(R.id.etInterval);
        btnReadAll = findViewById(R.id.btnReadAll);
        btnStart = findViewById(R.id.btnStart);
        listLasers = findViewById(R.id.listLasers);
        TextView tvBack = findViewById(R.id.tvBack);

        adapter = new LaserAdapter(this);
        listLasers.setAdapter(adapter);

        String savedSection = CipSettings.prefs(this).getString("auto_section",
                CatalogEntry.SECTION_A);
        if (!CatalogEntry.SECTION_B.equals(savedSection)) savedSection = CatalogEntry.SECTION_A;
        section = savedSection;
        index = Math.max(0, CipSettings.prefs(this).getInt("auto_index", 0));
        intervalMs = Math.max(300, CipSettings.prefs(this).getInt("auto_interval", 1000));
        if (getIntent().hasExtra("section")) {
            String extra = getIntent().getStringExtra("section");
            if (CatalogEntry.SECTION_B.equals(extra)) section = CatalogEntry.SECTION_B;
            else if (CatalogEntry.SECTION_A.equals(extra)) section = CatalogEntry.SECTION_A;
        }
        if (getIntent().hasExtra("index")) {
            index = getIntent().getIntExtra("index", index);
        }
        int maxIndex = CatalogEntry.SECTION_B.equals(section) ? 499 : 503;
        index = Math.max(0, Math.min(maxIndex, index));

        ArrayAdapter<String> sectionAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                new String[]{"A 激光", "B 極耳"});
        sectionAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spSection.setAdapter(sectionAdapter);
        spSection.setSelection(CatalogEntry.SECTION_B.equals(section) ? 1 : 0);
        etIndex.setText(Integer.toString(index));
        etInterval.setText(Integer.toString(intervalMs));

        updateParamInfo();
        updateStatus(STATUS_IDLE, getString(R.string.status_idle));
        updateButtons();

        tvBack.setOnClickListener(v -> finish());
        spSection.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                String next = position == 1 ? CatalogEntry.SECTION_B : CatalogEntry.SECTION_A;
                if (next.equals(section)) return;
                section = next;
                stopAuto();
                int maxIndex = CatalogEntry.SECTION_B.equals(section) ? 499 : 503;
                if (index > maxIndex) index = maxIndex;
                etIndex.setText(Integer.toString(index));
                clearValues();
                updateParamInfo();
                saveState();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        etIndex.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) applyIndexFromInput();
        });
        etInterval.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) applyIntervalFromInput();
        });
        btnReadAll.setOnClickListener(v -> {
            if (busy) return;
            applyIndexFromInput();
            applyIntervalFromInput();
            readAll();
        });
        btnStart.setOnClickListener(v -> {
            if (active) {
                stopAuto();
                updateStatus(STATUS_IDLE, "已停止");
            } else {
                startAuto();
            }
        });
        GlassTheme.applyActivity(this);
    }

    private void updateParamInfo() {
        CatalogEntry entry = catalog.findBySectionIndex(section, index);
        String name = entry == null ? "索引超出范围" : entry.name;
        String unit = entry == null || entry.unit.isEmpty() ? "" : " · " + entry.unit;
        tvParam.setText("参数：" + name + unit + " · " + prefix() + "1–" + prefix()
                + "8[" + index + "]");
        adapter.setParam(section, index, name + unit);
    }

    private String prefix() {
        return CatalogEntry.SECTION_B.equals(section) ? "B" : "A";
    }

    private void applyIndexFromInput() {
        try {
            int value = Integer.parseInt(etIndex.getText().toString().trim());
            int max = CatalogEntry.SECTION_B.equals(section) ? 499 : 503;
            if (value < 0 || value > max) {
                toast("索引范围为 0–" + max);
                etIndex.setText(Integer.toString(index));
                return;
            }
            if (value != index) {
                index = value;
                stopAuto();
                clearValues();
                updateParamInfo();
                saveState();
            }
        } catch (NumberFormatException e) {
            toast("请输入有效索引");
            etIndex.setText(Integer.toString(index));
        }
    }

    private void applyIntervalFromInput() {
        try {
            int value = Integer.parseInt(etInterval.getText().toString().trim());
            if (value < 300 || value > 600000) {
                toast("间隔范围为 300–600000 ms");
                etInterval.setText(Integer.toString(intervalMs));
                return;
            }
            intervalMs = value;
            saveState();
        } catch (NumberFormatException e) {
            toast("请输入有效间隔");
            etInterval.setText(Integer.toString(intervalMs));
        }
    }

    private void saveState() {
        CipSettings.prefs(this).edit()
                .putString("auto_section", section)
                .putInt("auto_index", index)
                .putInt("auto_interval", intervalMs)
                .apply();
    }

    private void startAuto() {
        if (busy) return;
        applyIndexFromInput();
        applyIntervalFromInput();
        if (catalog.findBySectionIndex(section, index) == null) {
            toast("索引超出范围");
            return;
        }
        active = true;
        current = 1;
        adapter.setCurrent(current);
        updateStatus(STATUS_CONNECTING, getString(R.string.status_connecting));
        updateButtons();
        busy = true;
        io.execute(() -> {
            try {
                ensureClient();
                main.post(() -> {
                    if (destroyed) return;
                    busy = false;
                    updateStatus(STATUS_OK, "巡检中");
                    updateButtons();
                    scheduleTick(0);
                });
            } catch (Throwable e) {
                closeClient();
                final String message = friendlyError(e);
                main.post(() -> {
                    busy = false;
                    if (!active) {
                        updateButtons();
                        return;
                    }
                    active = false;
                    updateStatus(STATUS_ERROR, getString(R.string.status_error));
                    updateButtons();
                    toast(message);
                });
            }
        });
    }

    private void stopAuto() {
        active = false;
        main.removeCallbacks(tick);
        updateButtons();
        closeClient();
        if (!destroyed) updateStatus(STATUS_IDLE, "已停止");
    }

    private void scheduleTick(long delay) {
        main.removeCallbacks(tick);
        if (active && !destroyed) main.postDelayed(tick, Math.max(0, delay));
    }

    private void readOne(int laser, boolean advance) {
        if (busy || !active) return;
        CatalogEntry entry = catalog.findBySectionIndex(section, index);
        if (entry == null) {
            stopAuto();
            toast("索引超出范围");
            return;
        }
        busy = true;
        updateButtons();
        io.execute(() -> {
            try {
                ensureClient();
                TagChunk chunk = client.readTag(entry.tag(laser), entry.index, 1, ValueType.AUTO);
                ValueFormat format = FormatStore.get(this, entry.id);
                ValueRef ref = new ValueRef(chunk, 0);
                String value = ref.format(format);
                String type = ref.typeLabel(format);
                main.post(() -> {
                    if (destroyed) return;
                    busy = false;
                    adapter.setValue(laser, value, type);
                    adapter.setCurrent(laser);
                    current = advance ? (laser % 8) + 1 : laser;
                    updateStatus(STATUS_OK, "巡检中");
                    tvFooter.setText("上次：激光 " + laser + " · " + prefix() + laser
                            + "[" + index + "] · "
                            + new SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                            .format(new Date()));
                    updateButtons();
                    if (active) {
                        adapter.setCurrent(current);
                        scheduleTick(intervalMs);
                    }
                });
            } catch (Throwable e) {
                closeClient();
                final String message = friendlyError(e);
                main.post(() -> {
                    busy = false;
                    if (!active) {
                        updateButtons();
                        return;
                    }
                    active = false;
                    updateStatus(STATUS_ERROR, getString(R.string.status_error));
                    updateButtons();
                    toast(message);
                });
            }
        });
    }

    private void readAll() {
        if (catalog.findBySectionIndex(section, index) == null) {
            toast("索引超出范围");
            return;
        }
        active = false;
        main.removeCallbacks(tick);
        busy = true;
        updateButtons();
        updateStatus(STATUS_CONNECTING, getString(R.string.status_connecting));
        final CatalogEntry entry = catalog.findBySectionIndex(section, index);
        io.execute(() -> {
            try {
                ensureClient();
                for (int laser = 1; laser <= 8; laser++) {
                    final int n = laser;
                    TagChunk chunk = client.readTag(entry.tag(n), entry.index, 1, ValueType.AUTO);
                    ValueFormat format = FormatStore.get(this, entry.id);
                    ValueRef ref = new ValueRef(chunk, 0);
                    String value = ref.format(format);
                    String type = ref.typeLabel(format);
                    main.post(() -> {
                        if (destroyed) return;
                        adapter.setValue(n, value, type);
                        adapter.setCurrent(n);
                        tvFooter.setText("已读取 " + n + "/8 · 激光 " + n);
                    });
                }
                main.post(() -> {
                    if (destroyed) return;
                    busy = false;
                    updateStatus(STATUS_OK, "已读取 8 台");
                    updateButtons();
                });
            } catch (Throwable e) {
                closeClient();
                final String message = friendlyError(e);
                main.post(() -> {
                    if (destroyed) return;
                    busy = false;
                    updateStatus(STATUS_ERROR, getString(R.string.status_error));
                    updateButtons();
                    toast(message);
                });
            }
        });
    }

    private void ensureClient() throws Exception {
        String host = CipSettings.host(this);
        int port = CipSettings.port(this);
        boolean mode = CipSettings.connectedMode(this);
        if (client != null && client.isConnected() && client.matches(host, port, mode)) {
            return;
        }
        if (client != null) client.close();
        CipClient fresh = new CipClient(host, port, 4000, mode);
        fresh.connect();
        client = fresh;
    }

    private void closeClient() {
        CipClient currentClient = client;
        client = null;
        if (currentClient != null) {
            try {
                currentClient.close();
            } catch (RuntimeException ignored) {
            }
        }
    }

    private void clearValues() {
        adapter.clearValues();
        adapter.setCurrent(1);
        current = 1;
        tvFooter.setText("等待开始");
    }

    private void updateButtons() {
        spSection.setEnabled(!busy && !active);
        etIndex.setEnabled(!busy && !active);
        etInterval.setEnabled(!busy && !active);
        btnReadAll.setEnabled(!busy && !active);
        btnStart.setText(active ? "停止巡检" : "开始自动巡检");
    }

    private void updateStatus(int state, String text) {
        tvStatus.setText(text);
        switch (state) {
            case STATUS_OK:
                tvStatus.setBackgroundResource(R.drawable.bg_chip_ok);
                tvStatus.setTextColor(0xFF166534);
                break;
            case STATUS_ERROR:
                tvStatus.setBackgroundResource(R.drawable.bg_chip_error);
                tvStatus.setTextColor(0xFF991B1B);
                break;
            case STATUS_CONNECTING:
                tvStatus.setBackgroundResource(R.drawable.bg_chip_warn);
                tvStatus.setTextColor(0xFF92400E);
                break;
            default:
                tvStatus.setBackgroundResource(R.drawable.bg_chip_idle);
                tvStatus.setTextColor(0xFF6E6E73);
                break;
        }
    }

    private String friendlyError(Throwable e) {
        if (e == null) return "未知错误";
        String message = e.getMessage();
        return message == null || message.trim().isEmpty()
                ? e.getClass().getSimpleName() : message;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onPause() {
        if (active) stopAuto();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        active = false;
        main.removeCallbacks(tick);
        closeClient();
        io.shutdownNow();
        super.onDestroy();
    }
}
