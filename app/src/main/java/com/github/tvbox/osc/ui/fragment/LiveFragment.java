package com.github.tvbox.osc.ui.fragment;

import android.net.Uri;
import android.util.Base64;
import android.view.View;

import androidx.recyclerview.widget.LinearLayoutManager;

import com.blankj.utilcode.util.ScreenUtils;
import com.blankj.utilcode.util.ToastUtils;
import com.chad.library.adapter.base.BaseQuickAdapter;
import com.github.tvbox.osc.api.ApiConfig;
import com.github.tvbox.osc.base.BaseVbFragment;
import com.github.tvbox.osc.bean.LiveChannelGroup;
import com.github.tvbox.osc.bean.LiveChannelItem;
import com.github.tvbox.osc.bean.LivePlayerManager;
import com.github.tvbox.osc.databinding.FragmentLiveBinding;
import com.github.tvbox.osc.ui.activity.LiveActivity;
import com.github.tvbox.osc.ui.adapter.LiveChannelGroupNewAdapter;
import com.github.tvbox.osc.ui.adapter.LiveChannelItemNewAdapter;
import com.github.tvbox.osc.ui.adapter.LiveSourceAdapter;
import com.github.tvbox.osc.ui.dialog.LivePasswordDialog;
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
 * 底部导航「直播」页：上方播放，下方三列（分类 / 频道 / 线路），点频道切台、点线路切源。
 */
public class LiveFragment extends BaseVbFragment<FragmentLiveBinding> {

    private final List<LiveChannelGroup> channelGroupList = new ArrayList<>();
    private final ArrayList<Integer> passwordConfirmedGroups = new ArrayList<>();

    private LiveChannelGroupNewAdapter groupAdapter;
    private LiveChannelItemNewAdapter channelAdapter;
    private LiveSourceAdapter sourceAdapter;
    private final LivePlayerManager playerManager = new LivePlayerManager();

    private int currentGroupIndex = -1;
    private int currentChannelIndex = -1;
    private LiveChannelItem currentChannelItem;

    private boolean viewReady = false;
    private boolean active = false;
    private boolean playing = false;
    private boolean loading = false;
    private String loadedKey = "";

    @Override
    protected void init() {
        int screenWidth = ScreenUtils.getScreenWidth();
        if (screenWidth > 0) {
            mBinding.videoContainer.getLayoutParams().height = screenWidth * 9 / 16;
        }

        groupAdapter = new LiveChannelGroupNewAdapter();
        mBinding.rvLiveGroup.setLayoutManager(new LinearLayoutManager(mContext));
        mBinding.rvLiveGroup.addItemDecoration(new LinearSpacingItemDecoration(4, false));
        mBinding.rvLiveGroup.setAdapter(groupAdapter);
        groupAdapter.setOnItemClickListener(new BaseQuickAdapter.OnItemClickListener() {
            @Override
            public void onItemClick(BaseQuickAdapter adapter, View view, int position) {
                FastClickCheckUtil.check(view);
                selectGroup(position, 0);
            }
        });

        channelAdapter = new LiveChannelItemNewAdapter();
        mBinding.rvLiveChannel.setLayoutManager(new LinearLayoutManager(mContext));
        mBinding.rvLiveChannel.setAdapter(channelAdapter);
        channelAdapter.setOnItemClickListener(new BaseQuickAdapter.OnItemClickListener() {
            @Override
            public void onItemClick(BaseQuickAdapter adapter, View view, int position) {
                FastClickCheckUtil.check(view);
                selectChannel(position);
            }
        });

        sourceAdapter = new LiveSourceAdapter();
        mBinding.rvLiveSource.setLayoutManager(new LinearLayoutManager(mContext));
        mBinding.rvLiveSource.setAdapter(sourceAdapter);
        sourceAdapter.setOnItemClickListener(new BaseQuickAdapter.OnItemClickListener() {
            @Override
            public void onItemClick(BaseQuickAdapter adapter, View view, int position) {
                FastClickCheckUtil.check(view);
                selectSource(position);
            }
        });

        mBinding.ivLiveFullscreen.setOnClickListener(v -> openFullScreen());

        playerManager.init(mBinding.vLiveVideo);
        viewReady = true;
        loadChannelGroups();
    }

    /**
     * 由 MainActivity 在页签切换时调用
     */
    public void onTabSelected(boolean selected) {
        active = selected;
        if (!viewReady) return;
        if (selected) {
            refreshIfNeeded();
            if (playing) {
                mBinding.vLiveVideo.resume();
            } else if (currentChannelItem != null) {
                play(currentChannelItem);
            } else {
                restoreLastChannel();
            }
        } else {
            if (playing) {
                mBinding.vLiveVideo.pause();
            }
        }
    }

    private void refreshIfNeeded() {
        if (loading) return;
        String key = buildKey(ApiConfig.get().getChannelGroupList());
        if (key.equals(loadedKey) && !channelGroupList.isEmpty()) return;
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
        channelGroupList.addAll(list);
        loadedKey = buildKey(channelGroupList);
        mBinding.llLiveTip.setVisibility(View.GONE);
        groupAdapter.setNewData(channelGroupList);
        groupAdapter.setSelectedGroupIndex(-1);
        restoreLastChannel();
    }

    /**
     * 优先恢复上次播放的频道，没有则用第一个无密码分组的第一个频道（只选中，不在后台出声）
     */
    private void restoreLastChannel() {
        String lastName = Hawk.get(HawkConfig.LIVE_CHANNEL, "");
        int groupIndex = -1;
        int channelIndex = -1;
        for (int i = 0; i < channelGroupList.size(); i++) {
            LiveChannelGroup group = channelGroupList.get(i);
            if (hasPassword(group)) continue;
            ArrayList<LiveChannelItem> channels = group.getLiveChannels();
            if (channels == null) continue;
            for (int j = 0; j < channels.size(); j++) {
                if (channels.get(j).getChannelName().equals(lastName)) {
                    groupIndex = i;
                    channelIndex = j;
                    break;
                }
            }
            if (groupIndex != -1) break;
        }
        if (groupIndex == -1) {
            groupIndex = firstNoPasswordGroup();
            channelIndex = 0;
        }
        selectGroup(groupIndex, channelIndex);
    }

    private void selectGroup(int groupIndex, int channelIndex) {
        if (groupIndex < 0 || groupIndex >= channelGroupList.size()) return;
        LiveChannelGroup group = channelGroupList.get(groupIndex);
        if (hasPassword(group) && !passwordConfirmedGroups.contains(groupIndex)) {
            showPasswordDialog(groupIndex, channelIndex);
            return;
        }
        currentGroupIndex = groupIndex;
        groupAdapter.setSelectedGroupIndex(groupIndex);

        ArrayList<LiveChannelItem> channels = group.getLiveChannels();
        channelAdapter.setSelectedChannelIndex(-1);
        channelAdapter.setNewData(channels == null ? new ArrayList<>() : new ArrayList<>(channels));
        currentChannelIndex = -1;
        mBinding.rvLiveChannel.scrollToPosition(0);

        if (channels == null || channels.isEmpty()) {
            sourceAdapter.setNewData(new ArrayList<>());
            sourceAdapter.setSelectedIndex(-1);
            currentChannelItem = null;
            playing = false;
            showTip("该分类下暂无频道");
            return;
        }
        selectChannel(channelIndex < channels.size() ? Math.max(channelIndex, 0) : 0);
    }

    private void selectChannel(int position) {
        List<LiveChannelItem> channels = channelAdapter.getData();
        if (position < 0 || position >= channels.size()) return;
        currentChannelIndex = position;
        channelAdapter.setSelectedChannelIndex(position);
        mBinding.rvLiveChannel.scrollToPosition(position);

        LiveChannelItem item = channels.get(position);
        item.setSourceIndex(0);
        updateSourceList(item);
        play(item);
    }

    private void selectSource(int position) {
        LiveChannelItem item = currentChannelItem;
        if (item == null) return;
        if (position < 0 || position >= item.getSourceNum()) return;
        if (position == item.getSourceIndex()) {
            sourceAdapter.setSelectedIndex(position);
            return;
        }
        item.setSourceIndex(position);
        sourceAdapter.setSelectedIndex(position);
        play(item);
    }

    private void updateSourceList(LiveChannelItem item) {
        ArrayList<String> names = item.getChannelSourceNames();
        if (names == null || names.isEmpty()) {
            sourceAdapter.setNewData(new ArrayList<>());
            sourceAdapter.setSelectedIndex(-1);
            return;
        }
        sourceAdapter.setNewData(LiveSourceAdapter.build(names));
        sourceAdapter.setSelectedIndex(item.getSourceIndex());
        mBinding.rvLiveSource.scrollToPosition(item.getSourceIndex());
    }

    private void play(LiveChannelItem item) {
        currentChannelItem = item;
        Hawk.put(HawkConfig.LIVE_CHANNEL, item.getChannelName());

        String title = item.getChannelNum() + " " + item.getChannelName();
        mBinding.tvLiveTitle.setText(title);
        if (item.getSourceNum() > 0) {
            mBinding.tvLiveSource.setText("线路 " + (item.getSourceIndex() + 1) + "/" + item.getSourceNum()
                    + " · " + item.getSourceName());
        } else {
            mBinding.tvLiveSource.setText("无可用线路");
        }

        if (!active) {
            playing = false;
            return;
        }
        mBinding.vLiveVideo.release();
        playerManager.getLiveChannelPlayer(mBinding.vLiveVideo, item.getChannelName());
        mBinding.vLiveVideo.setUrl(item.getUrl());
        mBinding.vLiveVideo.start();
        playing = true;
    }

    private void openFullScreen() {
        if (currentChannelItem != null) {
            Hawk.put(HawkConfig.LIVE_CHANNEL, currentChannelItem.getChannelName());
        }
        jumpActivity(LiveActivity.class);
    }

    private void showPasswordDialog(int groupIndex, int channelIndex) {
        LivePasswordDialog dialog = new LivePasswordDialog(mActivity);
        dialog.setOnListener(new LivePasswordDialog.OnListener() {
            @Override
            public void onChange(String password) {
                LiveChannelGroup group = channelGroupList.get(groupIndex);
                if (password.equals(group.getGroupPassword())) {
                    passwordConfirmedGroups.add(groupIndex);
                    selectGroup(groupIndex, channelIndex);
                } else {
                    ToastUtils.showShort("密码错误");
                }
            }

            @Override
            public void onCancel() {
            }
        });
        dialog.show();
    }

    private void showTip(String text) {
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

    @Override
    public void onResume() {
        super.onResume();
        if (viewReady && active && playing) {
            mBinding.vLiveVideo.resume();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (viewReady && playing) {
            mBinding.vLiveVideo.pause();
        }
    }

    @Override
    public void onDestroyView() {
        if (viewReady) {
            playing = false;
            mBinding.vLiveVideo.release();
        }
        viewReady = false;
        super.onDestroyView();
    }
}
