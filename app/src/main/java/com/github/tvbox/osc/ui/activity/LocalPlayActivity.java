package com.github.tvbox.osc.ui.activity;

import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.view.View;

import androidx.annotation.NonNull;

import com.blankj.utilcode.util.GsonUtils;
import com.blankj.utilcode.util.SPUtils;
import com.blankj.utilcode.util.ToastUtils;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.base.BaseVbActivity;
import com.github.tvbox.osc.bean.ParseBean;
import com.github.tvbox.osc.bean.VideoInfo;
import com.github.tvbox.osc.bean.VodInfo;
import com.github.tvbox.osc.constant.CacheConst;
import com.github.tvbox.osc.databinding.ActivityLocalPlayBinding;
import com.github.tvbox.osc.event.RefreshEvent;
import com.github.tvbox.osc.player.MyVideoView;
import com.github.tvbox.osc.player.controller.LocalVideoController;
import com.github.tvbox.osc.receiver.BatteryReceiver;
import com.github.tvbox.osc.ui.dialog.AllLocalSeriesDialog;
import com.github.tvbox.osc.util.FastClickCheckUtil;
import com.github.tvbox.osc.util.HawkConfig;
import com.github.tvbox.osc.util.PlayerHelper;
import com.google.common.reflect.TypeToken;
import com.gyf.immersionbar.BarHide;
import com.gyf.immersionbar.ImmersionBar;
import com.lxj.xpopup.XPopup;
import com.lxj.xpopup.core.BasePopupView;
import com.lxj.xpopup.enums.PopupPosition;
import com.orhanobut.hawk.Hawk;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import xyz.doikki.videoplayer.player.ProgressManager;
import xyz.doikki.videoplayer.player.VideoView;

public class LocalPlayActivity extends BaseVbActivity<ActivityLocalPlayBinding> {


    private MyVideoView mVideoView;
    LocalVideoController mController;
    JSONObject mVodPlayerCfg;
    private List<VideoInfo> mVideoList = new ArrayList<>();
    private int mPosition;
    BatteryReceiver mBatteryReceiver = new BatteryReceiver();
    private BasePopupView mAllSeriesRightDialog;

    /** 进入这个页面时的屏幕方向，退出时用它把方向还原，避免返回后还停在横屏 */
    private int mOrientationOnEnter = Configuration.ORIENTATION_PORTRAIT;

    /** 播放卡住检测：已尝试切换播放内核的次数（0=原始内核，1=已切系统播放器） */
    private int mFallbackTry = 0;
    private int mNoProgressCount = 0;
    private long mLastSeenPosition = 0;
    private final Handler mStallHandler = new Handler();

    /** 起播后延迟重置一次播放状态的任务：保存引用，页面销毁时可取消，避免任务一直持有本页面 */
    private final Handler mInitResetHandler = new Handler();
    private final Runnable mInitResetTask = new Runnable() {
        @Override
        public void run() {
            if (mVideoView == null) return;
            //不知道为啥部分长视频(不确定是不是因为时长/大小)会卡在准备完成状态,所以延迟重置下状态
            if (mVideoView.getCurrentPlayState() == VideoView.STATE_PREPARED) {
                mVideoView.pause();
                mVideoView.resume();
            }
        }
    };

    /** 上次看到播放进度时的位置，用来判断「画面不动、进度也不动」的卡死 */
    private final Runnable mStallCheck = new Runnable() {
        @Override
        public void run() {
            if (mVideoView == null) return;
            int state = mVideoView.getCurrentPlayState();
            if (state == VideoView.STATE_PLAYBACK_COMPLETED || state == VideoView.STATE_PAUSED) {
                // 正常播完 / 用户自己暂停的，都不算卡住
                mNoProgressCount = 0;
                mStallHandler.postDelayed(this, 3000);
                return;
            }
            long position = mVideoView.getCurrentPosition();
            if (position > 0 && position > mLastSeenPosition) {        // 进度在往前走，正常
                mLastSeenPosition = position;
                mNoProgressCount = 0;
                mStallHandler.postDelayed(this, 3000);
                return;
            }
            mNoProgressCount++;
            if (mNoProgressCount >= 3) {                              // 约 9 秒进度一点没动
                onPlaybackStuck();
                return;
            }
            mStallHandler.postDelayed(this, 3000);
        }
    };

    private void startStallWatchdog() {
        mStallHandler.removeCallbacks(mStallCheck);
        mStallHandler.postDelayed(mStallCheck, 3000);
    }

    private void stopStallWatchdog() {
        mStallHandler.removeCallbacks(mStallCheck);
    }

    /** 拖动进度条后盯着跳转有没有落地：IJK 硬解在部分文件上寻址会长时间卡住，超时就自动重试 */
    private int mSeekRetry = 0;
    private long mSeekWaitStart = 0;
    private final Handler mSeekGuardHandler = new Handler();
    private final Runnable mSeekGuard = new Runnable() {
        @Override
        public void run() {
            if (mVideoView == null || mController == null) return;
            int target = mController.getSeekTarget();
            if (target < 0) {
                mSeekWaitStart = 0;
                mSeekRetry = 0;
                mSeekGuardHandler.postDelayed(this, 1000);
                return;
            }
            if (mSeekWaitStart == 0) mSeekWaitStart = SystemClock.elapsedRealtime();
            if (SystemClock.elapsedRealtime() - mSeekWaitStart < 5000) {
                mSeekGuardHandler.postDelayed(this, 800);
                return;
            }
            mSeekWaitStart = 0;
            onSeekStuck(target);
            mSeekGuardHandler.postDelayed(this, 1000);
        }
    };

    private void startSeekGuard() {
        mSeekGuardHandler.removeCallbacks(mSeekGuard);
        mSeekGuardHandler.postDelayed(mSeekGuard, 1000);
    }

    private void stopSeekGuard() {
        mSeekGuardHandler.removeCallbacks(mSeekGuard);
    }

    /** 跳转 5 秒还没落地：先重拉播放器再跳 → 再不行换 IJK 硬解码 → 再换软解码 → 最后明确提示，不让它一直转圈 */
    private void onSeekStuck(final int target) {
        mSeekRetry++;
        com.blankj.utilcode.util.LogUtils.d("seek stuck: retry=" + mSeekRetry + " target=" + target);
        if (mSeekRetry == 1) {
            // 跳转没落地，先把播放器重新拉起来再跳（重新 prepare 后寻址一般能过）
            mController.clearSeekTarget();
            mController.seekAfterReplay(target);
            mVideoView.replay(true);
        } else if (mSeekRetry == 2) {
            // 硬解码跳不动就换软解码
            ToastUtils.showShort("正在切换软解码重试跳转");
            mController.clearSeekTarget();
            restartWith(target, 1, "软解码");
        } else if (mSeekRetry == 3) {
            ToastUtils.showShort("正在切换系统播放器重试跳转");
            mController.clearSeekTarget();
            restartWith(target, 0, null);
        } else {
            ToastUtils.showShort("这个视频无法跳转，已从头播放");
            mSeekRetry = 0;
            mController.clearSeekTarget();
            restartWith(0, mDefaultPlayerType, null);
        }
    }

    /** 换内核/换解码方式重新拉起播放，并跳到目标位置 */
    private void restartWith(final int target, Integer playerType, String ijkCodec) {
        try {
            if (playerType != null) mVodPlayerCfg.put("pl", playerType);
            if (ijkCodec != null) mVodPlayerCfg.put("ijk", ijkCodec);
        } catch (Throwable ignored) {
        }
        mVideoView.release();
        mController.setPlayerConfig(mVodPlayerCfg);
        play(false);
        mController.seekAfterReplay(target);
    }

    /** 播放卡住/出错：先换系统播放器重试一次，还不行就明确提示播不了，不让页面一直转圈 */
    private void onPlaybackStuck() {
        if (mVideoView == null) return;
        // 有跳转还没落地时，交给跳转兜底去处理，别在这里把播放器从 0 重新拉起来
        if (mController != null && mController.getSeekTarget() >= 0) {
            mNoProgressCount = 0;
            startStallWatchdog();
            return;
        }
        stopStallWatchdog();
        mSeekRetry = 0;
        if (mFallbackTry == 0) {
            mFallbackTry = 1;
            mNoProgressCount = 0;
            mLastSeenPosition = 0;
            ToastUtils.showShort("当前解码方式播不出这个视频，正在切换系统播放器重试");
            try {
                mVodPlayerCfg.put("pl", 0); // 0 = 系统播放器
            } catch (Throwable ignored) {
            }
            mVideoView.release();
            mController.setPlayerConfig(mVodPlayerCfg);
            play(false);
            startStallWatchdog();
        } else {
            ToastUtils.showShort("这个视频文件无法播放");
        }
    }

    @Override
    protected void init() {
        mOrientationOnEnter = getResources().getConfiguration().orientation;
        // 用沉浸式隐藏状态栏/导航栏即可铺满屏幕；不再调用 startFullScreen()：
        // 它会把播放器容器搬到 DecorView 里，竖屏进入时容器尺寸不可控，容易出现黑屏/画面错位，
        // 也会让控制条上的全屏键变成「在全屏/普通之间来回切」而不是切换横竖屏。
        applyImmersive();
        registerReceiver(mBatteryReceiver,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        mVideoView = mBinding.player;
        Bundle bundle = getIntent().getExtras();
        String videoListJson =  bundle.getString("videoList");
        mVideoList = GsonUtils.fromJson(videoListJson, new TypeToken<List<VideoInfo>>(){}.getType());
        mPosition = bundle.getInt("position", 0);

        initController();
        initPlayerCfg();
        mVideoView.setVideoController(mController); //设置控制器
        play(false);

        mInitResetHandler.removeCallbacks(mInitResetTask);
        mInitResetHandler.postDelayed(mInitResetTask, 500);

        startStallWatchdog();
        startSeekGuard();
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void refresh(RefreshEvent event) {
        if (event.type == RefreshEvent.TYPE_BATTERY_CHANGE && mController.mMyBatteryView!=null){
            mController.mMyBatteryView.updateBattery((int) event.obj);
        }
    }


    /**
     * 跳转到上/下一集,需重新播放
     */
    private void play(boolean fromSkip) {
        VideoInfo videoInfo = mVideoList.get(mPosition);

        String path = videoInfo.getPath();

        if (fromSkip) { // 换成另一个视频文件播放，卡住检测的计数重新算，播放内核也恢复成用户设置的内核
            mFallbackTry = 0;
            mNoProgressCount = 0;
            mLastSeenPosition = 0;
            try {
                mVodPlayerCfg.put("pl", mDefaultPlayerType);
            } catch (Throwable ignored) {
            }
        }

        String uri = "";
        File file = new File(path);
        if(file.exists()){
            uri = Uri.parse("file://"+file.getAbsolutePath()).toString();
        }
        mController.setTitle(videoInfo.getDisplayName());
        mVideoView.setUrl(uri); //设置视频地址

        mVideoView.setProgressManager(new ProgressManager() {
            @Override
            public void saveProgress(String url, long progress) {// 就本地视频页面用sp,其余用Hawk
                //有点本地文件确实总时长,设置下总时长,为什么用path,因为电影列表要通过媒体文件的path获取缓存的时长/进度,存取报纸缓存的key一直
                SPUtils.getInstance(CacheConst.VIDEO_DURATION_SP).put(path, mVideoView.getDuration());
                SPUtils.getInstance(CacheConst.VIDEO_PROGRESS_SP).put(path, progress);
            }

            @Override
            public long getSavedProgress(String url) {
                // 本地视频一律从头播放：让播放器在准备阶段自己 seek 到上次进度，本地文件很容易卡在缓冲不动
                //（进度照常记录，视频列表里仍能看到上次看到的位置）
                return 0;
            }
        });

        PlayerHelper.updateCfg(mVideoView, mVodPlayerCfg);

        if (fromSkip){
            mVideoView.replay(true);
        }else {
            mVideoView.start(); //开始播放，不调用则不自动播放
        }
    }

    private void initController() {
        mController = new LocalVideoController(this);
        // 方向由播放器页自己控制（底部按钮切换横竖屏），关掉控制器的重力感应跟随
        mController.setEnableOrientation(false);
        mController.setListener(new LocalVideoController.VodControlListener() {

            @Override
            public void chooseSeries() {
                showAllSeriesDialog();
            }

            @Override
            public void playNext(boolean rmProgress) {
//                String preProgressKey = progressKey;
//                LocalPlayActivity.this.playNext(rmProgress);
                if (mPosition == mVideoList.size() - 1){
                    // rmProgress 为 true 表示是播完自动触发的，这时只停在播完状态，不弹提示打扰
                    if (!rmProgress) {
                        ToastUtils.showShort("当前已经是最后一集了");
                    }
                } else {
                    mPosition++;
                    play(true);
                }
            }

            @Override
            public void playPre() {
                //playPrevious();
                if (mPosition == 0){
                    ToastUtils.showShort("当前已经是第一集了");
                }else {
                    mPosition--;
                    play(true);
                }
            }

            @Override
            public void changeParse(ParseBean pb) {

            }

            @Override
            public void updatePlayerCfg() {

            }

            @Override
            public void replay(boolean replay) {

            }

            @Override
            public void errReplay() {
                // 播放器报错时也走同一套兜底（换系统播放器重试 → 明确提示播不了）
                onPlaybackStuck();
            }

            @Override
            public void selectSubtitle() {

            }

            @Override
            public void selectAudioTrack() {

            }

            @Override
            public void prepared() {

            }

            @Override
            public void toggleFullScreen() {
                finish();
            }

            @Override
            public void exit() {
                finish();
            }
        });

        // 底部的「全屏」键改成真正的横竖屏切换（原来只是在全屏/普通之间来回切）
        View fullscreenBtn = mController.findViewById(R.id.iv_fullscreen);
        if (fullscreenBtn != null) {
            fullscreenBtn.setOnClickListener(v -> {
                FastClickCheckUtil.check(v);
                boolean toLandscape = getResources().getConfiguration().orientation
                        != Configuration.ORIENTATION_LANDSCAPE;
                mController.setLandscapePortrait();
                ToastUtils.showShort(toLandscape ? "横屏播放" : "竖屏播放");
            });
        }

    }

    /** 记下用户设置的播放内核类型，切换视频文件时用它恢复（卡住兜底时会被临时改成系统播放器） */
    private int mDefaultPlayerType = 1;

    void initPlayerCfg() {
        mVodPlayerCfg = new JSONObject();
        try {
            if (!mVodPlayerCfg.has("pl")) {
                mVodPlayerCfg.put("pl", Hawk.get(HawkConfig.PLAY_TYPE, 1));
            }
            if (!mVodPlayerCfg.has("pr")) {
                mVodPlayerCfg.put("pr", Hawk.get(HawkConfig.PLAY_RENDER, 0));
            }
            if (!mVodPlayerCfg.has("ijk")) {
                mVodPlayerCfg.put("ijk", Hawk.get(HawkConfig.IJK_CODEC, "硬解码"));
            }
            if (!mVodPlayerCfg.has("sc")) {
                mVodPlayerCfg.put("sc", Hawk.get(HawkConfig.PLAY_SCALE, 0));
            }
            if (!mVodPlayerCfg.has("sp")) {
                mVodPlayerCfg.put("sp", 1.0f);
            }
            if (!mVodPlayerCfg.has("st")) {
                mVodPlayerCfg.put("st", 0);
            }
            if (!mVodPlayerCfg.has("et")) {
                mVodPlayerCfg.put("et", 0);
            }
        } catch (Throwable th) {

        }
        try {
            mDefaultPlayerType = mVodPlayerCfg.getInt("pl");
        } catch (Throwable ignored) {
            mDefaultPlayerType = 1;
        }
        // 本地视频固定用 IJK：实测系统播放器/EXO 在本地文件上拖动进度条会卡死在缓冲，
        // IJK 跳转正常（解码方式沿用用户设置，硬解跳不动时兜底会自动换软解）
        try {
            mVodPlayerCfg.put("pl", 1);
            mDefaultPlayerType = 1;
        } catch (Throwable ignored) {
        }
        mController.setPlayerConfig(mVodPlayerCfg);
    }

    @Override
    protected void onPause() {
        super.onPause();
        mVideoView.pause();
    }

    @Override
    public void onConfigurationChanged(@NonNull android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // 横竖屏切换后重新铺满屏幕，并同步「横屏 / 竖屏」按钮的文案
        applyImmersive();
        if (mController != null) {
            mController.initLandscapePortraitBtnInfo();
        }
    }

    /** 隐藏状态栏与导航栏，让画面铺满（替代原来把播放器搬进 DecorView 的全屏方式） */
    private void applyImmersive() {
        ImmersionBar.with(this)
                .statusBarColor(R.color.black)
                .navigationBarColor(R.color.black)
                .hideBar(BarHide.FLAG_HIDE_BAR)
                .init();
    }

    @Override
    protected void onResume() {
        super.onResume();
        mVideoView.resume();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopStallWatchdog();
        stopSeekGuard();
        mInitResetHandler.removeCallbacksAndMessages(null);
        mStallHandler.removeCallbacksAndMessages(null);
        mSeekGuardHandler.removeCallbacksAndMessages(null);
        unregisterReceiver(mBatteryReceiver);
        if (mVideoView != null) {
            mVideoView.release();
            mVideoView = null;
        }
    }


    @Override
    public void onBackPressed() {
        if (!mVideoView.onBackPressed()) {
            super.onBackPressed();
        }
    }

    @Override
    public void finish() {
        // 进来时是竖屏、后来被切成了横屏，退出时把方向还原，否则返回首页/列表页会一直停在横屏
        restoreOrientationOnExit();
        super.finish();
        EventBus.getDefault().post(new RefreshEvent(RefreshEvent.TYPE_REFRESH, ""));
    }

    /** 退出时还原屏幕方向：本来竖屏进来的、被切成了横屏，就切回竖屏，避免返回后还停在横屏 */
    private void restoreOrientationOnExit() {
        if (mOrientationOnEnter == Configuration.ORIENTATION_LANDSCAPE) return;
        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        }
    }

    public void showAllSeriesDialog(){
        mAllSeriesRightDialog = new XPopup.Builder(this)
                .isViewMode(true)//隐藏导航栏(手势条)在dialog模式下会闪一下,改为view模式,但需处理onBackPress的隐藏,下方同理
                .hasNavigationBar(false)
                .popupHeight(com.blankj.utilcode.util.ScreenUtils.getScreenHeight())
                .popupPosition(PopupPosition.Right)
                .asCustom(new AllLocalSeriesDialog(this, convertLocalVideo(), (position, text) -> {
                    mPosition = position;
                    play(true);
                }));
        mAllSeriesRightDialog.show();
    }

    private List<VodInfo.VodSeries> convertLocalVideo(){
        List<VodInfo.VodSeries> seriesList = new ArrayList<>();
        for (VideoInfo local : mVideoList) {
            VodInfo.VodSeries vodSeries = new VodInfo.VodSeries(local.getDisplayName(), local.getPath());
            vodSeries.selected = (Objects.equals(mVideoList.get(mPosition).getPath(), vodSeries.url));
            seriesList.add(vodSeries);
        }
        return seriesList;
    }
}