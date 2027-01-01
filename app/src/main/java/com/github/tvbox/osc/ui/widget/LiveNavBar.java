package com.github.tvbox.osc.ui.widget;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.util.AttributeSet;
import android.view.MenuItem;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.ui.activity.MainActivity;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/**
 * 直播页底部的导航栏：直播页是独立的播放页，这里重复一份「首页 / 直播 / 我的」入口，
 * 保证进入直播后底部入口仍然在。点首页或我的时先记下目标页签，再关闭直播页，
 * 回到主界面后由 MainActivity 自动切到对应页签（切换动画关掉，避免底部栏闪一下）。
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
        // 沉浸式页面里系统导航条/手势条可能压在底部，这里按系统栏 inset 让出空间，保证三个入口始终完整露出
        ViewCompat.setOnApplyWindowInsetsListener(this, new androidx.core.view.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsetsCompat onApplyWindowInsets(View v, WindowInsetsCompat insets) {
                int bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
                if (v.getPaddingBottom() != bottom) {
                    v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), bottom);
                }
                return insets;
            }
        });
        if (getMenu() != null) {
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
                activity.overridePendingTransition(0, 0);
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
