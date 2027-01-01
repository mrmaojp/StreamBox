package com.github.tvbox.osc.ui.adapter;

import android.view.View;
import android.widget.TextView;

import com.blankj.utilcode.util.ColorUtils;
import com.chad.library.adapter.base.BaseQuickAdapter;
import com.chad.library.adapter.base.BaseViewHolder;
import com.github.tvbox.osc.R;

import java.util.ArrayList;

/**
 * 直播页「线路」列：一个频道的所有源，点一下即切源
 */
public class LiveSourceAdapter extends BaseQuickAdapter<String, BaseViewHolder> {

    private int selectedIndex = -1;

    public LiveSourceAdapter() {
        super(R.layout.item_live_source, new ArrayList<>());
    }

    @Override
    protected void convert(BaseViewHolder holder, String item) {
        View root = holder.getView(R.id.root);
        TextView name = holder.getView(R.id.tvSourceName);
        name.setText(item);
        if (holder.getLayoutPosition() == selectedIndex) {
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
