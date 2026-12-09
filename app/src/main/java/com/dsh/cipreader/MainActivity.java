package com.dsh.cipreader;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.NumberPicker;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.dsh.cip.CipClient;
import com.dsh.cip.TagChunk;
import com.dsh.cip.ValueType;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {

    private static final int PAGE_SIZE = 50;
    private static final int REQ_WRITE_STORAGE = 100;
    private static final int REQ_SETTINGS = 200;
    private static final int STATUS_IDLE = 0;
    private static final int STATUS_CONNECTING = 1;
    private static final int STATUS_OK = 2;
    private static final int STATUS_ERROR = 3;

    private static final int TAB_HOME = 0;
    private static final int TAB_DATA = 1;

    private static final String[] A_KEYS = {"common", "laser", "marking", "lens", "tab",
            "shape", "hole", "io", "device", "preview", "correction", "command",
            "pole_a", "reserved"};

    private SharedPreferences prefs;
    private Catalog catalog;
    private int laser = 1;
    private int type = 0; // 0=A, 1=B, 2=C, 3=D
    private int subgroup = 1;
    private String aGroup = "laser";
    private String group = "laser";
    private int tab = TAB_HOME;
    private int page = 0;
    private int totalPages = 1;
    private List<CatalogEntry> pageEntries = new ArrayList<>();
    private final Set<String> selected = new LinkedHashSet<>();
    private final Map<String, String> values = new HashMap<>();
    private final Map<String, String> types = new HashMap<>();
    private final Map<String, ValueRef> valueRefs = new HashMap<>();
    private final Map<String, ValueType> actualTypes = new HashMap<>();
    private final Map<String, ValueFormat> formatCache = new HashMap<>();

    private TextView tvStatus;
    private TextView tvGroupInfo;
    private TextView tvSelected;
    private TextView tvPage;
    private TextView tvExport;
    private SlidingTabBar slidingTabs;
    private SegmentedControl typeControl;
    private Spinner spLaser;
    private Spinner spSubtype;
    private TextView tvSubtypeLabel;
    private LinearLayout rowSubtype;
    private LinearLayout actionBar;
    private Button btnPrimary;
    private Button btnSecondary;
    private Button btnBatchRead;
    private Button btnBatchWrite;
    private Button btnApply;
    private Button btnPrev;
    private Button btnNext;
    private CheckBox cbAll;
    private ListView listEntries;
    private TextView tvEmpty;

    private EntryAdapter adapter;
    private volatile CipClient client;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean running;
    private boolean destroyed;
    private boolean updatingSelectAll;
    private boolean updatingSubtype;
    private int generation;
    private boolean pendingExport;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = CipSettings.prefs(this);
        catalog = Catalog.get(this);
        laser = Math.max(1, Math.min(8, prefs.getInt("ui_laser", 1)));
        type = Math.max(0, Math.min(3, prefs.getInt("ui_type", 0)));
        subgroup = Math.max(1, Math.min(100, prefs.getInt("ui_subgroup", 1)));
        aGroup = prefs.getString("ui_a_group", "laser");
        if (indexOf(A_KEYS, aGroup) < 0) aGroup = "laser";

        tvStatus = findViewById(R.id.tvStatus);
        tvGroupInfo = findViewById(R.id.tvGroupInfo);
        tvSelected = findViewById(R.id.tvSelected);
        tvPage = findViewById(R.id.tvPage);
        tvExport = findViewById(R.id.tvExport);
        slidingTabs = findViewById(R.id.slidingTabs);
        typeControl = findViewById(R.id.typeControl);
        spLaser = findViewById(R.id.spLaser);
        spSubtype = findViewById(R.id.spSubtype);
        tvSubtypeLabel = findViewById(R.id.tvSubtypeLabel);
        rowSubtype = findViewById(R.id.rowSubtype);
        actionBar = findViewById(R.id.actionBar);
        btnPrimary = findViewById(R.id.btnPrimary);
        btnSecondary = findViewById(R.id.btnSecondary);
        btnBatchRead = findViewById(R.id.btnBatchRead);
        btnBatchWrite = findViewById(R.id.btnBatchWrite);
        btnApply = findViewById(R.id.btnApply);
        btnPrev = findViewById(R.id.btnPrev);
        btnNext = findViewById(R.id.btnNext);
        cbAll = findViewById(R.id.cbAll);
        listEntries = findViewById(R.id.listEntries);
        tvEmpty = findViewById(R.id.tvEmpty);

        ArrayAdapter<String> laserAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                new String[]{"L1", "L2", "L3", "L4", "L5", "L6", "L7", "L8"});
        laserAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spLaser.setAdapter(laserAdapter);
        spLaser.setSelection(laser - 1);

        adapter = new EntryAdapter(this, values, new EntryAdapter.Listener() {
            @Override
            public void onToggle(CatalogEntry entry, boolean checked) {
                if (running) return;
                if (checked) selected.add(entry.id);
                else selected.remove(entry.id);
                updateSelectionState();
            }

            @Override
            public void onClick(CatalogEntry entry) {
                if (!running) showDetailDialog(entry);
            }

            @Override
            public void onWrite(CatalogEntry entry) {
                if (!running && tab == TAB_DATA) writeSingleFromRow(entry);
            }
        });
        listEntries.setAdapter(adapter);

        configureType();
        setupListeners();
        slidingTabs.setListener(this::onBottomTabSelected);
        slidingTabs.setSelectedTab(TAB_HOME);
        applyMode();
        loadPage();
        GlassTheme.applyActivity(this);
        updateStatus(STATUS_IDLE, getString(R.string.status_idle));
    }

    private void setupListeners() {
        spLaser.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                int next = position + 1;
                if (next == laser) return;
                laser = next;
                clearPageData();
                page = 0;
                prefs.edit().putInt("ui_laser", laser).apply();
                loadPage();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        typeControl.setListener(this::selectType);

        spSubtype.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (updatingSubtype) return;
                if (type == 0) {
                    aGroup = A_KEYS[position];
                    group = aGroup;
                    prefs.edit().putString("ui_a_group", aGroup).apply();
                } else if (type >= 2) {
                    subgroup = position + 1;
                    prefs.edit().putInt("ui_subgroup", subgroup).apply();
                } else {
                    return;
                }
                selected.clear();
                page = 0;
                loadPage();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        btnPrimary.setOnClickListener(v -> {
            if (tab == TAB_DATA && !pageEntries.isEmpty()) readEntries(pageEntries);
        });
        btnSecondary.setOnClickListener(v -> {
            if (tab == TAB_DATA) writeCurrentPage();
        });
        btnBatchRead.setOnClickListener(v -> {
            if (tab == TAB_DATA) batchReadSelected();
        });
        btnBatchWrite.setOnClickListener(v -> {
            if (tab == TAB_DATA) batchWriteSelected();
        });
        btnApply.setOnClickListener(v -> applyParameters());
        btnPrev.setOnClickListener(v -> {
            if (!running && page > 0) {
                page--;
                loadPage();
            }
        });
        btnNext.setOnClickListener(v -> {
            if (!running && page < totalPages - 1) {
                page++;
                loadPage();
            }
        });
        cbAll.setOnCheckedChangeListener((buttonView, checked) -> {
            if (updatingSelectAll || running) return;
            if (checked) for (CatalogEntry entry : pageEntries) selected.add(entry.id);
            else for (CatalogEntry entry : pageEntries) selected.remove(entry.id);
            updateSelectionState();
        });
        tvExport.setOnClickListener(v -> {
            if (!running) exportCurrentPage();
        });
        tvPage.setOnClickListener(v -> {
            if (!running && type < 2) showPageJump();
        });
    }

    private void configureType() {
        if (type == 0) {
            group = aGroup;
            rowSubtype.setVisibility(View.VISIBLE);
            tvSubtypeLabel.setText("功能");
            String[] labels = new String[A_KEYS.length];
            for (int i = 0; i < A_KEYS.length; i++) {
                String label = Catalog.groupLabel(A_KEYS[i]);
                labels[i] = label.startsWith("A ") ? label.substring(2) : label;
            }
            setSubtypeItems(labels, indexOf(A_KEYS, aGroup));
        } else if (type == 1) {
            group = "pole_b";
            rowSubtype.setVisibility(View.GONE);
        } else {
            group = type == 2 ? CatalogEntry.SECTION_C : CatalogEntry.SECTION_D;
            rowSubtype.setVisibility(View.VISIBLE);
            tvSubtypeLabel.setText("参数组");
            String[] labels = new String[100];
            for (int i = 0; i < 100; i++) labels[i] = "参数组 " + (i + 1);
            setSubtypeItems(labels, subgroup - 1);
        }
        typeControl.setSelected(type, false);
    }

    private void setSubtypeItems(String[] labels, int selection) {
        updatingSubtype = true;
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spSubtype.setAdapter(adapter);
        if (selection >= 0 && selection < labels.length) {
            spSubtype.setSelection(selection);
        }
        updatingSubtype = false;
    }

    private void selectType(int next) {
        if (running || next == type) return;
        type = next;
        selected.clear();
        values.clear();
        types.clear();
        valueRefs.clear();
        actualTypes.clear();
        page = 0;
        prefs.edit().putInt("ui_type", type).apply();
        configureType();
        loadPage();
    }

    private void onBottomTabSelected(int index) {
        if (index == 2) {
            openSettings();
            slidingTabs.setSelectedTab(tab);
            return;
        }
        if (running) {
            slidingTabs.setSelectedTab(tab);
            return;
        }
        tab = index;
        applyMode();
        updateButtons();
    }

    private void setTab(int nextTab) {
        if (running || nextTab == tab) return;
        tab = nextTab;
        slidingTabs.setSelectedTab(tab);
        applyMode();
        updateButtons();
    }

    private void applyMode() {
        boolean data = tab == TAB_DATA;
        actionBar.setVisibility(data ? View.VISIBLE : View.GONE);
        cbAll.setVisibility(data ? View.VISIBLE : View.INVISIBLE);
        adapter.setMode(data, data, data);
        updateButtons();
    }

    private void loadPage() {
        boolean grouped = type >= 2;
        List<CatalogEntry> all;
        int pageSize;
        if (grouped) {
            all = catalog.subgroup(group, subgroup);
            pageSize = 16;
            page = 0;
            totalPages = 1;
        } else {
            all = catalog.group(group);
            pageSize = PAGE_SIZE;
            totalPages = Math.max(1, (all.size() + pageSize - 1) / pageSize);
            if (page >= totalPages) page = totalPages - 1;
            if (page < 0) page = 0;
        }
        int from = page * pageSize;
        int to = Math.min(all.size(), from + pageSize);
        pageEntries = new ArrayList<>(all.subList(from, to));
        adapter.setData(pageEntries, laser, selected, types);
        applyMode();
        tvGroupInfo.setText(prefixInfo(all.size()) + (tab == TAB_DATA
                ? " · 数值可直接修改" : ""));
        tvPage.setText(String.format(Locale.getDefault(), "%d / %d", page + 1, totalPages));
        int pageVisibility = grouped ? View.GONE : View.VISIBLE;
        btnPrev.setVisibility(pageVisibility);
        tvPage.setVisibility(pageVisibility);
        btnNext.setVisibility(pageVisibility);
        tvEmpty.setVisibility(pageEntries.isEmpty() ? View.VISIBLE : View.GONE);
        updateSelectionState();
        adapter.refresh();
    }

    private String prefixInfo(int groupSize) {
        if (CatalogEntry.SECTION_COMMON.equals(group)) {
            return "共用 A · " + groupSize + " 项";
        }
        if (type == 1) return "B" + laser + " · 极片参数 · " + groupSize + " 项";
        if (type >= 2) {
            String letter = type == 2 ? "C" : "D";
            return letter + " 全局 · 参数组 " + subgroup + " / 100 · " + groupSize + " 项";
        }
        String label = Catalog.groupLabel(group);
        if (label.startsWith("A ")) label = label.substring(2);
        return "A" + laser + " · " + label + " · " + groupSize + " 项";
    }

    private void updateSelectionState() {
        adapter.refresh();
        tvSelected.setText(String.format(Locale.getDefault(),
                getString(R.string.selected_count), selected.size()));
        boolean all = !pageEntries.isEmpty();
        if (all) {
            for (CatalogEntry entry : pageEntries) {
                if (!selected.contains(entry.id)) {
                    all = false;
                    break;
                }
            }
        }
        updatingSelectAll = true;
        cbAll.setChecked(all);
        updatingSelectAll = false;
        updateButtons();
    }

    private void updateButtons() {
        boolean hasPage = !pageEntries.isEmpty();
        boolean hasSelection = !selected.isEmpty();
        boolean data = tab == TAB_DATA;
        btnPrimary.setEnabled(!running && hasPage && data);
        btnSecondary.setEnabled(!running && hasPage && data);
        btnBatchRead.setEnabled(!running && hasSelection && data);
        btnBatchWrite.setEnabled(!running && hasSelection && data);
        btnApply.setEnabled(!running && data);
        btnPrev.setEnabled(!running && page > 0);
        btnNext.setEnabled(!running && page < totalPages - 1);
        cbAll.setEnabled(!running && hasPage && data);
        spLaser.setEnabled(!running && type < 2
                && !CatalogEntry.SECTION_COMMON.equals(group));
        spLaser.setAlpha(spLaser.isEnabled() ? 1f : 0.45f);
        spSubtype.setEnabled(!running);
        typeControl.setEnabled(!running);
        typeControl.setAlpha(running ? 0.45f : 1f);
        slidingTabs.setEnabled(!running);
        tvExport.setEnabled(!running && hasPage);
        tvExport.setAlpha(!running && hasPage ? 1f : 0.4f);
    }

    private void setRunning(boolean value) {
        running = value;
        updateButtons();
    }

    private List<CatalogEntry> selectedEntries() {
        List<CatalogEntry> result = new ArrayList<>();
        for (String id : selected) {
            CatalogEntry entry = catalog.findById(id);
            if (entry != null) result.add(entry);
        }
        return result;
    }

    private void clearPageData() {
        selected.clear();
        values.clear();
        types.clear();
        valueRefs.clear();
        actualTypes.clear();
    }

    private void readEntries(final List<CatalogEntry> entries) {
        if (entries.isEmpty() || running) return;
        final List<CatalogEntry> snapshot = new ArrayList<>(entries);
        final Map<String, ValueFormat> formats = new HashMap<>();
        for (CatalogEntry entry : snapshot) formats.put(entry.id, formatOf(entry));
        final int laserSnapshot = laser;
        final int gen = ++generation;
        setRunning(true);
        boolean needConnect = client == null || !client.isConnected()
                || !client.matches(CipSettings.host(this), CipSettings.port(this),
                CipSettings.connectedMode(this));
        updateStatus(needConnect ? STATUS_CONNECTING : STATUS_OK,
                getString(needConnect ? R.string.status_connecting : R.string.status_connected));
        tvSelected.setText("正在读取 " + snapshot.size() + " 点…");

        io.execute(() -> {
            try {
                ensureClient();
                Map<String, ValueRef> refs = new LinkedHashMap<>();
                Map<String, ValueType> actual = new LinkedHashMap<>();
                Map<String, String> newValues = new LinkedHashMap<>();
                Map<String, String> newTypes = new LinkedHashMap<>();
                Map<String, List<CatalogEntry>> byTag = new LinkedHashMap<>();
                for (CatalogEntry entry : snapshot) {
                    byTag.computeIfAbsent(entry.tag(laserSnapshot), k -> new ArrayList<>()).add(entry);
                }
                for (Map.Entry<String, List<CatalogEntry>> groupEntry : byTag.entrySet()) {
                    String tag = groupEntry.getKey();
                    List<CatalogEntry> list = groupEntry.getValue();
                    list.sort(Comparator.comparingInt(e -> e.index));
                    int i = 0;
                    while (i < list.size()) {
                        int start = list.get(i).index;
                        int count = 1;
                        while (i + count < list.size()
                                && list.get(i + count).index == start + count
                                && count < 50) {
                            count++;
                        }
                        TagChunk chunk = client.readTag(tag, start, count, ValueType.AUTO);
                        for (int j = 0; j < count && j < chunk.values.size(); j++) {
                            CatalogEntry entry = list.get(i + j);
                            ValueRef ref = new ValueRef(chunk, j);
                            ValueFormat format = formats.get(entry.id);
                            if (format == null) format = ValueFormat.AUTO;
                            refs.put(entry.id, ref);
                            ValueType actualType = ValueType.fromTypeCode(chunk.typeCode);
                            if (actualType != null) actual.put(entry.id, actualType);
                            newValues.put(entry.id, ref.format(format));
                            newTypes.put(entry.id, ref.typeLabel(format));
                        }
                        i += count;
                    }
                }
                final Map<String, ValueRef> finalRefs = refs;
                final Map<String, ValueType> finalActual = actual;
                final Map<String, String> finalValues = newValues;
                final Map<String, String> finalTypes = newTypes;
                main.post(() -> onReadSuccess(gen, finalRefs, finalActual,
                        finalValues, finalTypes, snapshot.size()));
            } catch (Throwable e) {
                closeClient();
                final String message = friendlyError(e);
                main.post(() -> onReadError(gen, message));
            }
        });
    }

    private void onReadSuccess(int gen, Map<String, ValueRef> refs,
                               Map<String, ValueType> actual,
                               Map<String, String> newValues, Map<String, String> newTypes,
                               int count) {
        if (destroyed || gen != generation) return;
        valueRefs.putAll(refs);
        actualTypes.putAll(actual);
        values.putAll(newValues);
        types.putAll(newTypes);
        setRunning(false);
        updateStatus(STATUS_OK, getString(R.string.status_connected));
        updateSelectionState();
        toast("已读取 " + count + " 个地址");
    }

    private void onReadError(int gen, String message) {
        if (destroyed || gen != generation) return;
        setRunning(false);
        updateStatus(STATUS_ERROR, getString(R.string.status_error));
        updateSelectionState();
        toast(message);
    }

    private void ensureClient() throws IOException {
        String host = CipSettings.host(this);
        int port = CipSettings.port(this);
        boolean connected = CipSettings.connectedMode(this);
        CipClient current = client;
        if (current != null && current.isConnected() && current.matches(host, port, connected)) {
            return;
        }
        if (current != null) current.close();
        CipClient fresh = new CipClient(host, port, 4000, connected);
        fresh.connect();
        client = fresh;
    }

    private void closeClient() {
        CipClient current = client;
        client = null;
        if (current != null) {
            try {
                current.close();
            } catch (RuntimeException ignored) {
            }
        }
    }

    private void showDetailDialog(final CatalogEntry entry) {
        final ValueFormat initialFormat = formatOf(entry);
        final String currentValue = values.get(entry.id);
        final ValueRef ref = valueRefs.get(entry.id);
        final ValueFormat[] lastFormat = new ValueFormat[]{initialFormat};

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, dp(4), pad, 0);

        TextView name = new TextView(this);
        name.setText(entry.name);
        name.setTextSize(16);
        name.setTextColor(0xFF0F172A);
        name.setTypeface(name.getTypeface(), android.graphics.Typeface.BOLD);
        root.addView(name);

        TextView address = new TextView(this);
        address.setText(entry.address(laser) + (entry.unit.isEmpty() ? "" : " · " + entry.unit));
        address.setTextSize(11);
        address.setTextColor(0xFF64748B);
        address.setPadding(0, dp(4), 0, 0);
        root.addView(address);

        final TextView current = new TextView(this);
        current.setText("当前：" + (currentValue == null ? "—" : currentValue));
        current.setTextSize(12);
        current.setTextColor(0xFF0F172A);
        current.setPadding(0, dp(10), 0, 0);
        root.addView(current);

        final TextView actual = new TextView(this);
        actual.setText(ref == null ? "尚未读取"
                : "PLC 类型：" + ref.actualType() + " · HEX " + ref.hex());
        actual.setTextSize(9);
        actual.setTextColor(0xFF94A3B8);
        actual.setPadding(0, dp(2), 0, 0);
        root.addView(actual);

        TextView formatLabel = new TextView(this);
        formatLabel.setText("显示 / 写入格式");
        formatLabel.setTextSize(10);
        formatLabel.setTextColor(0xFF64748B);
        formatLabel.setPadding(0, dp(12), 0, 0);
        root.addView(formatLabel);

        final Spinner formatSpinner = new Spinner(this);
        ArrayAdapter<ValueFormat> formatAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, ValueFormat.values());
        formatAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        formatSpinner.setAdapter(formatAdapter);
        formatSpinner.setSelection(initialFormat.ordinal());
        formatSpinner.setBackgroundResource(R.drawable.bg_input);
        root.addView(formatSpinner, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(40)));

        final EditText input = new EditText(this);
        input.setHint("输入新值");
        input.setTextSize(15);
        input.setSingleLine(true);
        input.setBackgroundResource(R.drawable.bg_input);
        input.setPadding(dp(10), 0, dp(10), 0);
        input.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL
                | InputType.TYPE_NUMBER_FLAG_SIGNED);
        if (isNumeric(currentValue)) input.setText(currentValue);
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        inputParams.topMargin = dp(8);
        root.addView(input, inputParams);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(tab == TAB_DATA ? "编辑并写入" : "参数详情")
                .setView(root)
                .setNegativeButton("关闭", null);
        if (tab == TAB_DATA) builder.setPositiveButton("写入", null);
        if (entry.isLaserScoped()) builder.setNeutralButton("巡检", null);
        final AlertDialog dialog = builder.create();
        dialog.setOnShowListener(d -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setSoftInputMode(
                        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            }
            formatSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    ValueFormat format = ValueFormat.values()[position];
                    if (format == lastFormat[0]) return;
                    lastFormat[0] = format;
                    formatCache.put(entry.id, format);
                    FormatStore.set(MainActivity.this, entry.id, format);
                    ValueRef valueRef = valueRefs.get(entry.id);
                    if (valueRef != null) {
                        String formatted = valueRef.format(format);
                        values.put(entry.id, formatted);
                        types.put(entry.id, valueRef.typeLabel(format));
                        current.setText("当前：" + formatted);
                        actual.setText("PLC 类型：" + valueRef.actualType()
                                + " · HEX " + valueRef.hex());
                        if (isNumeric(formatted)) input.setText(formatted);
                        adapter.refresh();
                    }
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {
                }
            });
            if (tab == TAB_DATA) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                    String text = input.getText().toString().trim();
                    if (text.isEmpty()) {
                        toast("请输入写入值");
                        return;
                    }
                    double value;
                    try {
                        value = Double.parseDouble(text);
                    } catch (NumberFormatException e) {
                        toast("数值格式不正确");
                        return;
                    }
                    if (Double.isNaN(value) || Double.isInfinite(value)) {
                        toast("数值格式不正确");
                        return;
                    }
                    confirmSingleWrite(entry, value,
                            (ValueFormat) formatSpinner.getSelectedItem(), dialog);
                });
                Button neutral = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
                if (neutral != null) {
                    neutral.setOnClickListener(v -> {
                        dialog.dismiss();
                        startActivity(new Intent(MainActivity.this, AutoSwitchActivity.class)
                                .putExtra("section", entry.section)
                                .putExtra("index", entry.index));
                    });
                }
            } else {
                Button neutral = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
                if (neutral != null) {
                    neutral.setOnClickListener(v -> {
                        dialog.dismiss();
                        startActivity(new Intent(MainActivity.this, AutoSwitchActivity.class)
                                .putExtra("section", entry.section)
                                .putExtra("index", entry.index));
                    });
                }
            }
        });
        dialog.show();
    }

    private void confirmSingleWrite(final CatalogEntry entry, final double value,
                                    final ValueFormat format, final AlertDialog detail) {
        ValueType writeType = writeTypeFor(entry, format);
        new AlertDialog.Builder(this)
                .setTitle("确认写入")
                .setMessage(entry.name + "\n" + entry.address(laser)
                        + "\n\n写入值：" + TagChunk.formatDouble(value)
                        + "\n类型：" + writeType.name()
                        + "\n\n写入会立即发送到激光软件。")
                .setPositiveButton("写入", (d, w) -> {
                    if (detail != null) detail.dismiss();
                    Map<String, Double> writeValues = new HashMap<>();
                    writeValues.put(entry.id, value);
                    Map<String, ValueFormat> formats = new HashMap<>();
                    formats.put(entry.id, format);
                    List<CatalogEntry> one = Collections.singletonList(entry);
                    performWrites(one, writeValues, formats, true, null);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void writeCurrentPage() {
        if (pageEntries.isEmpty()) {
            toast("当前页没有地址");
            return;
        }
        List<CatalogEntry> entries = new ArrayList<>();
        Map<String, Double> writeValues = new LinkedHashMap<>();
        Map<String, ValueFormat> formats = new HashMap<>();
        for (CatalogEntry entry : pageEntries) {
            Double value = parseNumber(values.get(entry.id));
            if (value == null) {
                toast("请先在读取页读取，再填写有效数值：" + entry.name);
                return;
            }
            entries.add(entry);
            writeValues.put(entry.id, value);
            formats.put(entry.id, formatOf(entry));
        }
        new AlertDialog.Builder(this)
                .setTitle("写入本页")
                .setMessage("将逐个写入当前页 " + entries.size() + " 个地址。\n"
                        + "地址可能不连续，程序会按每个 CIP 地址分别写入；"
                        + "未读取过的地址会先自动读取 PLC 实际数据类型再写入。\n\n"
                        + "写入会立即发送到激光软件，请确认设备处于安全状态。")
                .setPositiveButton("写入本页", (d, w) ->
                        performWrites(entries, writeValues, formats, true, null))
                .setNegativeButton("取消", null)
                .show();
    }

    private void writeSingleFromRow(CatalogEntry entry) {
        Double value = parseNumber(values.get(entry.id));
        if (value == null) {
            toast("请先读取或输入有效数值");
            return;
        }
        confirmSingleWrite(entry, value, formatOf(entry), null);
    }

    private Double parseNumber(String text) {
        if (text == null || text.trim().isEmpty()) return null;
        try {
            double value = Double.parseDouble(text.trim());
            if (Double.isNaN(value) || Double.isInfinite(value)) return null;
            return value;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void batchReadSelected() {
        List<CatalogEntry> chosen = selectedEntries();
        if (chosen.isEmpty()) {
            toast("请先在列表中勾选地址");
            return;
        }
        readEntries(chosen);
    }

    private void batchWriteSelected() {
        if (running) return;
        List<CatalogEntry> chosen = selectedEntries();
        if (chosen.isEmpty()) {
            toast("请先在列表中勾选地址");
            return;
        }
        if (chosen.size() > 100) {
            toast("一次最多批量写入 100 个地址");
            return;
        }
        Map<String, ValueFormat> formats = new HashMap<>();
        for (CatalogEntry entry : chosen) formats.put(entry.id, formatOf(entry));
        BatchWriteDialog.show(this, chosen, laser, values, formats,
                newValues -> confirmBatchWrite(chosen, newValues, formats));
    }

    private void confirmBatchWrite(final List<CatalogEntry> entries,
                                   final Map<String, Double> newValues,
                                   final Map<String, ValueFormat> formats) {
        StringBuilder example = new StringBuilder();
        int shown = 0;
        for (CatalogEntry entry : entries) {
            if (shown >= 4) break;
            if (shown > 0) example.append('\n');
            example.append(entry.address(laser)).append(" = ")
                    .append(TagChunk.formatDouble(newValues.get(entry.id)));
            shown++;
        }
        if (entries.size() > shown) example.append("\n…");
        new AlertDialog.Builder(this)
                .setTitle("确认批量写入")
                .setMessage("将逐个写入 " + entries.size() + " 个地址（地址可能不连续）：\n\n"
                        + example
                        + "\n\n会按每个地址读取到的 CIP 类型写入。"
                        + "\n写入会立即发送到激光软件，请确认设备处于安全状态。")
                .setPositiveButton("写入", (d, w) ->
                        performWrites(entries, newValues, formats, true, null))
                .setNegativeButton("取消", null)
                .show();
    }

    private ValueType writeTypeFor(CatalogEntry entry, ValueFormat format) {
        if (format != null && format.type != null) return format.type;
        ValueRef ref = valueRefs.get(entry.id);
        if (ref != null) {
            ValueType actual = ValueType.fromTypeCode(ref.chunk.typeCode);
            if (actual != null) return actual;
        }
        ValueType stored = actualTypes.get(entry.id);
        return stored != null ? stored : ValueType.REAL;
    }

    private void performWrites(final List<CatalogEntry> entries,
                               final Map<String, Double> writeValues,
                               final Map<String, ValueFormat> formats,
                               final boolean promptApply,
                               final String successMessage) {
        if (entries.isEmpty() || running) return;
        final int laserSnapshot = laser;
        final Map<String, ValueType> writeTypes = new HashMap<>();
        for (CatalogEntry entry : entries) {
            writeTypes.put(entry.id, writeTypeFor(entry, formats.get(entry.id)));
        }
        final int gen = ++generation;
        setRunning(true);
        boolean needConnect = client == null || !client.isConnected()
                || !client.matches(CipSettings.host(this), CipSettings.port(this),
                CipSettings.connectedMode(this));
        updateStatus(needConnect ? STATUS_CONNECTING : STATUS_OK,
                getString(needConnect ? R.string.status_connecting : R.string.status_connected));
        tvSelected.setText("正在写入 0/" + entries.size() + " …");

        io.execute(() -> {
            int done = 0;
            try {
                ensureClient();
                for (CatalogEntry entry : entries) {
                    ValueFormat format = formats.get(entry.id);
                    if (format == null) format = ValueFormat.AUTO;
                    Double value = writeValues.get(entry.id);
                    if (value == null) continue;
                    ValueType writeType = writeTypes.get(entry.id);
                    if (writeType == null) writeType = ValueType.REAL;
                    boolean typeUnknown = format.type == null
                            && valueRefs.get(entry.id) == null
                            && actualTypes.get(entry.id) == null;
                    if (typeUnknown) {
                        // 写入前先读一次，确认 PLC 实际数据类型，避免按 REAL 写入整数标签
                        try {
                            TagChunk probe = client.readTag(entry.tag(laserSnapshot),
                                    entry.index, 1, ValueType.AUTO);
                            ValueType actual = probe == null ? null
                                    : ValueType.fromTypeCode(probe.typeCode);
                            if (actual != null) {
                                writeType = actual;
                                actualTypes.put(entry.id, actual);
                                writeTypes.put(entry.id, actual);
                            }
                        } catch (Throwable ignored) {
                            // 探读失败仍按原类型尝试写入，错误由后面的写入环节报告
                        }
                    }
                    client.writeTag(entry.tag(laserSnapshot), entry.index, writeType,
                            new double[]{value});
                    done++;
                    final int current = done;
                    main.post(() -> {
                        if (!destroyed && gen == generation) {
                            tvSelected.setText("正在写入 " + current + "/" + entries.size() + " …");
                        }
                    });
                }
                final int total = done;
                main.post(() -> onWriteSuccess(gen, entries, writeValues, formats, writeTypes,
                        total, promptApply, successMessage));
            } catch (Throwable e) {
                closeClient();
                final int written = done;
                final String message = friendlyError(e);
                main.post(() -> onWriteError(gen, message, written, entries.size()));
            }
        });
    }

    private void onWriteSuccess(int gen, List<CatalogEntry> entries,
                                Map<String, Double> writeValues,
                                Map<String, ValueFormat> formats,
                                Map<String, ValueType> writeTypes,
                                int total, boolean promptApply, String successMessage) {
        if (destroyed || gen != generation) return;
        for (CatalogEntry entry : entries) {
            Double value = writeValues.get(entry.id);
            if (value == null) continue;
            ValueType type = writeTypes.get(entry.id);
            if (type == null) type = ValueType.REAL;
            values.put(entry.id, formatWritten(type, value));
            types.put(entry.id, type.name());
            valueRefs.remove(entry.id);
        }
        setRunning(false);
        updateStatus(STATUS_OK, getString(R.string.status_connected));
        updateSelectionState();
        toast(successMessage != null ? successMessage : "已写入 " + total + " 个地址");
        boolean applied = successMessage != null && successMessage.startsWith("参数已套用");
        if (promptApply && !applied) {
            new AlertDialog.Builder(this)
                    .setTitle("参数已写入")
                    .setMessage("是否立即向共用地址 A[7] 写入 1，让刚才写入的参数生效？")
                    .setPositiveButton("立即套用", (d, w) -> applyParameters())
                    .setNegativeButton("稍后", null)
                    .show();
        }
    }

    private void onWriteError(int gen, String message, int written, int total) {
        if (destroyed || gen != generation) return;
        setRunning(false);
        updateStatus(STATUS_ERROR, getString(R.string.status_error));
        updateSelectionState();
        String prefix = written > 0
                ? "写入第 " + (written + 1) + " 个地址失败（前 " + written + " 个可能已生效）。\n"
                : "写入失败。\n";
        toast(prefix + message);
    }

    private String formatWritten(ValueType type, double value) {
        if (type.floating) return TagChunk.formatDouble(value);
        return Long.toString((long) value);
    }

    private void applyParameters() {
        if (running) return;
        final CatalogEntry applyEntry = catalog.findBySectionIndex(CatalogEntry.SECTION_COMMON, 7);
        if (applyEntry == null) {
            toast("参数目录中找不到 A[7]");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("套用参数")
                .setMessage("将向共用地址 A[7] 写入 1，使之前写入的参数在激光软件中生效。\n\n"
                        + "地址：" + applyEntry.address(laser) + "（共用 A 区）\n"
                        + "写入值：1\n\n确认设备处于安全状态后再继续。")
                .setPositiveButton("写入 A[7]=1", (d, w) -> {
                    Map<String, Double> writeValues = new HashMap<>();
                    writeValues.put(applyEntry.id, 1.0d);
                    Map<String, ValueFormat> formats = new HashMap<>();
                    formats.put(applyEntry.id, ValueFormat.AUTO);
                    performWrites(Collections.singletonList(applyEntry), writeValues,
                            formats, false, "参数已套用（A[7]=1）");
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void openSettings() {
        if (running) return;
        startActivityForResult(new Intent(this, SettingsActivity.class), REQ_SETTINGS);
    }

    private void showPageJump() {
        if (type >= 2 || totalPages <= 1) return;
        LinearLayout root = new LinearLayout(this);
        root.setPadding(dp(24), dp(8), dp(24), 0);
        root.setOrientation(LinearLayout.VERTICAL);
        TextView hint = new TextView(this);
        hint.setText("当前功能共 " + totalPages + " 页");
        hint.setTextSize(11);
        hint.setTextColor(0xFF64748B);
        root.addView(hint);
        final NumberPicker picker = new NumberPicker(this);
        picker.setMinValue(1);
        picker.setMaxValue(totalPages);
        picker.setValue(page + 1);
        picker.setWrapSelectorWheel(false);
        root.addView(picker, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(120)));
        new AlertDialog.Builder(this)
                .setTitle("跳转到页码")
                .setView(root)
                .setPositiveButton("跳转", (d, w) -> {
                    page = picker.getValue() - 1;
                    loadPage();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void exportCurrentPage() {
        if (pageEntries.isEmpty()) {
            toast("当前页没有数据");
            return;
        }
        if (Build.VERSION.SDK_INT <= 28
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            pendingExport = true;
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},
                    REQ_WRITE_STORAGE);
            return;
        }
        doExportCurrentPage();
    }

    private void doExportCurrentPage() {
        final List<CatalogEntry> snapshot = new ArrayList<>(pageEntries);
        final List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"名称", "CIP地址", "数值", "类型", "单位"});
        for (CatalogEntry entry : snapshot) {
            rows.add(new String[]{
                    entry.name,
                    entry.address(laser),
                    values.containsKey(entry.id) ? values.get(entry.id) : "",
                    types.containsKey(entry.id) ? types.get(entry.id) : "",
                    entry.unit
            });
        }
        final String fileName = "CIP_L" + laser + "_" + group + "_p" + (page + 1) + "_"
                + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date())
                + ".csv";
        toast("正在导出…");
        io.execute(() -> {
            try {
                String location;
                if (Build.VERSION.SDK_INT >= 29) {
                    location = DownloadsExporter.writeRows(getContentResolver(), fileName, rows);
                } else {
                    File dir = new File(Environment.getExternalStoragePublicDirectory(
                            Environment.DIRECTORY_DOWNLOADS), "DSH-Go");
                    if (!dir.exists() && !dir.mkdirs()) throw new IOException("无法创建下载目录");
                    File file = new File(dir, fileName);
                    try (FileOutputStream os = new FileOutputStream(file)) {
                        CsvWriter.writeRows(os, rows);
                    }
                    location = file.getAbsolutePath();
                }
                final String finalLocation = location;
                main.post(() -> toast("已导出到 " + finalLocation));
            } catch (Throwable e) {
                main.post(() -> toast("导出失败：" + friendlyError(e)));
            }
        });
    }

    private ValueFormat formatOf(CatalogEntry entry) {
        ValueFormat format = formatCache.get(entry.id);
        if (format == null) {
            format = FormatStore.get(this, entry.id);
            formatCache.put(entry.id, format);
        }
        return format;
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
        if (e instanceof SocketTimeoutException) {
            return "连接或读取超时，请检查 IP、端口和网络";
        }
        if (e instanceof ConnectException) {
            return "无法连接目标，请确认 IP/端口正确且设备已开启 CIP 服务";
        }
        if (e instanceof UnknownHostException) {
            return "IP 地址或主机名无效";
        }
        if (e instanceof SocketException) {
            return "网络连接中断：" + safeMessage(e);
        }
        return safeMessage(e);
    }

    private String safeMessage(Throwable e) {
        String message = e.getMessage();
        return message == null || message.trim().isEmpty()
                ? e.getClass().getSimpleName() : message;
    }

    private boolean isNumeric(String s) {
        if (s == null || s.isEmpty() || "—".equals(s) || s.contains("不符")) return false;
        try {
            Double.parseDouble(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static int indexOf(String[] values, String target) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(target)) return i;
        }
        return 0;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SETTINGS) {
            closeClient();
            updateStatus(STATUS_IDLE, getString(R.string.status_idle));
            slidingTabs.setSelectedTab(tab);
            GlassTheme.applyActivity(this);
            loadPage();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_WRITE_STORAGE) {
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                if (pendingExport) {
                    pendingExport = false;
                    doExportCurrentPage();
                }
            } else {
                pendingExport = false;
                toast("需要存储权限才能导出");
            }
        }
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        generation++;
        main.removeCallbacksAndMessages(null);
        closeClient();
        io.shutdownNow();
        super.onDestroy();
    }
}
