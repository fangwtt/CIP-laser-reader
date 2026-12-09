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
    }

    private final LayoutInflater inflater;
    private final Listener listener;
    private final int colorNormal;
    private final int colorAlt;
    private final Map<String, String> values;
    private List<CatalogEntry> entries = Collections.emptyList();
    private Set<String> selected = Collections.emptySet();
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
        this.colorAlt = 0xFFF8FAFC;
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
                    }
                }
            };
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        final CatalogEntry entry = entries.get(position);
        boolean isSelected = selected.contains(entry.id);
        if (isSelected) {
            convertView.setBackgroundResource(R.drawable.bg_row_selected);
        } else {
            convertView.setBackgroundColor(position % 2 == 0 ? colorNormal : colorAlt);
        }

        holder.name.setText(entry.name);
        holder.name.setTextColor(entry.defined ? 0xFF0F172A : 0xFF94A3B8);
        holder.addr.setText(entry.address(laser));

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
            holder.value.setBackgroundResource(R.drawable.bg_value_edit);
            holder.value.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                    | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                    | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
            holder.value.setTextColor(0xFF0F172A);
        } else {
            holder.value.removeTextChangedListener(holder.watcher);
            holder.value.setVisibility(View.GONE);
            holder.valueRead.setVisibility(View.VISIBLE);
            holder.valueRead.setText(value == null ? "—" : value);
            holder.valueRead.setTextColor(value == null ? 0xFF94A3B8 : 0xFF0F172A);
        }

        String type = types.get(entry.id);
        holder.type.setText(type == null ? "未读" : type);

        holder.check.setOnCheckedChangeListener(null);
        holder.check.setChecked(isSelected);
        holder.check.setOnCheckedChangeListener((buttonView, checked) ->
                listener.onToggle(entry, checked));

        holder.write.setOnClickListener(v -> listener.onWrite(entry));
        convertView.setOnClickListener(v -> listener.onClick(entry));
        return convertView;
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
    }
}
