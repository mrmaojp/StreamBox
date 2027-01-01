package com.github.tvbox.osc.ui.adapter;

import android.view.View;
import android.widget.TextView;

import com.blankj.utilcode.util.ColorUtils;
import com.chad.library.adapter.base.BaseQuickAdapter;
import com.chad.library.adapter.base.BaseViewHolder;
import com.github.tvbox.osc.R;

import java.util.ArrayList;
import java.util.List;

/**
 * 直播页「线路」列：一个频道的所有源，点一下即切源
 */
public class LiveSourceAdapter extends BaseQuickAdapter<LiveSourceAdapter.SourceEntry, BaseViewHolder> {

    /**
     * 线路条目：index 是源序号（与 LiveChannelItem.sourceIndex 对应），name 是源名称
     */
    public static class SourceEntry {
        public final int index;
        public final String name;

        public SourceEntry(int index, String name) {
            this.index = index;
            this.name = name;
        }
    }

    private int selectedIndex = -1;

    public LiveSourceAdapter() {
        super(R.layout.item_live_source, new ArrayList<>());
    }

    public static List<SourceEntry> build(List<String> names) {
        ArrayList<SourceEntry> entries = new ArrayList<>();
        if (names == null) return entries;
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            entries.add(new SourceEntry(i, name == null || name.isEmpty() ? "线路" + (i + 1) : name));
        }
        return entries;
    }

    @Override
    protected void convert(BaseViewHolder holder, SourceEntry item) {
        View root = holder.getView(R.id.root);
        TextView name = holder.getView(R.id.tvSourceName);
        name.setText(item.name);
        if (item.index == selectedIndex) {
            name.setTextColor(mContext.getResources().getColor(R.color.white));
            root.setBackground(mContext.getResources().getDrawable(R.drawable.bg_r_common_solid_primary));
        } else {
            name.setTextColor(ColorUtils.getColor(R.color.text_foreground));
            root.setBackground(mContext.getResources().getDrawable(R.drawable.bg_transparent));
        }
    }

    public void setSelectedIndex(int selectedIndex) {
        if (selectedIndex == this.selectedIndex) return;
        int preSelectedIndex = this.selectedIndex;
        this.selectedIndex = selectedIndex;
        if (preSelectedIndex != -1) notifyItemChanged(preSelectedIndex);
        if (this.selectedIndex != -1) notifyItemChanged(this.selectedIndex);
    }

    public int getSelectedIndex() {
        return selectedIndex;
    }
}
