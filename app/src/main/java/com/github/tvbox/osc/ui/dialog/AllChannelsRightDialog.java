package com.github.tvbox.osc.ui.dialog;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.databinding.DialogAllChannelBinding;
import com.github.tvbox.osc.ui.activity.LiveActivity;
import com.lxj.xpopup.core.DrawerPopupView;

import org.jetbrains.annotations.NotNull;

public class AllChannelsRightDialog extends DrawerPopupView {

    private final LiveActivity mActivity;
    private com.github.tvbox.osc.databinding.DialogAllChannelBinding mBinding;

    /** 频道数据变化时同步空态提示，保证一打开就是正确状态（切分组、长按收藏后都会刷新） */
    private final RecyclerView.AdapterDataObserver mEmptyObserver = new RecyclerView.AdapterDataObserver() {
        @Override
        public void onChanged() {
            refreshEmptyHint();
        }

        @Override
        public void onItemRangeChanged(int positionStart, int itemCount) {
            refreshEmptyHint();
        }

        @Override
        public void onItemRangeInserted(int positionStart, int itemCount) {
            refreshEmptyHint();
        }

        @Override
        public void onItemRangeRemoved(int positionStart, int itemCount) {
            refreshEmptyHint();
        }
    };

    public AllChannelsRightDialog(@NonNull @NotNull Context context) {
        super(context);
        mActivity = (LiveActivity) context;
    }

    @Override
    protected int getImplLayoutId() {
        return R.layout.dialog_all_channel;
    }

    @Override
    protected void onCreate() {
        super.onCreate();
        mBinding = DialogAllChannelBinding.bind(getPopupImplView());
        initChannelGroupView();
        initLiveChannelView();
        refreshEmptyHint();
    }

    @Override
    protected void onShow() {
        super.onShow();
        refreshEmptyHint();
    }

    @Override
    protected void onDismiss() {
        if (mActivity != null && mActivity.liveChannelItemAdapter != null) {
            try {
                mActivity.liveChannelItemAdapter.unregisterAdapterDataObserver(mEmptyObserver);
            } catch (Exception ignored) {
            }
        }
        super.onDismiss();
    }

    private void initChannelGroupView() {
        mBinding.mGroupGridView.setHasFixedSize(true);
        mBinding.mGroupGridView.setLayoutManager(new com.owen.tvrecyclerview.widget.V7LinearLayoutManager(getContext(), 1, false));
        if (mActivity.liveChannelGroupAdapter != null) {
            mBinding.mGroupGridView.setAdapter(mActivity.liveChannelGroupAdapter);
        }
    }

    private void initLiveChannelView() {
        mBinding.mChannelGridView.setHasFixedSize(true);
        mBinding.mChannelGridView.setLayoutManager(new com.owen.tvrecyclerview.widget.V7LinearLayoutManager(getContext(), 1, false));
        if (mActivity.liveChannelItemAdapter != null) {
            mBinding.mChannelGridView.setAdapter(mActivity.liveChannelItemAdapter);
            mActivity.liveChannelItemAdapter.registerAdapterDataObserver(mEmptyObserver);
        }
    }

    /** 当前分组没有频道时居中显示"暂无频道／长按频道可收藏" */
    private void refreshEmptyHint() {
        if (mBinding == null) return;
        TextView hint = mBinding.tvDrawerChannelEmpty;
        if (hint == null || mActivity == null) return;
        boolean empty = mActivity.liveChannelItemAdapter == null
                || mActivity.liveChannelItemAdapter.getData().isEmpty();
        hint.setVisibility(empty ? View.VISIBLE : View.GONE);
    }
}
