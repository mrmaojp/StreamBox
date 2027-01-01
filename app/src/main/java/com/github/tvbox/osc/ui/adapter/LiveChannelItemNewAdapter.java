package com.github.tvbox.osc.ui.adapter;

import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.blankj.utilcode.util.ColorUtils;
import com.chad.library.adapter.base.BaseQuickAdapter;
import com.chad.library.adapter.base.BaseViewHolder;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.bean.LiveChannelItem;
import com.github.tvbox.osc.util.live.LiveFavoriteStore;

import java.util.ArrayList;

/**
 * @author pj567
 * @date :2021/1/12
 * @description:
 */
public class LiveChannelItemNewAdapter extends BaseQuickAdapter<LiveChannelItem, BaseViewHolder> {
    private int selectedChannelIndex = -1;
    private int focusedChannelIndex = -1;
    private OnFavoriteClickListener favoriteClickListener;

    public interface OnFavoriteClickListener {
        void onFavoriteClick(int position);
    }

    public LiveChannelItemNewAdapter() {
        super(R.layout.item_live_channel_new, new ArrayList<>());
    }

    public void setOnFavoriteClickListener(OnFavoriteClickListener listener) {
        this.favoriteClickListener = listener;
    }

    @Override
    protected void convert(BaseViewHolder holder, LiveChannelItem item) {
        View root = holder.getView(R.id.root);

        TextView tvChannelNum = holder.getView(R.id.tvChannelNum);
        TextView tvChannel = holder.getView(R.id.tvChannelName);
        ImageView ivFavorite = holder.getView(R.id.ivFavorite);
        tvChannelNum.setText(String.format("%s", item.getChannelNum()));
        tvChannel.setText(item.getChannelName());

        int channelIndex = item.getChannelIndex();
        boolean selected = channelIndex == selectedChannelIndex && channelIndex != focusedChannelIndex;
        //收藏态：实心星标 + 品牌色；选中行是品牌底色，星标换成白色保证可见
        boolean favorite = LiveFavoriteStore.isFavorite(item.getChannelName());
        ivFavorite.setImageResource(favorite ? R.drawable.ic_live_star_filled : R.drawable.ic_live_star_outline);
        int starColor;
        if (selected) {
            starColor = ColorUtils.getColor(favorite ? R.color.white : R.color.white_85);
        } else {
            starColor = ColorUtils.getColor(favorite ? R.color.brand_primary : R.color.nav_unselect);
        }
        ivFavorite.setColorFilter(starColor);
        ivFavorite.setAlpha(favorite ? 1f : 0.55f);
        final int position = holder.getAdapterPosition();
        ivFavorite.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (favoriteClickListener != null && position != RecyclerView.NO_POSITION) {
                    favoriteClickListener.onFavoriteClick(position);
                }
            }
        });

        if (selected) {
            tvChannelNum.setTextColor(mContext.getResources().getColor(R.color.white));
            tvChannel.setTextColor(mContext.getResources().getColor(R.color.white));
            root.setBackground(mContext.getResources().getDrawable(R.drawable.bg_r_common_solid_primary));
        } else {
            tvChannelNum.setTextColor(ColorUtils.getColor(R.color.text_foreground));
            tvChannel.setTextColor(ColorUtils.getColor(R.color.text_foreground));
            root.setBackground(mContext.getResources().getDrawable(R.drawable.bg_transparent));
        }
    }

    public void setSelectedChannelIndex(int selectedChannelIndex) {
        if (selectedChannelIndex == this.selectedChannelIndex) return;
        int preSelectedChannelIndex = this.selectedChannelIndex;
        this.selectedChannelIndex = selectedChannelIndex;
        if (preSelectedChannelIndex != -1)
            notifyItemChanged(preSelectedChannelIndex);
        if (this.selectedChannelIndex != -1)
            notifyItemChanged(this.selectedChannelIndex);
    }

    public void setFocusedChannelIndex(int focusedChannelIndex) {
        int preFocusedChannelIndex = this.focusedChannelIndex;
        this.focusedChannelIndex = focusedChannelIndex;
        if (preFocusedChannelIndex != -1)
            notifyItemChanged(preFocusedChannelIndex);
        if (this.focusedChannelIndex != -1)
            notifyItemChanged(this.focusedChannelIndex);
        else if (this.selectedChannelIndex != -1)
            notifyItemChanged(this.selectedChannelIndex);
    }
}
