package com.github.tvbox.osc.util.live;

import com.orhanobut.hawk.Hawk;

import java.util.ArrayList;

/**
 * 直播频道收藏的本地存储。
 * 以频道名为唯一标识（与原版 TVBox / FongMi 的收藏逻辑一致：频道名即频道身份），
 * 存放在 Hawk 里，卸载前一直有效，与订阅源无关（换源后同名频道仍然是收藏状态）。
 */
public class LiveFavoriteStore {

    private static final String KEY = "LIVE_FAVORITE_CHANNELS";

    /** 收藏伪分组的显示名称 */
    public static final String FAVORITE_GROUP_NAME = "收藏频道";

    /** 收藏分组的操作提示文案 */
    public static final String FAVORITE_HINT = "长按频道收藏";

    public static ArrayList<String> getAll() {
        ArrayList<String> list = Hawk.get(KEY, null);
        if (list == null) {
            list = new ArrayList<>();
        }
        return list;
    }

    public static boolean isFavorite(String channelName) {
        if (channelName == null || channelName.length() == 0) return false;
        return getAll().contains(channelName);
    }

    /**
     * @return true 表示本次是"加入收藏"，false 表示"取消收藏"
     */
    public static boolean toggle(String channelName) {
        if (channelName == null || channelName.length() == 0) return false;
        ArrayList<String> list = getAll();
        if (list.contains(channelName)) {
            list.remove(channelName);
            Hawk.put(KEY, list);
            return false;
        }
        list.add(channelName);
        Hawk.put(KEY, list);
        return true;
    }

    public static int count() {
        return getAll().size();
    }
}
