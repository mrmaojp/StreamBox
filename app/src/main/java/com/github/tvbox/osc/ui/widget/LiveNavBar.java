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
 * 底栏统一用 labelVisibilityMode=labeled：三个入口的字号、图标位置始终一致，
 * 选中只是变色，不会出现"变大"的观感。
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
            // 先设选中态，再挂监听，避免初始化时触发一次跳转
            setSelectedItemId(R.id.navigation_live);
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
