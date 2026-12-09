package com.dsh.cipreader;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 激光参数页：两列玻璃分组卡片（数据与 webapp 完全一致）+ 单列「激光参数」。
 * 点字段弹玻璃编辑框改值后写该单地址；操作条：读取本页（串行读卡片全部地址）/
 * 写入本页（只写已修改字段）/ 套用。写入成功后不自动套用。
 */
public final class PageLaserParams {
    static final class FieldDef {
        final String name;
        final int index;
        final String unit;

        FieldDef(String name, int index, String unit) {
            this.name = name;
            this.index = index;
            this.unit = unit;
        }
    }

    static final class GroupDef {
        final String title;
        final boolean wide;
        final FieldDef[] fields;

        GroupDef(String title, boolean wide, FieldDef[] fields) {
            this.title = title;
            this.wide = wide;
            this.fields = fields;
        }
    }

    /** 与 webapp/src/lib/constants.ts 的 LASER_GROUPS 完全一致（18 项）。 */
    private static final GroupDef[] GROUPS = {
            new GroupDef("极耳顶部切割参数(A)", false, new FieldDef[]{
                    new FieldDef("极耳顶部功率", 444, "%"),
                    new FieldDef("极耳顶部频率", 445, "kHz"),
            }),
            new GroupDef("定位孔切割参数", false, new FieldDef[]{
                    new FieldDef("定位孔功率", 409, "%"),
                    new FieldDef("定位孔频率", 410, "kHz"),
            }),
            new GroupDef("极耳切割参数(B)", false, new FieldDef[]{
                    new FieldDef("箔材功率", 1, "%"),
                    new FieldDef("箔材频率", 267, "kHz"),
                    new FieldDef("削薄高度", 423, "mm"),
                    new FieldDef("削薄功率", 424, "%"),
                    new FieldDef("削薄频率", 425, "kHz"),
            }),
            new GroupDef("基材切割参数(D)", false, new FieldDef[]{
                    new FieldDef("基材功率", 280, "%"),
                    new FieldDef("基材频率", 405, "kHz"),
            }),
            new GroupDef("直线切割参数(E)", false, new FieldDef[]{
                    new FieldDef("直线功率", 446, "%"),
                    new FieldDef("直线频率", 447, "kHz"),
            }),
            new GroupDef("激光参数", true, new FieldDef[]{
                    new FieldDef("激光波型", 406, "0~63"),
                    new FieldDef("激光速度", 0, "mm/s"),
                    new FieldDef("激光功率", 421, "%"),
                    new FieldDef("激光頻率", 2, "kHz"),
                    new FieldDef("激光占空比", 3, "%"),
                    new FieldDef("光學脈寬", 9, "us"),
            }),
    };

    private static final class FieldRef {
        final FieldDef def;
        final TextView value;
        final TextView addr;
        final View dot;

        FieldRef(FieldDef def, TextView value, TextView addr, View dot) {
            this.def = def;
            this.value = value;
            this.addr = addr;
            this.dot = dot;
        }
    }

    private final Context ctx;
    private final CipSession session;
    private final Map<String, Double> dirty = new LinkedHashMap<>();
    private final List<FieldRef> fieldRefs = new ArrayList<>();
    private final int totalFields;
    private boolean destroyed;

    public PageLaserParams(Context ctx, CipSession session) {
        this.ctx = ctx;
        this.session = session;
        int n = 0;
        for (GroupDef g : GROUPS) n += g.fields.length;
        totalFields = n;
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

        host.addView(buildActionBar());
        for (GroupDef group : GROUPS) {
            host.addView(buildGroupCard(group), topLp());
        }
        return scroll;
    }

    private LinearLayout.LayoutParams topLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(ctx, 12), 0, 0);
        return lp;
    }

    private View buildActionBar() {
        LinearLayout card = Ui.card(ctx);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        Button btnRead = Ui.primary(ctx, "读取本页");
        row.addView(btnRead, new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f));
        Button btnWrite = Ui.secondaryButton(ctx, "写入本页");
        LinearLayout.LayoutParams writeLp = new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f);
        writeLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        row.addView(btnWrite, writeLp);
        Button btnApply = Ui.primary(ctx, "套用");
        LinearLayout.LayoutParams applyLp = new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f);
        applyLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        row.addView(btnApply, applyLp);
        card.addView(row);

        TextView note = Ui.secondary(ctx, "共 " + totalFields
                + " 项 · 写入本页仅写修改过的字段，写入成功后不自动套用", 11);
        note.setPadding(0, Ui.dp(ctx, 8), 0, 0);
        card.addView(note);

        btnRead.setOnClickListener(v -> readPage());
        btnWrite.setOnClickListener(v -> writePage());
        btnApply.setOnClickListener(v -> applyNow());
        return card;
    }

    // ------------------------------------------------------------------ 卡片

    private View buildGroupCard(GroupDef group) {
        LinearLayout card = Ui.card(ctx);
        TextView title = Ui.cardTitle(ctx, group.title);
        card.addView(title);

        if (group.wide) {
            LinearLayout grid = new LinearLayout(ctx);
            grid.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            gridLp.setMargins(0, Ui.dp(ctx, 6), 0, 0);
            card.addView(grid, gridLp);
            for (int i = 0; i < group.fields.length; i += 2) {
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                grid.addView(row, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                row.addView(buildFieldRow(group.fields[i]), new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                if (i + 1 < group.fields.length) {
                    LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    rightLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
                    row.addView(buildFieldRow(group.fields[i + 1]), rightLp);
                }
            }
        } else {
            for (FieldDef f : group.fields) {
                card.addView(buildFieldRow(f), new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }
        return card;
    }

    private View buildFieldRow(final FieldDef def) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 7), Ui.dp(ctx, 10), Ui.dp(ctx, 7));
        row.setBackgroundResource(R.drawable.bg_field_row);
        row.setClickable(true);

        LinearLayout left = new LinearLayout(ctx);
        left.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(ctx);
        name.setText(def.name);
        name.setTextSize(13);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        name.setTextColor(0xFF1D1D1F);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        left.addView(name);
        TextView addr = Ui.secondary(ctx, session.tagA() + "[" + def.index + "]", 11);
        left.addView(addr);
        row.addView(left, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View dot = new View(ctx);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setColor(0xFF0EA5E9);
        dotBg.setShape(GradientDrawable.OVAL);
        dot.setBackground(dotBg);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(
                Ui.dp(ctx, 6), Ui.dp(ctx, 6));
        dotLp.setMargins(0, 0, Ui.dp(ctx, 6), 0);
        row.addView(dot, dotLp);
        dot.setVisibility(View.GONE);

        TextView value = new TextView(ctx);
        value.setTextSize(14);
        value.setTypeface(Typeface.DEFAULT_BOLD);
        value.setGravity(Gravity.END);
        value.setSingleLine(true);
        row.addView(value, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (!def.unit.isEmpty()) {
            TextView unit = Ui.secondary(ctx, def.unit, 11);
            LinearLayout.LayoutParams unitLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            unitLp.setMargins(Ui.dp(ctx, 6), 0, 0, 0);
            row.addView(unit, unitLp);
        }

        row.setOnClickListener(v -> showEditDialog(def));
        FieldRef ref = new FieldRef(def, value, addr, dot);
        fieldRefs.add(ref);
        refreshField(ref);
        return row;
    }

    private String key(FieldDef def) {
        return session.tagA() + "|" + def.index;
    }

    private void refreshField(FieldRef ref) {
        String key = key(ref.def);
        Double v = dirty.containsKey(key) ? dirty.get(key)
                : session.cached(session.tagA(), ref.def.index);
        boolean isDirty = dirty.containsKey(key);
        ref.value.setText(Ui.valueText(v, ref.def.unit));
        ref.value.setTextColor(isDirty ? 0xFF0284C7 : v == null ? 0xFF8E8E93 : 0xFF1D1D1F);
        ref.dot.setVisibility(isDirty ? View.VISIBLE : View.GONE);
    }

    private void refreshAllFields() {
        for (FieldRef ref : fieldRefs) refreshField(ref);
    }

    // ------------------------------------------------------------------ 弹窗

    private void showEditDialog(final FieldDef def) {
        final String key = key(def);
        Double current = dirty.containsKey(key) ? dirty.get(key)
                : session.cached(session.tagA(), def.index);
        final LinearLayout body = Ui.dialogBody(ctx, def.name);
        TextView desc = Ui.secondary(ctx, session.tagA() + "[" + def.index + "] · 当前值 "
                + (current == null ? "—" : Ui.fmt4(current))
                + (def.unit.isEmpty() ? "" : " " + def.unit), 12);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descLp.setMargins(0, Ui.dp(ctx, 6), 0, 0);
        body.addView(desc, descLp);

        final EditText input = new EditText(ctx);
        input.setSingleLine(true);
        input.setBackgroundResource(R.drawable.bg_input);
        input.setPadding(Ui.dp(ctx, 10), 0, Ui.dp(ctx, 10), 0);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        input.setTextSize(14);
        input.setTextColor(0xFF1D1D1F);
        input.setSelectAllOnFocus(true);
        input.setText(current == null ? "" : Ui.trimNum(current));
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 40));
        inputLp.setMargins(0, Ui.dp(ctx, 10), 0, 0);
        body.addView(input, inputLp);

        final TextView error = Ui.secondary(ctx, "", 11);
        error.setTextColor(0xFFDC2626);
        LinearLayout.LayoutParams errLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        errLp.setMargins(0, Ui.dp(ctx, 6), 0, 0);
        error.setVisibility(View.GONE);
        body.addView(error, errLp);

        LinearLayout buttons = new LinearLayout(ctx);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnRowLp.setMargins(0, Ui.dp(ctx, 14), 0, 0);
        body.addView(buttons, btnRowLp);

        final AlertDialog dialog = Ui.showDialog(ctx, body);
        final Button cancel = Ui.secondaryButton(ctx, "取消");
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f));
        final Button write = Ui.primary(ctx, "写入");
        LinearLayout.LayoutParams writeLp = new LinearLayout.LayoutParams(0, Ui.dp(ctx, 40), 1f);
        writeLp.setMargins(Ui.dp(ctx, 8), 0, 0, 0);
        buttons.addView(write, writeLp);

        cancel.setOnClickListener(v -> {
            if (write.isEnabled()) dialog.dismiss();
        });
        write.setOnClickListener(v -> {
            Double number = Ui.parseNumber(input.getText().toString());
            if (number == null) {
                error.setText("请输入有效数字");
                error.setVisibility(View.VISIBLE);
                return;
            }
            write.setText("写入中…");
            write.setEnabled(false);
            cancel.setEnabled(false);
            session.write(session.tagA(), def.index, number, (okCount, msg) -> {
                if (destroyed) return;
                if (okCount > 0) {
                    dirty.remove(key);
                    refreshAllFields();
                    Ui.toast(ctx, "已写入 " + def.name + " = " + Ui.trimNum(number)
                            + (def.unit.isEmpty() ? "" : " " + def.unit));
                    dialog.dismiss();
                } else {
                    write.setText("写入");
                    write.setEnabled(true);
                    cancel.setEnabled(true);
                    error.setText(msg);
                    error.setVisibility(View.VISIBLE);
                }
            });
        });
        dialog.show();
    }

    // ------------------------------------------------------------------ 操作

    private void readPage() {
        if (!session.isConnected()) {
            Ui.toast(ctx, "尚未连接设备，请先在设置中连接");
            return;
        }
        final String tagA = session.tagA();
        final int[] remaining = {totalFields};
        final int[] ok = {0};
        for (GroupDef g : GROUPS) {
            for (FieldDef f : g.fields) {
                session.readValue(tagA, f.index, (tag, index, value) -> {
                    if (destroyed) return;
                    if (value != null) ok[0]++;
                    refreshAllFields();
                    if (--remaining[0] == 0) {
                        Ui.toastLong(ctx, "读取本页完成 成功 " + ok[0] + "/" + totalFields + " 项");
                    }
                });
            }
        }
    }

    private void writePage() {
        if (!session.isConnected()) {
            Ui.toast(ctx, "尚未连接设备，请先在设置中连接");
            return;
        }
        if (dirty.isEmpty()) {
            Ui.toast(ctx, "没有需要写入的修改");
            return;
        }
        final String tagA = session.tagA();
        final List<Map.Entry<String, Double>> entries = new ArrayList<>(dirty.entrySet());
        final int[] remaining = {entries.size()};
        final int[] ok = {0};
        for (Map.Entry<String, Double> e : entries) {
            final String key = e.getKey();
            final int index = Integer.parseInt(key.substring(key.indexOf('|') + 1));
            session.write(tagA, index, e.getValue(), (okCount, msg) -> {
                if (destroyed) return;
                if (okCount > 0) {
                    ok[0]++;
                    dirty.remove(key);
                }
                refreshAllFields();
                if (--remaining[0] == 0) {
                    Ui.toastLong(ctx, "已写入 " + ok[0] + " 个地址"
                            + (ok[0] == entries.size() ? "（未自动套用）"
                            : "，失败 " + (entries.size() - ok[0]) + " 个（未自动套用）"));
                }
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

    /** 切换激光：更新地址标签（tagA 变化），清空已改未写并重刷缓存值。 */
    public void onLaserChanged() {
        dirty.clear();
        String tagA = session.tagA();
        for (FieldRef ref : fieldRefs) {
            if (ref.addr != null) ref.addr.setText(tagA + "[" + ref.def.index + "]");
            refreshField(ref);
        }
    }

    public void detach() {
        destroyed = true;
    }
}
