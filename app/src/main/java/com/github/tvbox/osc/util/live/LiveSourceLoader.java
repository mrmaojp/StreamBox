package com.github.tvbox.osc.util.live;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import com.github.tvbox.osc.api.ApiConfig;
import com.github.tvbox.osc.bean.LiveChannelGroup;
import com.github.tvbox.osc.util.HawkConfig;
import com.google.gson.JsonArray;
import com.lzy.okgo.OkGo;
import com.lzy.okgo.callback.AbsCallback;
import com.lzy.okgo.model.Response;
import com.orhanobut.hawk.Hawk;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * 直播源预加载器。
 * 老直播页 LiveActivity 直接信任 ApiConfig 里的频道列表：
 * 列表为空就 Toast 后 finish，拉取 txt 时也没有 onError，网络一抖就永远停在 loading。
 * 这里在进入直播页之前先把 txt 直播源拉下来、解析并塞进 ApiConfig，
 * 带重试和明确失败原因，进页面后就不会再出现「刷不出直播源」。
 */
public class LiveSourceLoader {

    private static final int MAX_RETRY = 2;
    private static final int RETRY_DELAY = 1200;

    public interface Callback {
        void onResult(boolean success, String message);
    }

    public static void load(Callback callback) {
        new Task(callback).start();
    }

    private static boolean isProxyGroup(String groupName) {
        return groupName != null && groupName.startsWith("http://127.0.0.1");
    }

    private static String decodeProxyUrl(String proxyUrl) {
        if (proxyUrl == null || proxyUrl.isEmpty()) return "";
        try {
            Uri parsedUrl = Uri.parse(proxyUrl);
            String ext = parsedUrl.getQueryParameter("ext");
            if (ext == null || ext.isEmpty()) return "";
            return new String(Base64.decode(ext, Base64.DEFAULT | Base64.URL_SAFE | Base64.NO_WRAP), "UTF-8");
        } catch (Throwable th) {
            return "";
        }
    }

    private static class Task {
        private final Callback callback;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private int retry = 0;
        private String liveUrl = "";
        private boolean finished = false;

        Task(Callback callback) {
            this.callback = callback;
        }

        void start() {
            handler.post(new Runnable() {
                @Override
                public void run() {
                    prepare();
                }
            });
        }

        private void finish(boolean success, String message) {
            if (finished) return;
            finished = true;
            if (callback != null) callback.onResult(success, message);
        }

        private void prepare() {
            List<LiveChannelGroup> groups = ApiConfig.get().getChannelGroupList();
            if (groups != null && !groups.isEmpty() && !isProxyGroup(groups.get(0).getGroupName())) {
                //已经是解析好的真实频道列表
                finish(true, null);
                return;
            }

            String hawkUrl = Hawk.get(HawkConfig.LIVE_URL, "");
            if (hawkUrl == null) hawkUrl = "";
            hawkUrl = hawkUrl.trim();
            if (hawkUrl.isEmpty() && groups != null && !groups.isEmpty()) {
                hawkUrl = decodeProxyUrl(groups.get(0).getGroupName());
            }
            if (hawkUrl.isEmpty()) {
                finish(false, "还没有配置直播源。请在「我的 - 设置 - 直播源」里填写 txt 直播源地址后重试。");
                return;
            }
            if (!hawkUrl.startsWith("http://") && !hawkUrl.startsWith("https://")) {
                hawkUrl = "http://" + hawkUrl;
            }
            liveUrl = hawkUrl;
            fetch();
        }

        private void fetch() {
            try {
                OkGo.<String>get(liveUrl).execute(new AbsCallback<String>() {

                    @Override
                    public String convertResponse(okhttp3.Response response) throws Throwable {
                        if (response.body() == null) return "";
                        return response.body().string();
                    }

                    @Override
                    public void onSuccess(Response<String> response) {
                        final String body = response.body();
                        handler.post(new Runnable() {
                            @Override
                            public void run() {
                                apply(body);
                            }
                        });
                    }

                    @Override
                    public void onError(Response<String> response) {
                        Throwable throwable = response.getException();
                        String reason = throwable == null ? "网络请求失败" : throwable.getClass().getSimpleName();
                        retryOrFail("直播源下载失败（" + reason + "）");
                    }
                });
            } catch (Throwable th) {
                retryOrFail("直播源地址无法访问（" + th.getClass().getSimpleName() + "）");
            }
        }

        private void apply(String body) {
            if (body == null || body.trim().isEmpty()) {
                retryOrFail("直播源内容为空");
                return;
            }
            try {
                LinkedHashMap<String, LinkedHashMap<String, ArrayList<String>>> linkedHashMap = new LinkedHashMap<>();
                TxtSubscribe.parse(linkedHashMap, body);
                JsonArray livesArray = TxtSubscribe.live2JsonArray(linkedHashMap);
                ApiConfig.get().loadLives(livesArray);
            } catch (Throwable th) {
                retryOrFail("直播源解析失败（" + th.getClass().getSimpleName() + "）");
                return;
            }
            List<LiveChannelGroup> groups = ApiConfig.get().getChannelGroupList();
            if (groups == null || groups.isEmpty()) {
                retryOrFail("直播源里没有解析到可用频道");
                return;
            }
            finish(true, null);
        }

        private void retryOrFail(final String message) {
            if (retry < MAX_RETRY) {
                retry++;
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        fetch();
                    }
                }, RETRY_DELAY);
                return;
            }
            finish(false, message + "，已重试 " + MAX_RETRY + " 次。请检查网络，或在「我的 - 设置 - 直播源」里更换可用的直播源。");
        }
    }
}
