package com.dsh.cipreader;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.app.AlertDialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * 极耳极片页：
 * - 顶部极耳示意图（TabDiagramView 两段式梯形，13 标注显示当前 C/D 组值）
 *   + C/D 组 1~100 选择（切组自动读 C[(g-1)*16..] 16 项，按 catalog 槽位顺序对应 13+3 名称）。
 * - 极片总长度 A[276] mm（4 位小数，可编辑）。
 * - L1~L140 表格（每页 20 行分页）：长度（A[45..144]/A[150..189]）、各段使用参数
 *   （A[283..382]/A[190..229]）、段数 A[255] 表头共用显示、行尾「写」= 写该行改动地址单地址逐个写。
 * - 操作条：读取本页 / 批量读取 / 写入本页 / 批量写入 / 套用；批量勾选上限 100（超出提示并拒绝）。
 * 性能：行背景为静态 ColorDrawable（zebra #F2F6FC），ListView convertView 复用，无逐行模糊。
 */
public final class PageTabParams {
    private static final int ROW_COUNT = 140;
    private static final int PAGE_SIZE = 20;
    private static final int MAX_SELECT = 100;
    private static final int SEGMENT_INDEX = 255;
    private static final int TOTAL_INDEX = 276;
    private static final int C_GROUP_MAX = 100;
    private static final int C_SLOT_COUNT = 16;

    private static final String[] DIAGRAM_LABELS = {
            "H", "N", "M", "Rt1", "Rt2", "Rb1", "Rb2",
            "Hs", "Ns", "Ms1", "Ms2", "Rs1", "Rs2",
    };

    private static final ColorDrawable ROW_WHITE = new ColorDrawable(0xFFFFFFFF);
    private static final ColorDrawable ROW_ZEBRA = new ColorDrawable(0xFFF2F6FC);
    private static final ColorDrawable ROW_DIRTY = new ColorDrawable(0xFFF0F9FF);

    /** 行模型（adapter 外保存，recycle 后状态不丢）。 */
    static final class RowModel {
        final int row;
        String lenText = "";
        String paramText = "";
        boolean lenDirty;
        boolean paramDirty;
        boolean selected;

        RowModel(int row) {
            this.row = row;
        }

        boolean isDirty() {
            return lenDirty || paramDirty;
        }
    }

    private final Context ctx;
    private final CipSession session;

    private final RowModel[] models = new RowModel[ROW_COUNT];
    private final Set<Integer> selected = new TreeSet<>();
    private final Double[] cValues = new Double[C_SLOT_COUNT];
    private final String[] cNames = new String[C_SLOT_COUNT];

    private TabDiagramView diagram;
    private final TextView[] cValueViews = new TextView[C_SLOT_COUNT];
    private final TextView[] cAddrViews = new TextView[C_SLOT_COUNT];
    private TextView tvGroupTitle;
    private Spinner spGroup;
    private TextView etTotal;
    private TextView tvSegment;
    private TextView tvSelectedCount;
    private TextView tvPageInfo;
    private ListView listRows;
    private TabRowAdapter adapter;
    private Button btnPrev;
    private Button btnNext;
    private int page;
    private int group = 1;
    private boolean groupLoaded;
    private boolean initializingSpinner = true;
    private boolean destroyed;

    public PageTabParams(Context ctx, CipSession session) {
        this.ctx = ctx;
        this.session = session;
        for (int i = 0; i < ROW_COUNT; i++) models[i] = new RowModel(i + 1);
        Catalog catalog = Catalog.get(ctx);
        List<CatalogEntry> cEntries = new ArrayList<>(
                catalog.section(CatalogEntry.SECTION_C));
        java.util.Collections.sort(cEntries, (a, b) -> a.index - b.index);
        for (int i = 0; i < C_SLOT_COUNT && i < cEntries.size(); i++) {
            String n = cEntries.get(i).name;
            if (n != null) n = n.replaceFirst("^參數\\d+-", "");
            cNames[i] = n == null || n.isEmpty() ? ("C 槽位 " + i) : n;
        }
    }

    public View build() {
        listRows = new ListView(ctx);
        listRows.setDivider(null);
        listRows.setCacheColorHint(android.graphics.Color.TRANSPARENT);
        listRows.setClipToPadding(false);
        listRows.setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 12), Ui.dp(ctx, 16), Ui.dp(ctx, 4));

        listRows.addHeaderView(buildDiagramCard(), null, false);
        listRows.addHeaderView(buildGroupCard(), null, false);
        listRows.addHeaderView(buildActionBar(), null, false);
        listRows.addHeaderView(buildTableHeader(), null, false);
        listRows.addFooterView(buildPager(), null, false);
        // 极片总长度放到页面最下方
        listRows.addFooterView(buildTotalCard(), null, false);

        adapter = new TabRowAdapter();
        listRows.setAdapter(adapter);

        initializingSpinner = false;
        updatePager();
        return listRows;
    }

    // ------------------------------------------------------------------ 头视图

    private View buildDiagramCard() {
        LinearLayout card = Ui.card(ctx);
        LinearLayout titleRow = new LinearLayout(ctx);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(titleRow);
        titleRow.addView(Ui.cardTitle(ctx, "极耳示意图"), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout controls = new LinearLayout(ctx);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams controlsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        controlsLp.setMargins(0, Ui.dp(ctx, 8), 0, 0);
        card.addView(controls, controlsLp);

        spGroup = new Spinner(ctx);
        String[] options = new String[C_GROUP_MAX];
        for (int i = 0; i < C_GROUP_MAX; i++) options[i] = "组 " + (i + 1);
        ArrayAdapter<String> groupAdapter = new ArrayAdapter<>(ctx,
                android.R.layout.simple_spinner_item, options);
        groupAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spGroup.setAdapter(groupAdapter);
        spGroup.setSelection(group - 1);
        GlassTheme.styleInput(spGroup);
        controls.addView(spGroup, new LinearLayout.LayoutParams(
                Ui.dp(ctx, 96), Ui.dp(ctx, 40)));
        spGroup.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (initializingSpinner) return;
                if (position + 1 == group) return;
                group = position + 1;
                groupLoaded = false;
                readGroup(group, false);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        Button btnPrevGroup = Ui.secondaryButton(ctx, "‹");
        LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(
                Ui.dp(ctx, 40), Ui.dp(ctx, 40));
        prevLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        controls.addView(btnPrevGroup, prevLp);
        Button btnNextGroup = Ui.secondaryButton(ctx, "›");
        LinearLayout.LayoutParams nextLp = new LinearLayout.LayoutParams(
                Ui.dp(ctx, 40), Ui.dp(ctx, 40));
        nextLp.setMargins(Ui.dp(ctx, 4), 0, 0, 0);
        controls.addView(btnNextGroup, nextLp);
        Button btnReadGroup = Ui.secondaryButton(ctx, "读取");
        LinearLayout.LayoutParams readLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(ctx, 40));
        readLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        controls.addView(btnReadGroup, readLp);

        diagram = new TabDiagramView(ctx, null);
        LinearLayout.LayoutParams diagramLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        diagramLp.setMargins(0, Ui.dp(ctx, 10), 0, 0);
        card.addView(diagram, diagramLp);

        TextView note = Ui.secondary(ctx, "标签值为当前 C/D 组 " + group + " 已读值（未读显示 —）", 11);
        note.setPadding(0, Ui.dp(ctx, 8), 0, 0);
        card.addView(note);

        btnPrevGroup.setOnClickListener(v -> {
            if (group > 1) {
                group--;
                spGroup.setSelection(group - 1);
            }
        });
        btnNextGroup.setOnClickListener(v -> {
            if (group < C_GROUP_MAX) {
                group++;
                spGroup.setSelection(group - 1);
            }
        });
        btnReadGroup.setOnClickListener(v -> readGroup(group, false));
        return card;
    }

    private View buildTotalCard() {
        LinearLayout card = Ui.card(ctx);
        card.addView(Ui.cardTitle(ctx, "极片总长度"));
        TextView note = Ui.secondary(ctx, session.tagA() + "[" + TOTAL_INDEX
                + "] · mm · 4 位小数", 11);
        note.setPadding(0, Ui.dp(ctx, 4), 0, 0);
        card.addView(note);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.setMargins(0, Ui.dp(ctx, 10), 0, 0);
        card.addView(row, rowLp);

        etTotal = new TextView(ctx);
        etTotal.setSingleLine(true);
        etTotal.setGravity(Gravity.CENTER_VERTICAL);
        etTotal.setBackgroundResource(R.drawable.bg_input);
        etTotal.setPadding(Ui.dp(ctx, 10), 0, Ui.dp(ctx, 10), 0);
        etTotal.setTextSize(14);
        etTotal.setTextColor(0xFF1D1D1F);
        etTotal.setText("—");
        row.addView(etTotal, new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f));
        TextView unit = Ui.secondary(ctx, "mm", 11);
        LinearLayout.LayoutParams unitLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        unitLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        row.addView(unit, unitLp);
        return card;
    }

    private View buildGroupCard() {
        LinearLayout card = Ui.card(ctx);
        tvGroupTitle = Ui.cardTitle(ctx, "C/D 组 " + group + " 参数值");
        card.addView(tvGroupTitle);
        LinearLayout grid = new LinearLayout(ctx);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gridLp.setMargins(0, Ui.dp(ctx, 8), 0, 0);
        card.addView(grid, gridLp);
        for (int i = 0; i < C_SLOT_COUNT; i += 2) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.setMargins(0, 0, 0, Ui.dp(ctx, 6));
            grid.addView(row, rowLp);
            row.addView(buildGroupItem(i), new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            rightLp.setMargins(Ui.dp(ctx, 6), 0, 0, 0);
            row.addView(buildGroupItem(i + 1), rightLp);
        }
        return card;
    }

    private View buildGroupItem(int slot) {
        LinearLayout item = new LinearLayout(ctx);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 6), Ui.dp(ctx, 10), Ui.dp(ctx, 6));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x99E0F2FE);
        bg.setCornerRadius(Ui.dp(ctx, 12));
        item.setBackground(bg);
        item.setClickable(true);
        item.setFocusable(true);
        final int slotCopy = slot;
        item.setOnClickListener(v -> editGroupItem(slotCopy));
        LinearLayout nameRow = new LinearLayout(ctx);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        item.addView(nameRow, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = Ui.secondary(ctx, cNames[slot], 11);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nameRow.addView(name, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // 地址作为注释显示在名称旁边
        TextView addr = new TextView(ctx);
        addr.setTextSize(10);
        addr.setTextColor(0xFF8E8E93);
        addr.setText("C[" + ((group - 1) * C_SLOT_COUNT + slot) + "]");
        LinearLayout.LayoutParams addrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addrLp.setMargins(Ui.dp(ctx, 5), 0, 0, 0);
        nameRow.addView(addr, addrLp);
        cAddrViews[slot] = addr;
        TextView value = new TextView(ctx);
        value.setText("—");
        value.setTextSize(13);
        value.setTypeface(Typeface.DEFAULT_BOLD);
        value.setTextColor(0xFF0284C7);
        value.setSingleLine(true);
        item.addView(value, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        cValueViews[slot] = value;
        return item;
    }

    private View buildActionBar() {
        LinearLayout card = Ui.card(ctx);
        LinearLayout row1 = new LinearLayout(ctx);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        Button btnRead = Ui.primary(ctx, "读取本页");
        row1.addView(btnRead, new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f));
        Button btnBatchRead = Ui.secondaryButton(ctx, "批量读取");
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f);
        brLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        row1.addView(btnBatchRead, brLp);
        Button btnApply = Ui.primary(ctx, "套用");
        LinearLayout.LayoutParams applyLp = new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f);
        applyLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        row1.addView(btnApply, applyLp);
        card.addView(row1);

        LinearLayout row2 = new LinearLayout(ctx);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams row2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        row2Lp.setMargins(0, Ui.dp(ctx, 8), 0, 0);
        card.addView(row2, row2Lp);
        Button btnWrite = Ui.secondaryButton(ctx, "写入本页");
        row2.addView(btnWrite, new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f));
        Button btnBatchWrite = Ui.secondaryButton(ctx, "批量写入");
        LinearLayout.LayoutParams bwLp = new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f);
        bwLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        row2.addView(btnBatchWrite, bwLp);
        tvSelectedCount = Ui.secondary(ctx, "已选 0/" + MAX_SELECT, 10);
        tvSelectedCount.setGravity(Gravity.CENTER);
        tvSelectedCount.setBackgroundResource(R.drawable.bg_count_badge);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                Ui.dp(ctx, 80), Ui.dp(ctx, 24));
        badgeLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        row2.addView(tvSelectedCount, badgeLp);

        btnRead.setOnClickListener(v -> readPage());
        btnBatchRead.setOnClickListener(v -> batchRead());
        btnWrite.setOnClickListener(v -> writePage());
        btnBatchWrite.setOnClickListener(v -> batchWrite());
        btnApply.setOnClickListener(v -> applyNow());
        return card;
    }

    private View buildTableHeader() {
        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(ctx, 6), 0, Ui.dp(ctx, 6), 0);
        // 头视图必须用 AbsListView.LayoutParams，否则 ListView 布局时 ClassCastException 闪退
        header.setLayoutParams(new android.widget.AbsListView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 40)));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF5FFFFFF);
        bg.setCornerRadius(Ui.dp(ctx, 12));
        header.setBackground(bg);

        String tagA = session.tagA();
        header.addView(headerCell("序号", Ui.dp(ctx, 40), false));
        header.addView(headerCell("长度 mm (" + tagA + "[45..144]/[150..189])", 0, false));
        header.addView(headerCell("各段使用参数 (" + tagA + "[283..382]/[190..229])", 0, false));
        tvSegment = headerCell("段数 " + tagA + "[" + SEGMENT_INDEX + "]：—", Ui.dp(ctx, 60), true);
        header.addView(tvSegment);
        header.addView(headerCell("操作", Ui.dp(ctx, 36), false));
        header.addView(headerCell("勾选", Ui.dp(ctx, 36), false));
        return header;
    }

    private TextView headerCell(String text, int widthDp, boolean twoLines) {
        TextView tv = Ui.secondary(ctx, text, 10);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(twoLines ? 2 : 1);
        tv.setSingleLine(false);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp;
        if (widthDp == 0) {
            lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        } else {
            lp = new LinearLayout.LayoutParams(widthDp, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        tv.setLayoutParams(lp);
        return tv;
    }

    private View buildPager() {
        LinearLayout footer = new LinearLayout(ctx);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(Ui.dp(ctx, 16), Ui.dp(ctx, 8), Ui.dp(ctx, 12), Ui.dp(ctx, 8));

        TextView info = Ui.secondary(ctx,
                "共 140 行（L1~L140）· 行尾「写」= 写该行改动地址（单地址逐个写）", 11);
        footer.addView(info, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        btnPrev = Ui.secondaryButton(ctx, "上一页");
        btnPrev.setTextSize(11);
        btnPrev.setMinHeight(Ui.dp(ctx, 36));
        btnPrev.setMinimumHeight(Ui.dp(ctx, 36));
        footer.addView(btnPrev, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(ctx, 36)));
        tvPageInfo = Ui.secondary(ctx, "", 11);
        tvPageInfo.setTextColor(0xFF1D1D1F);
        tvPageInfo.setGravity(Gravity.CENTER);
        footer.addView(tvPageInfo, new LinearLayout.LayoutParams(
                Ui.dp(ctx, 68), ViewGroup.LayoutParams.WRAP_CONTENT));
        btnNext = Ui.secondaryButton(ctx, "下一页");
        btnNext.setTextSize(11);
        btnNext.setMinHeight(Ui.dp(ctx, 36));
        btnNext.setMinimumHeight(Ui.dp(ctx, 36));
        footer.addView(btnNext, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(ctx, 36)));

        btnPrev.setOnClickListener(v -> {
            if (page > 0) {
                page--;
                adapter.notifyDataSetChanged();
                updatePager();
                listRows.setSelection(0);
            }
        });
        btnNext.setOnClickListener(v -> {
            if (page < totalPages() - 1) {
                page++;
                adapter.notifyDataSetChanged();
                updatePager();
                listRows.setSelection(0);
            }
        });
        return footer;
    }

    private int totalPages() {
        return (ROW_COUNT + PAGE_SIZE - 1) / PAGE_SIZE;
    }

    private void updatePager() {
        tvPageInfo.setText("第 " + (page + 1) + "/" + totalPages() + " 页");
        btnPrev.setEnabled(page > 0);
        btnNext.setEnabled(page < totalPages() - 1);
        updateSelectedBadge();
    }

    private void updateSelectedBadge() {
        tvSelectedCount.setText("已选 " + selected.size() + "/" + MAX_SELECT);
    }

    // ------------------------------------------------------------------ 行适配器

    private final class TabRowAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return Math.min(PAGE_SIZE, ROW_COUNT - page * PAGE_SIZE);
        }

        @Override
        public RowModel getItem(int position) {
            return models[page * PAGE_SIZE + position];
        }

        @Override
        public long getItemId(int position) {
            return page * PAGE_SIZE + position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            RowHolder holder;
            if (convertView == null) {
                holder = new RowHolder();
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Ui.dp(ctx, 4), 0, Ui.dp(ctx, 4), 0);
                row.setLayoutParams(new AbsListView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 40)));

                holder.tvL = new TextView(ctx);
                holder.tvL.setTextSize(12);
                holder.tvL.setTypeface(Typeface.DEFAULT_BOLD);
                holder.tvL.setTextColor(0xFF1D1D1F);
                holder.tvL.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                row.addView(holder.tvL, new LinearLayout.LayoutParams(
                        Ui.dp(ctx, 40), ViewGroup.LayoutParams.MATCH_PARENT));

                holder.etLen = buildCellEdit(row);
                holder.etParam = buildCellEdit(row);

                holder.tvSeg = new TextView(ctx);
                holder.tvSeg.setText("—");
                holder.tvSeg.setTextSize(11);
                holder.tvSeg.setTextColor(0xFF6E6E73);
                holder.tvSeg.setGravity(Gravity.CENTER);
                row.addView(holder.tvSeg, new LinearLayout.LayoutParams(
                        Ui.dp(ctx, 60), ViewGroup.LayoutParams.MATCH_PARENT));

                holder.tvWrite = new TextView(ctx);
                holder.tvWrite.setText("写");
                holder.tvWrite.setTextSize(11);
                holder.tvWrite.setTypeface(Typeface.DEFAULT_BOLD);
                holder.tvWrite.setGravity(Gravity.CENTER);
                holder.tvWrite.setBackgroundResource(R.drawable.bg_btn_small);
                LinearLayout.LayoutParams writeLp = new LinearLayout.LayoutParams(
                        Ui.dp(ctx, 32), Ui.dp(ctx, 28));
                writeLp.setMargins(Ui.dp(ctx, 4), 0, 0, 0);
                row.addView(holder.tvWrite, writeLp);

                holder.cb = new CheckBox(ctx);
                holder.cb.setButtonDrawable(R.drawable.bg_checkbox);
                holder.cb.setButtonTintList(null);
                holder.cb.setFocusable(false);
                LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                        Ui.dp(ctx, 36), Ui.dp(ctx, 40));
                holder.cb.setLayoutParams(cbLp);
                cbLp.gravity = Gravity.CENTER;
                row.addView(holder.cb, cbLp);

                holder.lenWatcher = new CellWatcher(true);
                holder.paramWatcher = new CellWatcher(false);
                holder.row = row;
                convertView = row;
                convertView.setTag(holder);
            } else {
                holder = (RowHolder) convertView.getTag();
            }

            final RowModel m = getItem(position);
            holder.bound = m;
            ((CellWatcher) holder.lenWatcher).holder = holder;
            ((CellWatcher) holder.paramWatcher).holder = holder;

            holder.etLen.removeTextChangedListener(holder.lenWatcher);
            holder.etParam.removeTextChangedListener(holder.paramWatcher);
            holder.etLen.setText(m.lenDirty ? m.lenText : lenCached(m));
            holder.etParam.setText(m.paramDirty ? m.paramText : paramCached(m));
            holder.etLen.addTextChangedListener(holder.lenWatcher);
            holder.etParam.addTextChangedListener(holder.paramWatcher);

            holder.tvL.setText("L" + m.row);
            holder.cb.setOnCheckedChangeListener(null);
            holder.cb.setChecked(m.selected);
            holder.cb.setOnCheckedChangeListener((buttonView, checked) ->
                    toggleSelect(m, checked));
            holder.tvWrite.setOnClickListener(v -> writeRow(m));

            restyle(holder, m, page * PAGE_SIZE + position);
            return convertView;
        }

        private EditText buildCellEdit(LinearLayout row) {
            EditText et = new EditText(ctx);
            et.setSingleLine(true);
            et.setTextSize(12);
            et.setTextColor(0xFF1D1D1F);
            et.setSelectAllOnFocus(true);
            et.setPadding(Ui.dp(ctx, 6), 0, Ui.dp(ctx, 6), 0);
            et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                    | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                    | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, Ui.dp(ctx, 32), 1f);
            lp.setMargins(Ui.dp(ctx, 4), 0, 0, 0);
            row.addView(et, lp);
            return et;
        }

        private void restyle(RowHolder holder, RowModel m, int globalIndex) {
            holder.etLen.setBackgroundResource(m.lenDirty
                    ? R.drawable.bg_cell_dirty : R.drawable.bg_value_edit);
            holder.etParam.setBackgroundResource(m.paramDirty
                    ? R.drawable.bg_cell_dirty : R.drawable.bg_value_edit);
            holder.tvWrite.setEnabled(m.isDirty());
            holder.tvWrite.setTextColor(m.isDirty() ? 0xFF0060DF : 0xFFA3ADBD);
            holder.row.setBackground(m.isDirty() ? ROW_DIRTY
                    : (globalIndex % 2 == 1) ? ROW_ZEBRA : ROW_WHITE);
        }
    }

    /** 单元格 watcher：改动只入模型（不进设备），值格变「已改未写」。 */
    private final class CellWatcher implements TextWatcher {
        final boolean isLen;
        RowHolder holder;

        CellWatcher(boolean isLen) {
            this.isLen = isLen;
        }

        @Override
        public void beforeTextChanged(CharSequence s, int a, int b, int c) {
        }

        @Override
        public void onTextChanged(CharSequence s, int a, int b, int c) {
        }

        @Override
        public void afterTextChanged(Editable s) {
            RowModel m = holder == null ? null : holder.bound;
            if (m == null) return;
            if (isLen) {
                m.lenText = s.toString();
                Double v = Ui.parseNumber(m.lenText);
                if (m.lenText.trim().isEmpty()) {
                    // 清空 = 撤销本格修改，回显缓存值
                    m.lenText = "";
                    m.lenDirty = false;
                    if (holder.etLen != null) {
                        holder.etLen.removeTextChangedListener(this);
                        holder.etLen.setText(lenCached(m));
                        holder.etLen.addTextChangedListener(this);
                    }
                } else {
                    m.lenDirty = v != null;
                }
            } else {
                m.paramText = s.toString();
                Double v = Ui.parseNumber(m.paramText);
                if (m.paramText.trim().isEmpty()) {
                    m.paramText = "";
                    m.paramDirty = false;
                    if (holder.etParam != null) {
                        holder.etParam.removeTextChangedListener(this);
                        holder.etParam.setText(paramCached(m));
                        holder.etParam.addTextChangedListener(this);
                    }
                } else {
                    m.paramDirty = v != null;
                }
            }
            int globalIndex = m.row - 1;
            if (holder.row != null) {
                adapter.restyle(holder, m, globalIndex);
            }
        }
    }

    private String lenCached(RowModel m) {
        Double v = session.cached(session.tagA(), rowLengthIndex(m.row));
        return v == null ? "" : Ui.trimNum(v);
    }

    private String paramCached(RowModel m) {
        Double v = session.cached(session.tagA(), rowParamIndex(m.row));
        return v == null ? "" : Ui.trimNum(v);
    }

    private static final class RowHolder {
        TextView tvL;
        EditText etLen;
        EditText etParam;
        TextView tvSeg;
        TextView tvWrite;
        CheckBox cb;
        TextWatcher lenWatcher;
        TextWatcher paramWatcher;
        RowModel bound;
        LinearLayout row;
    }

    // ------------------------------------------------------------------ 勾选

    private void toggleSelect(RowModel m, boolean checked) {
        if (checked) {
            if (selected.size() >= MAX_SELECT) {
                Ui.toast(ctx, "批量勾选上限 " + MAX_SELECT + " 行");
                m.selected = false;
                adapter.notifyDataSetChanged();
                return;
            }
            selected.add(m.row);
            m.selected = true;
        } else {
            selected.remove(m.row);
            m.selected = false;
        }
        updateSelectedBadge();
    }

    // ------------------------------------------------------------------ C/D 组

    private void readGroup(final int g, final boolean silent) {
        if (!session.isConnected()) {
            if (!silent) Ui.toast(ctx, "尚未连接设备，请先在设置中连接");
            return;
        }
        session.readRange("C", (g - 1) * C_SLOT_COUNT, C_SLOT_COUNT, (tag, index, chunk) -> {
            if (destroyed) return;
            if (chunk != null) {
                for (int i = 0; i < C_SLOT_COUNT; i++) {
                    cValues[i] = i < chunk.values.size()
                            ? ((Number) chunk.values.get(i)).doubleValue() : null;
                }
                groupLoaded = true;
                refreshGroupValues();
                if (!silent) {
                    Ui.toast(ctx, "已读取 C/D 组 组 " + g + "，共 " + C_SLOT_COUNT + " 项");
                }
            } else if (!silent) {
                Ui.toast(ctx, "读取 C/D 组失败 组 " + g);
            }
        });
    }

    /** 点 C/D 组参数项 → 弹玻璃编辑框，确认后写单个地址 C[(g-1)*16+slot]。 */
    private void editGroupItem(final int slot) {
        if (!session.isConnected()) {
            Ui.toast(ctx, "尚未连接设备，请先在设置中连接");
            return;
        }
        LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.secondary(ctx, cNames[slot] + " · C["
                + ((group - 1) * C_SLOT_COUNT + slot) + "]", 12);
        title.setTextColor(0xFF1D1D1F);
        body.addView(title);
        final EditText et = new EditText(ctx);
        et.setSingleLine(true);
        et.setBackgroundResource(R.drawable.bg_input);
        et.setPadding(Ui.dp(ctx, 10), 0, Ui.dp(ctx, 10), 0);
        et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        et.setTextSize(14);
        et.setTextColor(0xFF1D1D1F);
        et.setSelectAllOnFocus(true);
        et.setText(cValues[slot] == null ? "" : Ui.trimNum(cValues[slot]));
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 40));
        etLp.setMargins(0, Ui.dp(ctx, 10), 0, 0);
        body.addView(et, etLp);

        final AlertDialog dialog = Ui.showDialog(ctx, body);
        LinearLayout buttons = new LinearLayout(ctx);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnRowLp.setMargins(0, Ui.dp(ctx, 14), 0, 0);
        body.addView(buttons, btnRowLp);
        final Button cancel = Ui.secondaryButton(ctx, "取消");
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f));
        final Button ok = Ui.primary(ctx, "写入");
        LinearLayout.LayoutParams okLp = new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f);
        okLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        buttons.addView(ok, okLp);

        cancel.setOnClickListener(v -> {
            if (ok.isEnabled()) dialog.dismiss();
        });
        ok.setOnClickListener(v -> {
            Double value = Ui.parseNumber(et.getText().toString());
            if (value == null) {
                Ui.toast(ctx, "请输入有效数值");
                return;
            }
            ok.setText("写入中…");
            ok.setEnabled(false);
            cancel.setEnabled(false);
            final int index = (group - 1) * C_SLOT_COUNT + slot;
            session.write("C", index, value, (okCount, msg) -> {
                if (destroyed) return;
                if (okCount > 0) {
                    cValues[slot] = value;
                    refreshGroupValues();
                    Ui.toast(ctx, "已写入 C[" + index + "] = " + Ui.trimNum(value) + "（未自动套用）");
                    dialog.dismiss();
                } else {
                    ok.setText("写入");
                    ok.setEnabled(true);
                    cancel.setEnabled(true);
                    Ui.toast(ctx, "写入失败：" + msg);
                }
            });
        });
        dialog.show();
    }

    private void refreshGroupValues() {
        tvGroupTitle.setText("C/D 组 " + group + " 参数值");
        for (int i = 0; i < C_SLOT_COUNT; i++) {
            if (cAddrViews[i] != null) {
                cAddrViews[i].setText("C[" + ((group - 1) * C_SLOT_COUNT + i) + "]");
            }
        }
        for (int i = 0; i < C_SLOT_COUNT; i++) {
            cValueViews[i].setText(Ui.trimNum(cValues[i]));
        }
        Double[] diagramValues = new Double[DIAGRAM_LABELS.length];
        for (int i = 0; i < diagramValues.length; i++) {
            diagramValues[i] = cValues[i];
        }
        diagram.setValues(diagramValues);
    }

    // ------------------------------------------------------------------ 总长度

    // ------------------------------------------------------------------ 行读写

    private static int rowLengthIndex(int row) {
        return row <= 100 ? 44 + row : 149 + row - 100;
    }

    private static int rowParamIndex(int row) {
        return row <= 100 ? 282 + row : 189 + row - 100;
    }

    private void writeRow(final RowModel m) {
        if (!m.isDirty()) return;
        if (!session.isConnected()) {
            Ui.toast(ctx, "尚未连接设备，请先在设置中连接");
            return;
        }
        writeRowInternal(m, (result) -> {
            adapter.notifyDataSetChanged();
            boolean rowOk = result[0] == result[1];
            Ui.toast(ctx, rowOk ? "L" + m.row + " 写入成功" : "L" + m.row + " 写入失败");
        });
    }

    private List<RowModel> dirtyRowsIn(List<RowModel> pool) {
        List<RowModel> out = new ArrayList<>();
        for (RowModel m : pool) {
            if (m.isDirty()) out.add(m);
        }
        return out;
    }

    // ------------------------------------------------------------------ 读操作

    private void readPage() {
        if (!session.isConnected()) {
            Ui.toast(ctx, "尚未连接设备，请先在设置中连接");
            return;
        }
        List<RowModel> rows = currentPageRows();
        ReadCounter counter = new ReadCounter(rows.size() * 2 + 2, "读取本页完成 L"
                + rows.get(0).row + "~L" + rows.get(rows.size() - 1).row + " · 成功 ");
        for (RowModel m : rows) {
            readRowValue(m, rowLengthIndex(m.row), 0, counter);
            readRowValue(m, rowParamIndex(m.row), 1, counter);
        }
        readHeaderValue(SEGMENT_INDEX, counter);
        readHeaderValue(TOTAL_INDEX, counter);
    }

    private void batchRead() {
        if (!session.isConnected()) {
            Ui.toast(ctx, "尚未连接设备，请先在设置中连接");
            return;
        }
        List<RowModel> pool = selected.isEmpty() ? allRows() : selectedRows();
        String scope = selected.isEmpty() ? "全部 " + pool.size() + " 行" : "已选 " + pool.size() + " 行";
        ReadCounter counter = new ReadCounter(pool.size() * 2 + 1,
                "批量读取完成 " + scope + " · 成功 ");
        for (RowModel m : pool) {
            readRowValue(m, rowLengthIndex(m.row), 0, counter);
            readRowValue(m, rowParamIndex(m.row), 1, counter);
        }
        readHeaderValue(SEGMENT_INDEX, counter);
    }

    /** 读取完成计数器：最后一个地址返回后统一 toast。 */
    private final class ReadCounter {
        final int total;
        final String prefix;
        int remaining;
        int ok;

        ReadCounter(int total, String prefix) {
            this.total = total;
            this.prefix = prefix;
            this.remaining = total;
        }

        void onReadDone(boolean success) {
            if (success) ok++;
            if (--remaining == 0 && !destroyed) {
                Ui.toastLong(ctx, prefix + ok + "/" + total + " 项");
            }
        }
    }

    private List<RowModel> currentPageRows() {
        List<RowModel> rows = new ArrayList<>();
        int start = page * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE && start + i < ROW_COUNT; i++) {
            rows.add(models[start + i]);
        }
        return rows;
    }

    private void readRowValue(final RowModel m, final int index, final int kind,
                              final ReadCounter counter) {
        final String tagA = session.tagA();
        session.readValue(tagA, index, (tag, idx, value) -> {
            if (destroyed) return;
            if (value != null) {
                if (kind == 0 && !m.lenDirty) m.lenText = Ui.trimNum(value);
                if (kind == 1 && !m.paramDirty) m.paramText = Ui.trimNum(value);
            }
            adapter.notifyDataSetChanged();
            counter.onReadDone(value != null);
        });
    }

    private void readHeaderValue(final int index, final ReadCounter counter) {
        final String tagA = session.tagA();
        session.readValue(tagA, index, (tag, idx, value) -> {
            if (destroyed) return;
            if (value != null) {
                if (index == SEGMENT_INDEX) {
                    tvSegment.setText("段数 " + tagA + "[" + index + "]：" + Ui.trimNum(value));
                } else if (index == TOTAL_INDEX) {
                    etTotal.setText(Ui.trimNum(value));
                }
            }
            counter.onReadDone(value != null);
        });
    }

    private List<RowModel> allRows() {
        List<RowModel> out = new ArrayList<>(ROW_COUNT);
        for (int i = 0; i < ROW_COUNT; i++) out.add(models[i]);
        return out;
    }

    private List<RowModel> selectedRows() {
        List<RowModel> out = new ArrayList<>();
        for (int r : selected) out.add(models[r - 1]);
        return out;
    }

    // ------------------------------------------------------------------ 写操作

    private void writePage() {
        if (!session.isConnected()) {
            Ui.toast(ctx, "尚未连接设备，请先在设置中连接");
            return;
        }
        List<RowModel> list = dirtyRowsIn(currentPageRows());
        if (list.isEmpty()) {
            Ui.toast(ctx, "本页没有需要写入的修改");
            return;
        }
        writeRowsSequential(list, "写入本页完成");
    }

    private void batchWrite() {
        if (!session.isConnected()) {
            Ui.toast(ctx, "尚未连接设备，请先在设置中连接");
            return;
        }
        List<RowModel> pool = selected.isEmpty() ? allRows() : selectedRows();
        List<RowModel> list = dirtyRowsIn(pool);
        if (list.isEmpty()) {
            Ui.toast(ctx, "没有需要写入的修改");
            return;
        }
        writeRowsSequential(list, "批量写入完成");
    }

    /** 按行逐个串行写（行内也按单地址逐个写，session 队列天然串行 + 每地址后 300ms）。 */
    private void writeRowsSequential(List<RowModel> list, final String prefix) {
        final int[] index = {0};
        final int[] addrOk = {0};
        final int[] addrTotal = {0};
        stepWrite(list, prefix, index, addrOk, addrTotal);
    }

    private void stepWrite(final List<RowModel> list, final String prefix,
                           final int[] index, final int[] addrOk, final int[] addrTotal) {
        if (destroyed) return;
        if (index[0] >= list.size()) {
            Ui.toastLong(ctx, prefix + " 已写入 " + addrOk[0] + "/" + addrTotal[0]
                    + " 个地址（未自动套用）");
            return;
        }
        RowModel m = list.get(index[0]++);
        writeRowInternal(m, (result) -> {
            addrOk[0] += result[0];
            addrTotal[0] += result[1];
            adapter.notifyDataSetChanged();
            stepWrite(list, prefix, index, addrOk, addrTotal);
        });
    }

    private void writeRowInternal(final RowModel m,
                                  final java.util.function.Consumer<int[]> done) {
        final String tagA = session.tagA();
        final List<int[]> ops = new ArrayList<>();
        if (m.lenDirty) ops.add(new int[]{rowLengthIndex(m.row), 0});
        if (m.paramDirty) ops.add(new int[]{rowParamIndex(m.row), 1});
        if (ops.isEmpty()) {
            done.accept(new int[]{0, 0});
            return;
        }
        final int[] remaining = {ops.size()};
        final int[] ok = {0};
        for (int[] op : ops) {
            double value = op[1] == 0 ? Ui.parseNumber(m.lenText) : Ui.parseNumber(m.paramText);
            session.write(tagA, op[0], value, (okCount, msg) -> {
                if (okCount > 0) {
                    ok[0]++;
                    if (op[1] == 0) {
                        m.lenDirty = false;
                        m.lenText = "";
                    } else {
                        m.paramDirty = false;
                        m.paramText = "";
                    }
                }
                if (--remaining[0] == 0) done.accept(new int[]{ok[0], ops.size()});
            });
        }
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

    // ------------------------------------------------------------------ 外部

    public void onVisible(boolean visible) {
        if (visible && !groupLoaded && session.isConnected()) {
            readGroup(group, true);
        }
    }

    public void onLaserChanged() {
        for (RowModel m : models) {
            m.lenDirty = false;
            m.paramDirty = false;
            m.lenText = "";
            m.paramText = "";
        }
        if (adapter != null) adapter.notifyDataSetChanged();
        if (etTotal != null) {
            Double v = session.cached(session.tagA(), TOTAL_INDEX);
            etTotal.setText(v == null ? "" : Ui.trimNum(v));
        }
        if (tvSegment != null) {
            tvSegment.setText("段数 " + session.tagA() + "[" + SEGMENT_INDEX + "]：—");
        }
    }

    public void detach() {
        destroyed = true;
    }
}
