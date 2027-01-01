package com.github.tvbox.osc.util.live;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import com.github.tvbox.osc.api.ApiConfig;
import com.github.tvbox.osc.bean.LiveChannelGroup;
import com.github.tvbox.osc.util.HawkConfig;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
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
 * 这里在进入直播页之前先把直播源准备好：
 * 1) 有本地缓存（同一地址、24 小时内）先用缓存秒开，再在后台静默更新缓存；
 * 2) 没有缓存就拉网络，带重试和明确的失败原因。
 */
public class LiveSourceLoader {

    private static final int MAX_RETRY = 2;
    private static final int RETRY_DELAY = 1200;
    private static final long CACHE_TTL = 24 * 60 * 60 * 1000L;

    private static final String CACHE_URL = "live_source_cache_url";
    private static final String CACHE_JSON = "live_source_cache_json";
    private static final String CACHE_TIME = "live_source_cache_time";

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

    private static void saveCache(String url, String json) {
        try {
            if (url == null || url.isEmpty() || json == null || json.isEmpty()) return;
            Hawk.put(CACHE_URL, url);
            Hawk.put(CACHE_JSON, json);
            Hawk.put(CACHE_TIME, System.currentTimeMillis());
        } catch (Throwable ignored) {
        }
    }

    private static String getCacheJson(String url) {
        try {
            String cacheUrl = Hawk.get(CACHE_URL, "");
            String json = Hawk.get(CACHE_JSON, "");
            Long time = Hawk.get(CACHE_TIME, 0L);
            if (url == null || !url.equals(cacheUrl) || json == null || json.isEmpty()) return "";
            if (time == null || System.currentTimeMillis() - time > CACHE_TTL) return "";
            return json;
        } catch (Throwable th) {
            return "";
        }
    }

    private static JsonArray parseTxt(String body) {
        LinkedHashMap<String, LinkedHashMap<String, ArrayList<String>>> linkedHashMap = new LinkedHashMap<>();
        TxtSubscribe.parse(linkedHashMap, body);
        return TxtSubscribe.live2JsonArray(linkedHashMap);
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

            //先用缓存秒开，再去后台更新，下次进来就是最新的
            String cacheJson = getCacheJson(liveUrl);
            if (!cacheJson.isEmpty() && applyJson(cacheJson)) {
                finish(true, null);
                refreshCacheAsync();
                return;
            }
            fetch();
        }

        private boolean applyJson(String json) {
            try {
                JsonArray livesArray = new JsonParser().parse(json).getAsJsonArray();
                ApiConfig.get().loadLives(livesArray);
                List<LiveChannelGroup> groups = ApiConfig.get().getChannelGroupList();
                return groups != null && !groups.isEmpty();
            } catch (Throwable th) {
                return false;
            }
        }

        private void refreshCacheAsync() {
            OkGo.<String>get(liveUrl).execute(new AbsCallback<String>() {

                @Override
                public String convertResponse(okhttp3.Response response) throws Throwable {
                    if (response.body() == null) return "";
                    return response.body().string();
                }

                @Override
                public void onSuccess(Response<String> response) {
                    final String body = response.body();
                    if (body == null || body.trim().isEmpty()) return;
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                JsonArray livesArray = parseTxt(body);
                                if (livesArray != null && livesArray.size() > 0) {
                                    saveCache(liveUrl, livesArray.toString());
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    }).start();
                }
            });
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
            JsonArray livesArray;
            try {
                livesArray = parseTxt(body);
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
            if (livesArray != null && livesArray.size() > 0) {
                saveCache(liveUrl, livesArray.toString());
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
