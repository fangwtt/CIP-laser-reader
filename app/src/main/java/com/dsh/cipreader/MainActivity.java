package com.dsh.cipreader;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.NumberPicker;
import android.widget.Spinner;
import android.widget.Switch;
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

    /** 内容页签预设映射（DESIGN-LOGIC §1.3） */
    private static final int CT_LASER = 0;
    private static final int CT_POLE = 1;
    private static final int CT_TAB = 2;
    private static final int CT_SHAPE = 3;
    private static final int CT_DEVICE = 4;
    private static final int CT_COMM = 5;
    private static final String[] CT_LABELS = {"激光参数", "极片设定", "极耳参数",
            "其他形状参数", "设备设定", "通讯设定"};
    private static final String[] CT_PRESET_GROUP = {"laser", "pole_a", "tab", "shape", "device", null};

    /** 激光参数分组卡片（DESIGN-LOGIC §3.3）：{分组名, 段徽标, {名称, 索引, 单位}…} */
    private static final Object[][] LASER_CARDS = {
            {"极耳顶部切割参数", "A", new String[][]{
                    {"极耳顶部功率", "444", "%"}, {"极耳顶部频率", "445", "kHz"}}},
            {"定位孔切割参数", "", new String[][]{
                    {"定位孔功率", "409", "%"}, {"定位孔频率", "410", "kHz"}}},
            {"极耳切割参数", "B", new String[][]{
                    {"箔材功率", "1", "%"}, {"箔材频率", "267", "kHz"},
                    {"削薄高度", "423", "mm"}, {"削薄功率", "424", "%"},
                    {"削薄频率", "425", "kHz"}}},
            {"基材切割参数", "D", new String[][]{
                    {"基材功率", "280", "%"}, {"基材频率", "405", "kHz"}}},
            {"直线切割参数", "E", new String[][]{
                    {"直线功率", "446", "%"}, {"直线频率", "447", "kHz"}}},
            {"激光参数", "", new String[][]{
                    {"激光波型", "406", "0~63"}, {"激光速度", "0", "mm/s"},
                    {"激光功率", "421", "%"}, {"激光頻率", "2", "kHz"},
                    {"激光占空比", "3", "%"}, {"光學脈寬", "9", "us"}}},
    };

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
    private int contentTab = CT_LASER;
    private int page = 0;
    private int totalPages = 1;
    private List<CatalogEntry> pageEntries = new ArrayList<>();
    private final Set<String> selected = new LinkedHashSet<>();
    private final Set<String> dirtyIds = new LinkedHashSet<>();
    private final Map<String, String> values = new HashMap<>();
    private final Map<String, String> types = new HashMap<>();
    private final Map<String, ValueRef> valueRefs = new HashMap<>();
    private final Map<String, ValueType> actualTypes = new HashMap<>();
    private final Map<String, ValueFormat> formatCache = new HashMap<>();

    private TextView tvStatus;
    private TextView tvGroupInfo;
    private TextView tvSelected;
    private TextView tvSelectedCount;
    private TextView tvPage;
    private TextView tvExport;
    private TextView tvGlobalHint;
    private TextView tvCommInfo;
    private SlidingTabBar slidingTabs;
    private SegmentedControl typeControl;
    private ContentTabs contentTabs;
    private Spinner spSubtype;
    private TextView tvSubtypeLabel;
    private LinearLayout rowSubtype;
    private LinearLayout rowTypeSubtype;
    private LinearLayout actionBar;
    private Button btnPrimary;
    private Button btnSecondary;
    private Button btnBatchRead;
    private Button btnBatchWrite;
    private Button btnApply;
    private Button btnPrev;
    private Button btnNext;
    private Button btnGoSettings;
    private CheckBox cbAll;
    private ListView listEntries;
    private TextView tvEmpty;
    private final TextView[] laserChips = new TextView[8];
    private LinearLayout laserCardScrollHost;
    private View laserCardScroll;
    private View pageTable;
    private View commCard;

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
    private boolean energyTesting;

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
        tvSelectedCount = findViewById(R.id.tvSelectedCount);
        tvPage = findViewById(R.id.tvPage);
        tvExport = findViewById(R.id.tvExport);
        tvGlobalHint = findViewById(R.id.tvGlobalHint);
        tvCommInfo = findViewById(R.id.tvCommInfo);
        slidingTabs = findViewById(R.id.slidingTabs);
        typeControl = findViewById(R.id.typeControl);
        contentTabs = findViewById(R.id.contentTabs);
        spSubtype = findViewById(R.id.spSubtype);
        tvSubtypeLabel = findViewById(R.id.tvSubtypeLabel);
        rowSubtype = findViewById(R.id.rowSubtype);
        rowTypeSubtype = findViewById(R.id.rowTypeSubtype);
        actionBar = findViewById(R.id.actionBar);
        btnPrimary = findViewById(R.id.btnPrimary);
        btnSecondary = findViewById(R.id.btnSecondary);
        btnBatchRead = findViewById(R.id.btnBatchRead);
        btnBatchWrite = findViewById(R.id.btnBatchWrite);
        btnApply = findViewById(R.id.btnApply);
        btnPrev = findViewById(R.id.btnPrev);
        btnNext = findViewById(R.id.btnNext);
        btnGoSettings = findViewById(R.id.btnGoSettings);
        cbAll = findViewById(R.id.cbAll);
        listEntries = findViewById(R.id.listEntries);
        tvEmpty = findViewById(R.id.tvEmpty);
        laserCardScroll = findViewById(R.id.laserCardScroll);
        laserCardScrollHost = findViewById(R.id.laserCardHost);
        pageTable = findViewById(R.id.pageTable);
        commCard = findViewById(R.id.commCard);

        for (int i = 0; i < 8; i++) {
            int id = getResources().getIdentifier("laserChip" + i, "id", getPackageName());
            laserChips[i] = findViewById(id);
        }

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

            @Override
            public void onEdit(CatalogEntry entry) {
                // 值已写入 values（watcher），仅需刷新计数与按钮态
            }
        });
        adapter.setDirtyIds(dirtyIds);
        listEntries.setAdapter(adapter);

        contentTabs.setTabs(CT_LABELS);
        contentTabs.setListener(this::onContentTabSelected);

        configureType();
        setupListeners();
        slidingTabs.setListener(this::onBottomTabSelected);
        slidingTabs.setSelectedTab(TAB_HOME);
        applyMode();
        applyContentView();
        updateLaserChips();
        loadPage();
        GlassTheme.applyActivity(this);
        updateStatus(STATUS_IDLE, getString(R.string.status_idle));
    }

    private void setupListeners() {
        typeControl.setListener(this::selectType);

        spSubtype.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                       int position, long id) {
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
                applyContentView();
                loadPage();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });

        btnPrimary.setOnClickListener(v -> {
            if (tab == TAB_DATA && !currentReadTarget().isEmpty()) {
                readEntries(currentReadTarget());
            }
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
        btnGoSettings.setOnClickListener(v -> openSettings());

        findViewById(R.id.chipEnergy).setOnClickListener(v -> {
            if (!running) showEnergySheet();
        });
        findViewById(R.id.chipRecipeLoad).setOnClickListener(v -> {
            if (!running) showRecipeSheet(false);
        });
        findViewById(R.id.chipRecipeSave).setOnClickListener(v -> {
            if (!running) showRecipeSheet(true);
        });
        findViewById(R.id.chipPreview).setOnClickListener(v -> {
            if (!running) showPreviewSheet();
        });
    }

    /** 第二行内容页签：自动跳到 §1.3 预设；用户手动改第三行不改变页签。 */
    private void onContentTabSelected(int index) {
        if (running) {
            contentTabs.setSelected(contentTab, false);
            return;
        }
        contentTab = index;
        if (index == CT_COMM) {
            applyContentView();
            return;
        }
        // 预设：A + 对应功能
        if (type != 0) {
            type = 0;
            prefs.edit().putInt("ui_type", type).apply();
        }
        aGroup = CT_PRESET_GROUP[index];
        group = aGroup;
        prefs.edit().putString("ui_a_group", aGroup).apply();
        selected.clear();
        values.clear();
        types.clear();
        valueRefs.clear();
        actualTypes.clear();
        page = 0;
        configureType();
        applyContentView();
        loadPage();
    }

    /** 激光参数页签的卡片视图条件：页签 0 且第三行为预设 A+激光设定。 */
    private boolean laserCardMode() {
        return contentTab == CT_LASER && type == 0 && "laser".equals(aGroup);
    }

    private void applyContentView() {
        boolean cards = laserCardMode();
        boolean comm = contentTab == CT_COMM;
        laserCardScroll.setVisibility(cards ? View.VISIBLE : View.GONE);
        pageTable.setVisibility(cards || comm ? View.GONE : View.VISIBLE);
        commCard.setVisibility(comm ? View.VISIBLE : View.GONE);
        rowTypeSubtype.setVisibility(comm ? View.GONE : View.VISIBLE);
        tvGlobalHint.setVisibility(!comm && type >= 2 ? View.VISIBLE : View.GONE);
        tvGroupInfo.setVisibility(comm ? View.GONE : View.VISIBLE);
        if (comm) {
            GlassTheme.styleCard(commCard);
            String mode = CipSettings.connectedMode(this) ? "连接型 Forward Open" : "标准 UCMM";
            tvCommInfo.setText("IP：" + CipSettings.host(this) + ":" + CipSettings.port(this)
                    + "\n模式：" + mode
                    + "\n状态：" + tvStatus.getText());
        }
        if (cards) buildLaserCards();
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
        dirtyIds.clear();
        values.clear();
        types.clear();
        valueRefs.clear();
        actualTypes.clear();
        page = 0;
        prefs.edit().putInt("ui_type", type).apply();
        configureType();
        applyContentView();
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

    private void applyMode() {
        boolean data = tab == TAB_DATA;
        actionBar.setVisibility(data ? View.VISIBLE : View.GONE);
        cbAll.setVisibility(data && !laserCardMode() ? View.VISIBLE : View.INVISIBLE);
        adapter.setMode(data, data, data);
        updateButtons();
    }

    /** 激光参数卡片地址（全部 A 激光区，逐项单地址读取）。 */
    private List<CatalogEntry> laserCardEntries() {
        List<CatalogEntry> result = new ArrayList<>();
        for (Object[] group : LASER_CARDS) {
            String[][] fields = (String[][]) group[2];
            for (String[] field : fields) {
                CatalogEntry entry = catalog.findBySectionIndex(CatalogEntry.SECTION_A,
                        Integer.parseInt(field[1]));
                if (entry != null) {
                    result.add(entry);
                } else {
                    result.add(new CatalogEntry("card:" + field[1], field[0],
                            CatalogEntry.SECTION_A, Integer.parseInt(field[1]), field[2],
                            false, "laser", 0, 0));
                }
            }
        }
        return result;
    }

    private List<CatalogEntry> currentReadTarget() {
        return laserCardMode() ? laserCardEntries() : pageEntries;
    }

    private void buildLaserCards() {
        laserCardScrollHost.removeAllViews();
        int padH = dp(12);
        int fieldPad = dp(8);

        TextView hint = new TextView(this);
        hint.setText(R.string.badge_section_hint);
        hint.setTextSize(10);
        hint.setTextColor(0xFF8E8E93);
        hint.setPadding(dp(4), 0, dp(4), dp(4));
        laserCardScrollHost.addView(hint);

        for (Object[] group : LASER_CARDS) {
            String title = (String) group[0];
            String badge = (String) group[1];
            String[][] fields = (String[][]) group[2];
            boolean single = fields.length > 2 && "激光参数".equals(title);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(GlassTheme.getSurface(this, GlassDrawable.STYLE_CARD));
            card.setPadding(padH, dp(10), padH, dp(10));
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardParams.topMargin = dp(8);
            laserCardScrollHost.addView(card, cardParams);

            LinearLayout titleRow = new LinearLayout(this);
            titleRow.setOrientation(LinearLayout.HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView titleView = new TextView(this);
            titleView.setText(title);
            titleView.setTextSize(13);
            titleView.setTextColor(0xFF1D1D1F);
            titleView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            titleRow.addView(titleView, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (!badge.isEmpty()) {
                TextView badgeView = new TextView(this);
                badgeView.setText(badge);
                badgeView.setTextSize(10);
                badgeView.setTextColor(0xFF3291FF);
                badgeView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                badgeView.setGravity(Gravity.CENTER);
                badgeView.setBackgroundResource(R.drawable.bg_count_badge);
                badgeView.setPadding(dp(7), dp(2), dp(7), dp(2));
                titleRow.addView(badgeView);
            }
            card.addView(titleRow);

            LinearLayout grid = new LinearLayout(this);
            grid.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout[] columns = single
                    ? new LinearLayout[]{newColumn()}
                    : new LinearLayout[]{newColumn(), newColumn()};
            for (LinearLayout column : columns) {
                grid.addView(column, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            for (int i = 0; i < fields.length; i++) {
                columns[single ? 0 : i % 2].addView(buildCardField(fields[i], fieldPad));
            }
            card.addView(grid, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private LinearLayout newColumn() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private View buildCardField(String[] field, int fieldPad) {
        final CatalogEntry entry = catalog.findBySectionIndex(CatalogEntry.SECTION_A,
                Integer.parseInt(field[1]));
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setPadding(fieldPad, dp(7), fieldPad, dp(3));
        cell.setClickable(true);
        cell.setBackgroundResource(android.R.drawable.list_selector_background);

        TextView name = new TextView(this);
        name.setText(field[0]);
        name.setTextSize(11);
        name.setTextColor(0xFF6E6E73);
        cell.addView(name);

        LinearLayout valueRow = new LinearLayout(this);
        valueRow.setOrientation(LinearLayout.HORIZONTAL);
        valueRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView value = new TextView(this);
        value.setFontFeatureSettings("tnum");
        value.setTextSize(14);
        value.setTextColor(0xFF1D1D1F);
        value.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        valueRow.addView(value);
        TextView unit = new TextView(this);
        unit.setText(field[2]);
        unit.setTextSize(11);
        unit.setTextColor(0xFF8E8E93);
        unit.setPadding(dp(3), 0, 0, 0);
        valueRow.addView(unit);
        cell.addView(valueRow);

        if (entry != null) {
            String current = values.get(entry.id);
            value.setText(current == null ? "—" : cardValue(entry, current));
            value.setTextColor(current == null ? 0xFF8E8E93 : 0xFF1D1D1F);
            cell.setOnClickListener(v -> {
                if (!running) showDetailDialog(entry);
            });
            cell.setOnLongClickListener(v -> {
                toast(entry.name + " → " + entry.address(laser));
                return true;
            });
        } else {
            value.setText("—");
            value.setTextColor(0xFF8E8E93);
            cell.setOnClickListener(v -> toast("该字段映射待确认"));
        }
        return cell;
    }

    /** 软件风格定点数：4 位小数；整数语义字段不显示小数；0/1 显示 开/关。 */
    private String cardValue(CatalogEntry entry, String raw) {
        if (raw == null) return "—";
        if ("0/1".equals(entry.unit)) {
            String t = raw.trim();
            if ("1".equals(t) || "1.0".equals(t)) return "开";
            if ("0".equals(t) || "0.0".equals(t)) return "关";
            return raw;
        }
        Double d = parseNumber(raw);
        if (d == null) return raw;
        boolean integral = entry.unit != null && entry.unit.contains("~");
        return String.format(Locale.US, integral ? "%.0f" : "%.4f", d);
    }

    private void loadPage() {
        if (contentTab == CT_COMM) {
            applyContentView();
            return;
        }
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
        boolean over = selected.size() > 100;
        tvSelectedCount.setText(String.format(Locale.getDefault(),
                getString(R.string.selected_count), selected.size()));
        tvSelectedCount.setTextColor(over ? 0xFFD97706 : 0xFF6E6E73);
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
        boolean hasPage = !currentReadTarget().isEmpty();
        boolean hasSelection = !selected.isEmpty();
        boolean over = selected.size() > 100;
        boolean data = tab == TAB_DATA;
        boolean comm = contentTab == CT_COMM;
        btnPrimary.setEnabled(!running && hasPage && data && !comm);
        btnSecondary.setEnabled(!running && hasPage && data && !comm);
        btnBatchRead.setEnabled(!running && hasSelection && data && !comm);
        btnBatchWrite.setEnabled(!running && hasSelection && !over && data && !comm);
        btnApply.setEnabled(!running && data && !comm);
        btnPrev.setEnabled(!running && page > 0);
        btnNext.setEnabled(!running && page < totalPages - 1);
        cbAll.setEnabled(!running && hasPage && data);
        spSubtype.setEnabled(!running && contentTab != CT_COMM);
        typeControl.setEnabled(!running && contentTab != CT_COMM);
        typeControl.setAlpha(running || contentTab == CT_COMM ? 0.45f : 1f);
        slidingTabs.setEnabled(!running);
        contentTabs.setEnabled(!running);
        tvExport.setEnabled(!running && hasPage);
        tvExport.setAlpha(!running && hasPage ? 1f : 0.4f);
        updateLaserChips();
    }

    private void updateLaserChips() {
        boolean enabled = !running && type < 2
                && !CatalogEntry.SECTION_COMMON.equals(group);
        for (int i = 0; i < 8; i++) {
            TextView chip = laserChips[i];
            boolean sel = (i == laser - 1);
            chip.setBackgroundResource(sel ? R.drawable.bg_chip_active : R.drawable.bg_toolbar_chip);
            if (sel) {
                chip.setTextColor(enabled ? 0xFF0060DF : 0xFF7AA8E0);
                chip.setAlpha(enabled ? 1f : 0.75f);
            } else {
                chip.setTextColor(enabled ? 0xFF6E6E73 : 0xFFA3ADBD);
                chip.setAlpha(enabled ? 1f : 0.55f);
            }
            final int next = i + 1;
            chip.setOnClickListener(v -> {
                if (running || next == laser || !enabled) return;
                laser = next;
                clearPageData();
                page = 0;
                prefs.edit().putInt("ui_laser", laser).apply();
                updateLaserChips();
                applyContentView();
                loadPage();
            });
        }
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
        dirtyIds.clear();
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
        dirtyIds.removeAll(newValues.keySet());
        setRunning(false);
        updateStatus(STATUS_OK, getString(R.string.status_connected));
        updateSelectionState();
        if (laserCardMode()) buildLaserCards();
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
        name.setTextColor(0xFF1D1D1F);
        name.setTypeface(name.getTypeface(), android.graphics.Typeface.BOLD);
        root.addView(name);

        TextView address = new TextView(this);
        address.setText(entry.address(laser) + (entry.unit.isEmpty() ? "" : " · " + entry.unit));
        address.setTextSize(11);
        address.setTextColor(0xFF6E6E73);
        address.setPadding(0, dp(4), 0, 0);
        root.addView(address);

        final TextView current = new TextView(this);
        current.setText("当前：" + (currentValue == null ? "—" : currentValue));
        current.setTextSize(12);
        current.setTextColor(0xFF1D1D1F);
        current.setPadding(0, dp(10), 0, 0);
        root.addView(current);

        final TextView actual = new TextView(this);
        actual.setText(ref == null ? "尚未读取"
                : "PLC 类型：" + ref.actualType() + " · HEX " + ref.hex());
        actual.setTextSize(9);
        actual.setTextColor(0xFF8E8E93);
        actual.setPadding(0, dp(2), 0, 0);
        root.addView(actual);

        TextView formatLabel = new TextView(this);
        formatLabel.setText("显示 / 写入格式");
        formatLabel.setTextSize(10);
        formatLabel.setTextColor(0xFF6E6E73);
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
            formatSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                           int position, long id) {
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
                        if (laserCardMode()) buildLaserCards();
                    }
                }

                @Override
                public void onNothingSelected(android.widget.AdapterView<?> parent) {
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
        List<CatalogEntry> entries = currentReadTarget();
        if (entries.isEmpty()) {
            toast("当前页没有地址");
            return;
        }
        List<CatalogEntry> targets = new ArrayList<>();
        Map<String, Double> writeValues = new LinkedHashMap<>();
        Map<String, ValueFormat> formats = new HashMap<>();
        for (CatalogEntry entry : entries) {
            Double value = parseNumber(values.get(entry.id));
            if (value == null) {
                toast("请先在读取页读取，再填写有效数值：" + entry.name);
                return;
            }
            targets.add(entry);
            writeValues.put(entry.id, value);
            formats.put(entry.id, formatOf(entry));
        }
        new AlertDialog.Builder(this)
                .setTitle("写入本页")
                .setMessage("将逐个写入当前页 " + targets.size() + " 个地址。\n"
                        + "地址可能不连续，程序会按每个 CIP 地址分别写入；"
                        + "未读取过的地址会先自动读取 PLC 实际数据类型再写入。\n\n"
                        + "写入会立即发送到激光软件，请确认设备处于安全状态。")
                .setPositiveButton("写入本页", (d, w) ->
                        performWrites(targets, writeValues, formats, true, null))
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
            dirtyIds.remove(entry.id);
        }
        setRunning(false);
        updateStatus(STATUS_OK, getString(R.string.status_connected));
        updateSelectionState();
        if (laserCardMode()) buildLaserCards();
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

    /** 套用 A[7]：写 A[7]=1 → 轮询共用 A[6]（參數設定回傳）最多 3s，A[6]==0 视为成功。 */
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
                        + "地址：A[7]（共用 A 区）\n"
                        + "写入值：1\n\n写入后轮询 A[6]（參數設定回傳，0=正确）最多 3 秒。\n"
                        + "确认设备处于安全状态后再继续。")
                .setPositiveButton("写入 A[7]=1", (d, w) -> runApplyFlow())
                .setNegativeButton("取消", null)
                .show();
    }

    private void runApplyFlow() {
        final int gen = ++generation;
        setRunning(true);
        boolean needConnect = client == null || !client.isConnected()
                || !client.matches(CipSettings.host(this), CipSettings.port(this),
                CipSettings.connectedMode(this));
        updateStatus(needConnect ? STATUS_CONNECTING : STATUS_OK,
                getString(needConnect ? R.string.status_connecting : R.string.status_connected));
        tvSelected.setText("正在套用参数…");
        io.execute(() -> {
            try {
                ensureClient();
                TagChunk probe = client.readTag("A", 7, 1, ValueType.AUTO);
                ValueType writeType = probe == null ? ValueType.REAL
                        : ValueType.fromTypeCode(probe.typeCode);
                if (writeType == null) writeType = ValueType.REAL;
                client.writeTag("A", 7, writeType, new double[]{1});
                // 轮询 A[6] 最多 3s
                int a6 = Integer.MIN_VALUE;
                boolean ok = false;
                for (int i = 0; i < 10; i++) {
                    Thread.sleep(300);
                    TagChunk chunk = client.readTag("A", 6, 1, ValueType.AUTO);
                    if (chunk != null && !chunk.values.isEmpty()) {
                        a6 = ((Number) chunk.values.get(0)).intValue();
                        if (a6 == 0) {
                            ok = true;
                            break;
                        }
                    }
                }
                final boolean success = ok;
                final int finalA6 = a6;
                main.post(() -> {
                    if (destroyed || gen != generation) return;
                    setRunning(false);
                    updateStatus(STATUS_OK, getString(R.string.status_connected));
                    tvSelected.setText("");
                    if (success) {
                        toast("参数已套用");
                    } else {
                        toast("参数套用未确认（A[6]=" + (finalA6 == Integer.MIN_VALUE
                                ? "无返回" : finalA6) + "），请检查写入的参数范围");
                    }
                });
            } catch (Throwable e) {
                closeClient();
                final String message = friendlyError(e);
                main.post(() -> {
                    if (destroyed || gen != generation) return;
                    setRunning(false);
                    updateStatus(STATUS_ERROR, getString(R.string.status_error));
                    toast("参数套用失败：" + message);
                });
            }
        });
    }

    // ===== 顶部工具栏动作面板（底部 sheet）=====

    private void showEnergySheet() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        body.setPadding(pad, dp(4), pad, dp(12));

        body.addView(note("映射待确认：测试功率 → A[1] 薄材功率，测试频率 → A[267] 薄材頻率"));

        final CatalogEntry powerEntry = catalog.findBySectionIndex(CatalogEntry.SECTION_A, 1);
        final CatalogEntry freqEntry = catalog.findBySectionIndex(CatalogEntry.SECTION_A, 267);

        final EditText etPower = new EditText(this);
        final EditText etFreq = new EditText(this);
        body.addView(fieldRow("测试功率 (%)", etPower,
                powerEntry != null ? values.get(powerEntry.id) : null));
        body.addView(fieldRow("测试频率 (kHz)", etFreq,
                freqEntry != null ? values.get(freqEntry.id) : null));

        final Button btnStart = new Button(this);
        btnStart.setTextSize(14);
        btnStart.setText("开始测试");
        btnStart.setTextColor(0xFFFFFFFF);
        btnStart.setBackgroundResource(R.drawable.bg_btn_primary);
        btnStart.setStateListAnimator(null);
        btnStart.setOnClickListener(v -> {
            if (energyTesting) {
                energyTesting = false;
                btnStart.setText("开始测试");
                updateStatus(STATUS_OK, getString(R.string.status_connected));
                toast("能量测试已停止");
                return;
            }
            Double power = parseNumber(etPower.getText().toString());
            Double freq = parseNumber(etFreq.getText().toString());
            if (power == null || freq == null) {
                toast("请输入有效的测试功率与频率");
                return;
            }
            if (powerEntry == null || freqEntry == null) {
                toast("该字段映射待确认");
                return;
            }
            List<CatalogEntry> entries = new ArrayList<>();
            Map<String, Double> writeValues = new LinkedHashMap<>();
            Map<String, ValueFormat> formats = new HashMap<>();
            entries.add(powerEntry);
            writeValues.put(powerEntry.id, power);
            formats.put(powerEntry.id, formatOf(powerEntry));
            entries.add(freqEntry);
            writeValues.put(freqEntry.id, freq);
            formats.put(freqEntry.id, formatOf(freqEntry));
            energyTesting = true;
            btnStart.setText("停止测试");
            updateStatus(STATUS_CONNECTING, "测试中");
            performWrites(entries, writeValues, formats, false, "能量测试参数已写入");
        });
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        btnParams.topMargin = dp(12);
        body.addView(btnStart, btnParams);

        SheetDialog.show(this, getString(R.string.tool_energy), body);
    }

    private void showRecipeSheet(boolean save) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        body.setPadding(pad, dp(4), pad, dp(12));

        body.addView(note("映射待确认：配方号 1~10 → 共用 A[" + (save ? 10 : 9) + "]"));

        final int[] chosen = {save ? 0 : 0};
        final TextView[] chips = new TextView[10];
        LinearLayout row = null;
        for (int i = 0; i < 10; i++) {
            if (i % 5 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowParams.topMargin = dp(8);
                body.addView(row, rowParams);
            }
            TextView chip = new TextView(this);
            chip.setText(Integer.toString(i + 1));
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(12);
            chip.setTextColor(0xFF6E6E73);
            chip.setBackgroundResource(R.drawable.bg_toolbar_chip);
            LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(0, dp(32), 1f);
            chipParams.rightMargin = i % 5 == 4 ? 0 : dp(8);
            row.addView(chip, chipParams);
            chips[i] = chip;
            final int number = i + 1;
            chip.setOnClickListener(v -> {
                chosen[0] = number;
                for (int j = 0; j < 10; j++) {
                    boolean sel = j == number - 1;
                    chips[j].setBackgroundResource(sel ? R.drawable.bg_chip_active
                            : R.drawable.bg_toolbar_chip);
                    chips[j].setTextColor(sel ? 0xFF0060DF : 0xFF6E6E73);
                }
            });
        }
        chips[0].setBackgroundResource(R.drawable.bg_chip_active);
        chips[0].setTextColor(0xFF0060DF);
        chosen[0] = 1;

        final Button btn = new Button(this);
        btn.setTextSize(14);
        btn.setText(save ? "保存配方" : "载入配方");
        btn.setTextColor(0xFFFFFFFF);
        btn.setBackgroundResource(R.drawable.bg_btn_primary);
        btn.setStateListAnimator(null);
        btn.setOnClickListener(v -> {
            final CatalogEntry entry = catalog.findBySectionIndex(
                    CatalogEntry.SECTION_COMMON, save ? 10 : 9);
            if (entry == null) {
                toast("该字段映射待确认");
                return;
            }
            Map<String, Double> writeValues = new HashMap<>();
            writeValues.put(entry.id, (double) chosen[0]);
            Map<String, ValueFormat> formats = new HashMap<>();
            formats.put(entry.id, formatOf(entry));
            performWrites(Collections.singletonList(entry), writeValues, formats, false,
                    (save ? "配方已保存：" : "配方已载入：") + chosen[0]);
        });
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        btnParams.topMargin = dp(12);
        body.addView(btn, btnParams);

        SheetDialog.show(this, save ? getString(R.string.tool_recipe_save)
                : getString(R.string.tool_recipe_load), body);
    }

    private void showPreviewSheet() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        body.setPadding(pad, dp(4), pad, dp(12));

        body.addView(note("映射待确认：红光预览 A[394] · 预览轨迹高 A[396] · 宽 A[397]；"
                + "只读 A[448..457]"));

        final CatalogEntry swEntry = catalog.findBySectionIndex(CatalogEntry.SECTION_A, 394);
        final CatalogEntry hEntry = catalog.findBySectionIndex(CatalogEntry.SECTION_A, 396);
        final CatalogEntry wEntry = catalog.findBySectionIndex(CatalogEntry.SECTION_A, 397);

        LinearLayout swRow = new LinearLayout(this);
        swRow.setOrientation(LinearLayout.HORIZONTAL);
        swRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView swLabel = new TextView(this);
        swLabel.setText("红光预览");
        swLabel.setTextSize(13);
        swLabel.setTextColor(0xFF1D1D1F);
        swRow.addView(swLabel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        sw.setTrackResource(R.drawable.bg_switch);
        sw.setThumbResource(R.drawable.bg_switch_thumb);
        sw.setTextOn("");
        sw.setTextOff("");
        sw.setShowText(false);
        sw.setOnCheckedChangeListener((buttonView, checked) -> {
            if (swEntry == null) {
                toast("该字段映射待确认");
                return;
            }
            Map<String, Double> writeValues = new HashMap<>();
            writeValues.put(swEntry.id, checked ? 1d : 0d);
            Map<String, ValueFormat> formats = new HashMap<>();
            formats.put(swEntry.id, formatOf(swEntry));
            performWrites(Collections.singletonList(swEntry), writeValues, formats, false,
                    checked ? "红光预览已开启" : "红光预览已关闭");
        });
        swRow.addView(sw);
        body.addView(swRow);

        final EditText etH = new EditText(this);
        final EditText etW = new EditText(this);
        body.addView(fieldRow("预览轨迹高 (mm)", etH, hEntry != null ? values.get(hEntry.id) : null));
        body.addView(fieldRow("预览轨迹宽 (mm)", etW, wEntry != null ? values.get(wEntry.id) : null));

        Button btnWrite = new Button(this);
        btnWrite.setTextSize(13);
        btnWrite.setText("写入尺寸");
        btnWrite.setTextColor(0xFF1D1D1F);
        btnWrite.setBackgroundResource(R.drawable.bg_btn_secondary);
        btnWrite.setStateListAnimator(null);
        btnWrite.setOnClickListener(v -> {
            Double h = parseNumber(etH.getText().toString());
            Double w = parseNumber(etW.getText().toString());
            if (h == null || w == null) {
                toast("请输入有效的高与宽");
                return;
            }
            if (hEntry == null || wEntry == null) {
                toast("该字段映射待确认");
                return;
            }
            List<CatalogEntry> entries = new ArrayList<>();
            Map<String, Double> writeValues = new LinkedHashMap<>();
            Map<String, ValueFormat> formats = new HashMap<>();
            entries.add(hEntry);
            writeValues.put(hEntry.id, h);
            formats.put(hEntry.id, formatOf(hEntry));
            entries.add(wEntry);
            writeValues.put(wEntry.id, w);
            formats.put(wEntry.id, formatOf(wEntry));
            performWrites(entries, writeValues, formats, false, "预览尺寸已写入");
        });
        LinearLayout.LayoutParams writeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
        writeParams.topMargin = dp(8);
        body.addView(btnWrite, writeParams);

        TextView readTitle = new TextView(this);
        readTitle.setText("当前输出（只读）");
        readTitle.setTextSize(13);
        readTitle.setTextColor(0xFF1D1D1F);
        readTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams rtParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rtParams.topMargin = dp(12);
        body.addView(readTitle, rtParams);

        final LinearLayout readList = new LinearLayout(this);
        readList.setOrientation(LinearLayout.VERTICAL);
        body.addView(readList);

        final int[] readIdx = {448, 449, 450, 451, 452, 453, 454, 455, 456, 457};
        final List<CatalogEntry> readEntries = new ArrayList<>();
        for (int idx : readIdx) {
            CatalogEntry entry = catalog.findBySectionIndex(CatalogEntry.SECTION_A, idx);
            readEntries.add(entry != null ? entry : new CatalogEntry("preview:" + idx,
                    "A[" + idx + "]", CatalogEntry.SECTION_A, idx, "", false, "preview", 0, 0));
        }
        final TextView[] readViews = new TextView[readIdx.length];
        for (int i = 0; i < readIdx.length; i++) {
            TextView line = new TextView(this);
            line.setText(readEntries.get(i).name + "：—");
            line.setTextSize(12);
            line.setTextColor(0xFF6E6E73);
            readList.addView(line);
            readViews[i] = line;
        }
        io.execute(() -> {
            try {
                ensureClient();
                for (int i = 0; i < readEntries.size(); i++) {
                    CatalogEntry entry = readEntries.get(i);
                    TagChunk chunk = client.readTag(entry.tag(laser), entry.index, 1, ValueType.AUTO);
                    String text;
                    if (chunk != null && !chunk.values.isEmpty()) {
                        Number number = (Number) chunk.values.get(0);
                        text = String.format(Locale.US, "%.4f", number.doubleValue());
                    } else {
                        text = "—";
                    }
                    final String line = entry.name + "：" + text
                            + (entry.unit.isEmpty() ? "" : " " + entry.unit);
                    final int index = i;
                    main.post(() -> {
                        if (!destroyed) readViews[index].setText(line);
                    });
                }
            } catch (Throwable ignored) {
                main.post(() -> {
                    if (!destroyed) {
                        toast("当前输出读取失败，请检查连接");
                    }
                });
            }
        });

        SheetDialog.show(this, getString(R.string.tool_preview), body);
    }

    private TextView note(String text) {
        TextView note = new TextView(this);
        note.setText(text);
        note.setTextSize(10);
        note.setTextColor(0xFF8E8E93);
        note.setLineSpacing(dp(2), 1f);
        return note;
    }

    private LinearLayout fieldRow(String label, EditText input, String preset) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        rowParams.topMargin = dp(4);
        TextView labelView = new TextView(this);
        labelView.setText(label);
        labelView.setTextSize(12);
        labelView.setTextColor(0xFF6E6E73);
        row.addView(labelView, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        input.setSingleLine(true);
        input.setTextSize(14);
        input.setTextColor(0xFF1D1D1F);
        input.setBackgroundResource(R.drawable.bg_input);
        input.setPadding(dp(10), 0, dp(10), 0);
        input.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL
                | InputType.TYPE_NUMBER_FLAG_SIGNED);
        if (isNumeric(preset)) input.setText(preset);
        input.setHint("—");
        row.addView(input, new LinearLayout.LayoutParams(dp(150), dp(40)));
        row.setLayoutParams(rowParams);
        return row;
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
        hint.setTextColor(0xFF6E6E73);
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
                tvStatus.setTextColor(0xFF15803D);
                break;
            case STATUS_ERROR:
                tvStatus.setBackgroundResource(R.drawable.bg_chip_error);
                tvStatus.setTextColor(0xFFB91C1C);
                break;
            case STATUS_CONNECTING:
                tvStatus.setBackgroundResource(R.drawable.bg_chip_warn);
                tvStatus.setTextColor(0xFFB45309);
                break;
            default:
                tvStatus.setBackgroundResource(R.drawable.bg_chip_idle);
                tvStatus.setTextColor(0xFF6E6E73);
                break;
        }
        if (contentTab == CT_COMM) applyContentView();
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
            applyContentView();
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
