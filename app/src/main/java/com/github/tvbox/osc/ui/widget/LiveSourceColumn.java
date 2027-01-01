package com.github.tvbox.osc.ui.widget;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.github.tvbox.osc.bean.LiveChannelItem;
import com.github.tvbox.osc.ui.activity.LiveActivity;
import com.github.tvbox.osc.ui.adapter.LiveSourceAdapter;

import java.util.ArrayList;

/**
 * 直播页第三列：当前频道的线路列表，点一下直接切到该线路播放。
 * 自身从宿主 LiveActivity 读取当前频道（LiveActivity.getCurrentLiveChannelItem），
 * 频道或线路变化后自动刷新选中态，不侵入原直播页逻辑。
 */
public class LiveSourceColumn extends RecyclerView {

    private LiveSourceAdapter sourceAdapter;
    private LiveChannelItem lastChannelItem;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable refreshTask = new Runnable() {
        @Override
        public void run() {
            try {
                refreshFromActivity();
            } catch (Throwable ignored) {
            }
            handler.postDelayed(this, 400);
        }
    };

    public LiveSourceColumn(@NonNull Context context) {
        super(context);
        init();
    }

    public LiveSourceColumn(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public LiveSourceColumn(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setHasFixedSize(true);
        setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.VERTICAL, false));
        sourceAdapter = new LiveSourceAdapter();
        setAdapter(sourceAdapter);
        sourceAdapter.setOnItemClickListener(new BaseQuickAdapter.OnItemClickListener() {
            @Override
            public void onItemClick(BaseQuickAdapter adapter, View view, int position) {
                LiveActivity activity = getLiveActivity();
                if (activity == null || position < 0 || position >= adapter.getData().size()) return;
                Object data = adapter.getData().get(position);
                if (!(data instanceof LiveSourceAdapter.SourceEntry)) return;
                int index = ((LiveSourceAdapter.SourceEntry) data).index;
                try {
                    activity.switchingLine2Replay(index);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        handler.removeCallbacks(refreshTask);
        handler.post(refreshTask);
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(refreshTask);
        super.onDetachedFromWindow();
    }

    private void refreshFromActivity() {
        LiveActivity activity = getLiveActivity();
        if (activity == null) return;
        LiveChannelItem item = activity.getCurrentLiveChannelItem();
        if (item == null) {
            if (lastChannelItem != null) {
                lastChannelItem = null;
                sourceAdapter.setNewData(new ArrayList<LiveSourceAdapter.SourceEntry>());
                sourceAdapter.setSelectedIndex(-1);
            }
            return;
        }
        if (item != lastChannelItem) {
            lastChannelItem = item;
            ArrayList<String> names = item.getChannelSourceNames();
            sourceAdapter.setNewData(LiveSourceAdapter.build(names));
            sourceAdapter.setSelectedIndex(item.getSourceIndex());
            int target = item.getSourceIndex();
            if (target < 0) target = 0;
            try {
                smoothScrollToPosition(target);
            } catch (Throwable ignored) {
            }
        } else if (sourceAdapter.getSelectedIndex() != item.getSourceIndex()) {
            sourceAdapter.setSelectedIndex(item.getSourceIndex());
        }
    }

    private LiveActivity getLiveActivity() {
        Activity activity = getActivity(getContext());
        if (activity instanceof LiveActivity) return (LiveActivity) activity;
        return null;
    }

    private static Activity getActivity(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }
}
