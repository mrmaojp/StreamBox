package com.github.tvbox.osc.ui.fragment;

import android.net.Uri;
import android.util.Base64;
import android.view.View;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.github.tvbox.osc.api.ApiConfig;
import com.github.tvbox.osc.base.BaseVbFragment;
import com.github.tvbox.osc.bean.LiveChannelGroup;
import com.github.tvbox.osc.bean.LiveChannelItem;
import com.github.tvbox.osc.databinding.FragmentLiveBinding;
import com.github.tvbox.osc.ui.activity.LiveActivity;
import com.github.tvbox.osc.ui.adapter.LiveChannelGroupNewAdapter;
import com.github.tvbox.osc.ui.adapter.LiveChannelItemNewAdapter;
import com.github.tvbox.osc.ui.widget.LinearSpacingItemDecoration;
import com.github.tvbox.osc.util.FastClickCheckUtil;
import com.github.tvbox.osc.util.HawkConfig;
import com.github.tvbox.osc.util.live.TxtSubscribe;
import com.google.gson.JsonArray;
import com.lzy.okgo.OkGo;
import com.lzy.okgo.callback.AbsCallback;
import com.lzy.okgo.model.Response;
import com.orhanobut.hawk.Hawk;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * 底部导航「直播」页：顶部按分组切换，下方列出频道，点击频道进入直播播放页。
 */
public class LiveFragment extends BaseVbFragment<FragmentLiveBinding> {

    private final List<LiveChannelGroup> channelGroupList = new ArrayList<>();
    private LiveChannelGroupNewAdapter channelGroupAdapter;
    private LiveChannelItemNewAdapter channelItemAdapter;

    private int selectedGroupIndex = -1;
    private String loadedKey = "";
    private boolean loading = false;

    @Override
    protected void init() {
        channelGroupAdapter = new LiveChannelGroupNewAdapter();
        mBinding.rvLiveGroup.setLayoutManager(new LinearLayoutManager(mContext, RecyclerView.HORIZONTAL, false));
        mBinding.rvLiveGroup.addItemDecoration(new LinearSpacingItemDecoration(10, false));
        mBinding.rvLiveGroup.setAdapter(channelGroupAdapter);
        channelGroupAdapter.setOnItemClickListener(new BaseQuickAdapter.OnItemClickListener() {
            @Override
            public void onItemClick(BaseQuickAdapter adapter, View view, int position) {
                FastClickCheckUtil.check(view);
                selectGroup(position);
            }
        });

        channelItemAdapter = new LiveChannelItemNewAdapter();
        mBinding.rvLiveChannel.setLayoutManager(new LinearLayoutManager(mContext));
        mBinding.rvLiveChannel.setAdapter(channelItemAdapter);
        channelItemAdapter.setOnItemClickListener(new BaseQuickAdapter.OnItemClickListener() {
            @Override
            public void onItemClick(BaseQuickAdapter adapter, View view, int position) {
                FastClickCheckUtil.check(view);
                openChannel(position);
            }
        });

        loadChannelGroups();
    }

    /**
     * 回到本页时调用：直播源被修改过则重新加载，否则保留当前分组与滚动位置
     */
    public void refresh() {
        if (loading) return;
        List<LiveChannelGroup> list = ApiConfig.get().getChannelGroupList();
        String key = buildKey(list);
        if (key.equals(loadedKey) && !channelGroupAdapter.getData().isEmpty()) {
            return;
        }
        loadChannelGroups();
    }

    private void loadChannelGroups() {
        List<LiveChannelGroup> list = ApiConfig.get().getChannelGroupList();
        if (list.isEmpty()) {
            showTip("暂无直播频道\n请先在「设置」中配置直播源");
            return;
        }
        if (list.size() == 1 && list.get(0).getGroupName() != null
                && list.get(0).getGroupName().startsWith("http://127.0.0.1")) {
            loadProxyLives(list.get(0).getGroupName());
            return;
        }
        applyGroups(list);
    }

    /**
     * 直播接口模式下，分组名是一个本地代理地址，需要再从地址里解析出真实的 txt 频道列表
     */
    private void loadProxyLives(String url) {
        String realUrl;
        try {
            Uri parsedUrl = Uri.parse(url);
            realUrl = new String(Base64.decode(parsedUrl.getQueryParameter("ext"),
                    Base64.DEFAULT | Base64.URL_SAFE | Base64.NO_WRAP), "UTF-8");
        } catch (Throwable th) {
            showTip("暂无直播频道\n请先在「设置」中配置直播源");
            return;
        }
        showTip("正在加载直播频道…");
        loading = true;
        OkGo.<String>get(realUrl).execute(new AbsCallback<String>() {
            @Override
            public String convertResponse(okhttp3.Response response) throws Throwable {
                return response.body().string();
            }

            @Override
            public void onSuccess(Response<String> response) {
                loading = false;
                LinkedHashMap<String, LinkedHashMap<String, ArrayList<String>>> linkedHashMap = new LinkedHashMap<>();
                TxtSubscribe.parse(linkedHashMap, response.body());
                JsonArray livesArray = TxtSubscribe.live2JsonArray(linkedHashMap);
                ApiConfig.get().loadLives(livesArray);

                List<LiveChannelGroup> list = ApiConfig.get().getChannelGroupList();
                if (list.isEmpty()) {
                    showTip("暂无直播频道\n请先在「设置」中配置直播源");
                    return;
                }
                applyGroups(list);
            }

            @Override
            public void onError(Response<String> response) {
                super.onError(response);
                loading = false;
                showTip("直播频道加载失败\n请检查网络或直播源是否可用");
            }
        });
    }

    private void applyGroups(List<LiveChannelGroup> list) {
        channelGroupList.clear();
        for (LiveChannelGroup group : list) {
            if (group.getLiveChannels() != null && !group.getLiveChannels().isEmpty()) {
                channelGroupList.add(group);
            }
        }
        if (channelGroupList.isEmpty()) {
            showTip("暂无直播频道\n请先在「设置」中配置直播源");
            return;
        }
        mBinding.llLiveTip.setVisibility(View.GONE);
        mBinding.rvLiveGroup.setVisibility(View.VISIBLE);
        mBinding.rvLiveChannel.setVisibility(View.VISIBLE);

        int index = selectedGroupIndex;
        if (index < 0 || index >= channelGroupList.size() || hasPassword(channelGroupList.get(index))) {
            index = firstNoPasswordGroup();
        }
        channelGroupAdapter.setNewData(channelGroupList);
        channelGroupAdapter.setSelectedGroupIndex(-1);
        selectGroup(index);
        loadedKey = buildKey(channelGroupList);
    }

    private void selectGroup(int groupIndex) {
        if (groupIndex < 0 || groupIndex >= channelGroupList.size()) return;
        selectedGroupIndex = groupIndex;
        channelGroupAdapter.setSelectedGroupIndex(groupIndex);

        LiveChannelGroup group = channelGroupList.get(groupIndex);
        List<LiveChannelItem> channels = group.getLiveChannels();
        channelItemAdapter.setSelectedChannelIndex(-1);
        channelItemAdapter.setNewData(channels == null ? new ArrayList<>() : new ArrayList<>(channels));
        mBinding.rvLiveChannel.scrollToPosition(0);
    }

    private void openChannel(int position) {
        if (selectedGroupIndex < 0 || selectedGroupIndex >= channelGroupList.size()) return;
        List<LiveChannelItem> channels = channelGroupList.get(selectedGroupIndex).getLiveChannels();
        if (channels == null || position < 0 || position >= channels.size()) return;
        LiveChannelItem item = channels.get(position);
        // 直播页启动时会读取上次播放的频道名，这里先写入，进入后直接播这个频道
        Hawk.put(HawkConfig.LIVE_CHANNEL, item.getChannelName());
        jumpActivity(LiveActivity.class);
    }

    private void showTip(String text) {
        mBinding.rvLiveGroup.setVisibility(View.GONE);
        mBinding.rvLiveChannel.setVisibility(View.GONE);
        mBinding.tvLiveTip.setText(text);
        mBinding.llLiveTip.setVisibility(View.VISIBLE);
    }

    private int firstNoPasswordGroup() {
        for (int i = 0; i < channelGroupList.size(); i++) {
            if (!hasPassword(channelGroupList.get(i))) return i;
        }
        return 0;
    }

    private boolean hasPassword(LiveChannelGroup group) {
        String password = group.getGroupPassword();
        return password != null && !password.isEmpty();
    }

    private String buildKey(List<LiveChannelGroup> list) {
        StringBuilder builder = new StringBuilder();
        builder.append(list.size());
        for (LiveChannelGroup group : list) {
            builder.append('|').append(group.getGroupName())
                    .append(':').append(group.getLiveChannels() == null ? 0 : group.getLiveChannels().size());
        }
        return builder.toString();
    }
}
