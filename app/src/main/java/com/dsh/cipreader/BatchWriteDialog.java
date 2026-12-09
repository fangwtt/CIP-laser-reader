package com.dsh.cipreader;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Full-screen-ish dialog for entering one value per selected address. */
public final class BatchWriteDialog {

    public interface Listener {
        void onConfirm(Map<String, Double> values);
    }

    private BatchWriteDialog() {
    }

    public static void show(Activity activity, List<CatalogEntry> entries, int laser,
                            Map<String, String> currentValues,
                            Map<String, ValueFormat> formats, Listener listener) {
        if (entries.isEmpty()) {
            Toast.makeText(activity, "没有选中的地址", Toast.LENGTH_SHORT).show();
            return;
        }
        if (entries.size() > 100) {
            Toast.makeText(activity, "一次最多批量写入 100 个地址，请减少选择", Toast.LENGTH_LONG).show();
            return;
        }

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 16);
        root.setPadding(pad, dp(activity, 6), pad, 0);

        TextView intro = new TextView(activity);
        intro.setText("为每个地址输入新值。写入会立即发送到激光软件。");
        intro.setTextColor(0xFF64748B);
        intro.setTextSize(11);
        intro.setPadding(0, 0, 0, dp(activity, 6));
        root.addView(intro);

        ScrollView scroll = new ScrollView(activity);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        LayoutInflater inflater = LayoutInflater.from(activity);
        List<CatalogEntry> ordered = new ArrayList<>(entries);
        List<EditText> inputs = new ArrayList<>(ordered.size());

        for (CatalogEntry entry : ordered) {
            View row = inflater.inflate(R.layout.item_batch_write, list, false);
            TextView name = row.findViewById(R.id.tvName);
            TextView addr = row.findViewById(R.id.tvAddr);
            EditText input = row.findViewById(R.id.etValue);
            ValueFormat format = formats.get(entry.id);
            if (format == null) format = ValueFormat.AUTO;
            name.setText(entry.name);
            String typeHint = format.type != null ? format.type.name() : "按读取类型";
            addr.setText(entry.address(laser) + " · " + typeHint
                    + (entry.unit.isEmpty() ? "" : " · " + entry.unit));
            String current = currentValues.get(entry.id);
            if (isNumeric(current)) input.setText(current);
            input.setInputType(InputType.TYPE_CLASS_NUMBER
                    | InputType.TYPE_NUMBER_FLAG_DECIMAL
                    | InputType.TYPE_NUMBER_FLAG_SIGNED);
            inputs.add(input);
            list.addView(row);
        }
        scroll.addView(list, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(activity, 360)));

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("批量写入 · " + ordered.size() + " 个地址")
                .setView(root)
                .setPositiveButton("下一步", null)
                .setNegativeButton("取消", null)
                .create();
        dialog.setOnShowListener(d -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setSoftInputMode(
                        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                    Map<String, Double> values = new LinkedHashMap<>();
                    for (int i = 0; i < ordered.size(); i++) {
                        String text = inputs.get(i).getText().toString().trim();
                        if (text.isEmpty()) {
                            Toast.makeText(activity, "请填写：" + ordered.get(i).name,
                                    Toast.LENGTH_LONG).show();
                            inputs.get(i).requestFocus();
                            return;
                        }
                        double value;
                        try {
                            value = Double.parseDouble(text);
                        } catch (NumberFormatException e) {
                            Toast.makeText(activity, "数值无效：" + text, Toast.LENGTH_LONG).show();
                            inputs.get(i).requestFocus();
                            return;
                        }
                        if (Double.isNaN(value) || Double.isInfinite(value)) {
                            Toast.makeText(activity, "数值无效：" + text, Toast.LENGTH_LONG).show();
                            return;
                        }
                        values.put(ordered.get(i).id, value);
                    }
                    dialog.dismiss();
                    listener.onConfirm(values);
                });
        });
        dialog.show();
    }

    private static boolean isNumeric(String s) {
        if (s == null || s.isEmpty() || "—".equals(s) || s.contains("不符")) return false;
        try {
            Double.parseDouble(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
