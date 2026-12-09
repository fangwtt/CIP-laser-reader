package com.dsh.cipreader;

import android.content.Context;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class EntryAdapter extends BaseAdapter {

    public interface Listener {
        void onToggle(CatalogEntry entry, boolean checked);
        void onClick(CatalogEntry entry);
        void onWrite(CatalogEntry entry);
        void onEdit(CatalogEntry entry);
    }

    private final LayoutInflater inflater;
    private final Listener listener;
    private final int colorNormal;
    private final int colorAlt;
    private final Map<String, String> values;
    private List<CatalogEntry> entries = Collections.emptyList();
    private Set<String> selected = Collections.emptySet();
    private Set<String> dirtyIds = Collections.emptySet();
    private Map<String, String> types = Collections.emptyMap();
    private int laser = 1;
    private boolean showCheckbox = true;
    private boolean editable = false;
    private boolean showWrite = false;
    private boolean tabIsWrite = false;

    public EntryAdapter(Context context, Map<String, String> values, Listener listener) {
        this.inflater = LayoutInflater.from(context);
        this.listener = listener;
        this.values = values;
        this.colorNormal = 0xFFFFFFFF;
        this.colorAlt = 0xFFF2F6FC; // zebra：冷蓝灰白
    }

    /** 已改未写（EditText 有未写修改）的条目集合，由外部（Activity）维护。 */
    public void setDirtyIds(Set<String> dirtyIds) {
        this.dirtyIds = dirtyIds == null ? Collections.emptySet() : dirtyIds;
    }

    public void setData(List<CatalogEntry> data, int laser, Set<String> selected,
                        Map<String, String> types) {
        this.entries = data == null ? Collections.emptyList() : new ArrayList<>(data);
        this.laser = laser;
        this.selected = selected;
        this.types = types;
        notifyDataSetChanged();
    }

    public void refresh() {
        notifyDataSetChanged();
    }

    public void setMode(boolean showCheckbox, boolean editable, boolean showWrite) {
        this.showCheckbox = showCheckbox;
        this.editable = editable;
        this.showWrite = showWrite;
        this.tabIsWrite = editable && showWrite;
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return entries.size();
    }

    @Override
    public CatalogEntry getItem(int position) {
        return entries.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_entry, parent, false);
            holder = new ViewHolder();
            holder.check = convertView.findViewById(R.id.cbEntry);
            holder.name = convertView.findViewById(R.id.tvName);
            holder.addr = convertView.findViewById(R.id.tvAddr);
            holder.value = convertView.findViewById(R.id.etValue);
            holder.valueRead = convertView.findViewById(R.id.tvValueRead);
            holder.type = convertView.findViewById(R.id.tvType);
            holder.write = convertView.findViewById(R.id.tvWrite);
            holder.watcher = new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    if (holder.boundId != null) {
                        values.put(holder.boundId, s.toString());
                        dirtyIds.add(holder.boundId);
                        if (holder.value != null) {
                            holder.value.setBackgroundResource(R.drawable.bg_cell_dirty);
                        }
                        if (holder.entry != null) listener.onEdit(holder.entry);
                    }
                }
            };
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        final CatalogEntry entry = entries.get(position);
        holder.entry = entry;
        boolean isSelected = selected.contains(entry.id);
        if (isSelected) {
            convertView.setBackgroundResource(R.drawable.bg_row_selected);
        } else {
            convertView.setBackgroundColor(position % 2 == 0 ? colorNormal : colorAlt);
        }

        holder.name.setText(entry.name);
        holder.name.setTextColor(entry.defined ? 0xFF1D1D1F : 0xFF8E8E93);
        String type = types.get(entry.id);
        holder.addr.setText(entry.address(laser)
                + (type == null || "未读".equals(type) ? "" : " · " + type));
        holder.type.setText(entry.unit == null ? "" : entry.unit);

        holder.value.removeTextChangedListener(holder.watcher);
        holder.boundId = entry.id;
        String value = values.get(entry.id);
        holder.check.setVisibility(showCheckbox ? View.VISIBLE : View.INVISIBLE);
        holder.write.setVisibility(showWrite ? View.VISIBLE : View.GONE);
        if (editable && tabIsWrite) {
            holder.valueRead.setVisibility(View.GONE);
            holder.value.setVisibility(View.VISIBLE);
            holder.value.setText(value == null ? "" : value);
            holder.value.setHint("—");
            holder.value.addTextChangedListener(holder.watcher);
            holder.value.setFocusableInTouchMode(true);
            holder.value.setFocusable(true);
            holder.value.setClickable(true);
            holder.value.setCursorVisible(true);
            // 已改未写：未写修改 → 橙色 bg_cell_dirty
            boolean dirty = dirtyIds.contains(entry.id);
            holder.value.setBackgroundResource(dirty ? R.drawable.bg_cell_dirty : R.drawable.bg_value_edit);
            holder.value.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                    | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                    | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
            holder.value.setTextColor(0xFF1D1D1F);
        } else {
            holder.value.removeTextChangedListener(holder.watcher);
            holder.value.setVisibility(View.GONE);
            holder.valueRead.setVisibility(View.VISIBLE);
            String shown = displayValue(entry, value);
            holder.valueRead.setText(shown);
            holder.valueRead.setTextColor(value == null ? 0xFF8E8E93 : 0xFF1D1D1F);
        }

        holder.check.setOnCheckedChangeListener(null);
        holder.check.setChecked(isSelected);
        holder.check.setOnCheckedChangeListener((buttonView, checked) ->
                listener.onToggle(entry, checked));

        holder.write.setOnClickListener(v -> listener.onWrite(entry));
        convertView.setOnClickListener(v -> listener.onClick(entry));
        return convertView;
    }

    /**
     * 数值显示：软件 20.0000 风格（4 位小数）；0/1 字段显示 开/关；未读显示 —。
     */
    static String displayValue(CatalogEntry entry, String raw) {
        if (raw == null || raw.trim().isEmpty()) return "—";
        if ("0/1".equals(entry.unit)) {
            String t = raw.trim();
            if ("1".equals(t) || "1.0".equals(t)) return "开";
            if ("0".equals(t) || "0.0".equals(t)) return "关";
            return raw;
        }
        try {
            double d = Double.parseDouble(raw.trim());
            if (Double.isNaN(d) || Double.isInfinite(d)) return raw;
            return String.format(java.util.Locale.US, "%.4f", d);
        } catch (NumberFormatException e) {
            return raw;
        }
    }

    private static final class ViewHolder {
        CheckBox check;
        TextView name;
        TextView addr;
        EditText value;
        TextView valueRead;
        TextView type;
        TextView write;
        TextWatcher watcher;
        String boundId;
        CatalogEntry entry;
    }
}
