package com.github.tvbox.osc.ui.adapter;

import android.view.View;
import android.widget.TextView;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.chad.library.adapter.base.BaseViewHolder;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.bean.VodInfo;

import java.util.ArrayList;

/**
 * @author pj567
 * @date :2020/12/22
 * @description:
 */
public class SeriesFlagAdapter extends BaseQuickAdapter<VodInfo.VodSeriesFlag, BaseViewHolder> {
    public SeriesFlagAdapter() {
        super(R.layout.item_select_flag, new ArrayList<>());
    }

    @Override
    protected void convert(BaseViewHolder helper, VodInfo.VodSeriesFlag item) {
        View select = helper.getView(R.id.vFlag);
        select.setVisibility(View.GONE);
        TextView tvFlag = helper.getView(R.id.tvFlag);
        tvFlag.setText(item.name);
        helper.itemView.setBackgroundResource(item.selected ? R.drawable.bg_chip_on : R.drawable.bg_chip);
        tvFlag.setTextColor(item.selected
                ? android.graphics.Color.WHITE
                : androidx.core.content.ContextCompat.getColor(mContext, R.color.text_secondary));
    }
}