package com.github.tvbox.osc.ui.widget;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.util.AttributeSet;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.ui.activity.MainActivity;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/**
 * 直播页底部的导航栏：直播页是独立的播放页，这里重复一份「首页 / 直播 / 我的」入口，
 * 保证进入直播后底部入口仍然在。点首页或我的时先记下目标页签，再关闭直播页，
 * 回到主界面后 by MainActivity 自动切到对应页签。
 *
 * 为了让进出直播页时这条底栏看起来完全不动，这里的选中态与主界面保持一致：
 * 继续选中进入直播前所在的页签，直播项始终不进入选中态（否则点下去的瞬间图标会变大变蓝）。
 */
public class LiveNavBar extends BottomNavigationView {

    public LiveNavBar(@NonNull Context context) {
        this(context, null);
    }

    public LiveNavBar(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public LiveNavBar(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        initNav();
    }

    private void initNav() {
        // 不做任何额外的 inset 处理，高度与间距和主界面 activity_main.xml 里的 bottom_nav 完全一致，
        // 避免进出直播页时底部三个入口出现位移（跳动）的观感
        if (getMenu() != null) {
            MenuItem live = getMenu().findItem(R.id.navigation_live);
            if (live != null) {
                live.setCheckable(false);
            }
            // 先设选中态，再挂监听，避免初始化时触发一次跳转
            setSelectedItemId(MainActivity.getCurrentTab() == 2
                    ? R.id.navigation_dashboard
                    : R.id.navigation_home);
        }
        setOnNavigationItemSelectedListener(new OnNavigationItemSelectedListener() {
            @Override
            public boolean onNavigationItemSelected(@NonNull MenuItem item) {
                int order = item.getOrder();
                if (order == 1) { // 已经在直播页
                    return true;
                }
                Activity activity = findActivity();
                if (activity == null) {
                    return false;
                }
                MainActivity.setPendingNavTab(order == 0 ? 0 : 2);
                activity.finish();
                return true;
            }
        });
    }

    private Activity findActivity() {
        Context context = getContext();
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }
}
