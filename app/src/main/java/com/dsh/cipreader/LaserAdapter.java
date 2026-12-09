package com.dsh.cipreader;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

public final class LaserAdapter extends BaseAdapter {
    private final LayoutInflater inflater;
    private final String[] values = new String[8];
    private final String[] types = new String[8];
    private String section = CatalogEntry.SECTION_A;
    private int index;
    private String paramName = "";
    private int current = 1;

    public LaserAdapter(Context context) {
        inflater = LayoutInflater.from(context);
    }

    public void setParam(String section, int index, String paramName) {
        this.section = section;
        this.index = index;
        this.paramName = paramName;
        notifyDataSetChanged();
    }

    public void setValue(int laser, String value, String type) {
        if (laser < 1 || laser > 8) return;
        values[laser - 1] = value;
        types[laser - 1] = type;
        notifyDataSetChanged();
    }

    public void clearValues() {
        for (int i = 0; i < 8; i++) {
            values[i] = null;
            types[i] = null;
        }
        notifyDataSetChanged();
    }

    public void setCurrent(int laser) {
        current = laser;
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return 8;
    }

    @Override
    public Object getItem(int position) {
        return position + 1;
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_laser, parent, false);
            holder = new ViewHolder();
            holder.laser = convertView.findViewById(R.id.tvLaser);
            holder.addr = convertView.findViewById(R.id.tvAddr);
            holder.name = convertView.findViewById(R.id.tvName);
            holder.value = convertView.findViewById(R.id.tvValue);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }
        int laser = position + 1;
        holder.laser.setText("激光 " + laser);
        String prefix = CatalogEntry.SECTION_B.equals(section) ? "B" : "A";
        holder.addr.setText(prefix + laser + "[" + index + "]");
        String type = types[position];
        holder.name.setText(type == null || type.isEmpty()
                ? paramName : paramName + " · " + type);
        String value = values[position];
        holder.value.setText(value == null ? "—" : value);
        holder.value.setTextColor(value == null ? 0xFF94A3B8 : 0xFF0F172A);
        if (laser == current) {
            convertView.setBackgroundResource(R.drawable.bg_row_selected);
        } else {
            convertView.setBackgroundColor(position % 2 == 0 ? 0xFFFFFFFF : 0xFFF8FAFC);
        }
        return convertView;
    }

    private static final class ViewHolder {
        TextView laser;
        TextView addr;
        TextView name;
        TextView value;
    }
}
