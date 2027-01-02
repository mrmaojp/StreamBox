package com.github.tvbox.osc.ui.adapter;

import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import com.blankj.utilcode.util.ColorUtils;
import com.chad.library.adapter.base.BaseQuickAdapter;
import com.chad.library.adapter.base.BaseViewHolder;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.bean.LiveChannelGroup;
import com.github.tvbox.osc.util.live.LiveFavoriteStore;

import java.util.ArrayList;


/**
 * @author pj567
 * @date :2021/1/12
 * @description:
 */
public class LiveChannelGroupNewAdapter extends BaseQuickAdapter<LiveChannelGroup, BaseViewHolder> {
    private int selectedGroupIndex = -1;
    private int focusedGroupIndex = -1;

    public LiveChannelGroupNewAdapter() {
        super(R.layout.item_live_channel_group_new, new ArrayList<>());
    }

    @Override
    protected void convert(BaseViewHolder holder, LiveChannelGroup item) {
        View root = holder.getView(R.id.root);
        TextView tvGroupName = holder.getView(R.id.tvChannelGroupName);
        ImageView ivGroupIcon = holder.getView(R.id.ivGroupIcon);
        View spGroupIconSpace = holder.getView(R.id.spGroupIconSpace);
        tvGroupName.setText(item.getGroupName());

        //收藏分组前面加星标，并显示等宽占位，让分组名和其他分组保持同样的居中位置
        boolean favoriteGroup = LiveFavoriteStore.FAVORITE_GROUP_NAME.equals(item.getGroupName());
        int iconVisibility = favoriteGroup ? View.VISIBLE : View.GONE;
        ivGroupIcon.setVisibility(iconVisibility);
        spGroupIconSpace.setVisibility(iconVisibility);
        if (favoriteGroup) {
            ivGroupIcon.setColorFilter(ColorUtils.getColor(R.color.brand_primary));
        }

        int groupIndex = item.getGroupIndex();
        if (groupIndex == selectedGroupIndex && groupIndex != focusedGroupIndex) {
            tvGroupName.setTextColor(mContext.getResources().getColor(R.color.white));
            root.setBackground(mContext.getResources().getDrawable(R.drawable.bg_r_common_solid_primary));
            if (favoriteGroup) {
                ivGroupIcon.setColorFilter(ColorUtils.getColor(R.color.white));
            }
        } else {
            tvGroupName.setTextColor(ColorUtils.getColor(R.color.text_foreground));
            root.setBackground(mContext.getResources().getDrawable(R.drawable.bg_transparent));
        }
    }

    public void setSelectedGroupIndex(int selectedGroupIndex) {
        if (selectedGroupIndex == this.selectedGroupIndex) return;
        int preSelectedGroupIndex = this.selectedGroupIndex;
        this.selectedGroupIndex = selectedGroupIndex;
        if (preSelectedGroupIndex != -1)
            notifyItemChanged(preSelectedGroupIndex);
        if (this.selectedGroupIndex != -1)
            notifyItemChanged(this.selectedGroupIndex);
    }

    public int getSelectedGroupIndex() {
        return selectedGroupIndex;
    }

    public void setFocusedGroupIndex(int focusedGroupIndex) {
        this.focusedGroupIndex = focusedGroupIndex;
        if (this.focusedGroupIndex != -1)
            notifyItemChanged(this.focusedGroupIndex);
        else if (this.selectedGroupIndex != -1)
            notifyItemChanged(this.selectedGroupIndex);
    }
}