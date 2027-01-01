package com.github.tvbox.osc.ui.widget;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.ui.activity.MainActivity;

/**
 * 应用底部导航（首页 / 直播 / 我的）：
 * 不用 Material 的 BottomNavigationView，因为它会给“选中项”套上一套字号/图标变化，
 * 点直播进入播放页时那个“变大”的观感就是它造成的。
 * 这里三个入口的图标尺寸、字号、位置完全固定，选中与否只改变颜色，不会有任何缩放或位移。
 */
public class AppBottomNav extends LinearLayout {

    public interface OnTabSelectedListener {
        void onTabSelected(int order);
    }

    private static final int TAB_COUNT = 3;
    private static final int[] TAB_ORDERS = {0, 1, 2};
    private static final String[] TAB_TITLES = {"首页", "直播", "我的"};
    private static final int[] TAB_ICONS = {
            R.drawable.ic_nav_home, R.drawable.ic_nav_live, R.drawable.ic_nav_my
    };

    private final ImageView[] iconViews = new ImageView[TAB_COUNT];
    private final TextView[] labelViews = new TextView[TAB_COUNT];
    private final int colorSelected;
    private final int colorNormal;
    private int selectedOrder = 0;
    private boolean livePageMode;
    private OnTabSelectedListener tabSelectedListener;

    public AppBottomNav(@NonNull Context context) {
        this(context, null);
    }

    public AppBottomNav(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public AppBottomNav(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        colorSelected = ContextCompat.getColor(context, R.color.colorPrimary);
        colorNormal = ContextCompat.getColor(context, R.color.gray_darker);
        Activity host = findHostActivity(context);
        livePageMode = host != null && "LiveActivity".equals(host.getClass().getSimpleName());
        initViews();
    }

    private void initViews() {
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < TAB_COUNT; i++) {
            final int order = TAB_ORDERS[i];
            LinearLayout cell = new LinearLayout(getContext());
            LayoutParams cellParams = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
            cell.setLayoutParams(cellParams);
            cell.setOrientation(VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setClickable(true);
            cell.setFocusable(true);
            cell.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    onTabClicked(order);
                }
            });

            ImageView icon = new ImageView(getContext());
            icon.setLayoutParams(new LayoutParams(dp(24), dp(24)));
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setImageResource(TAB_ICONS[i]);
            cell.addView(icon);

            TextView label = new TextView(getContext());
            LayoutParams labelParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            labelParams.topMargin = dp(2);
            label.setLayoutParams(labelParams);
            label.setText(TAB_TITLES[i]);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            label.setIncludeFontPadding(false);
            label.setSingleLine(true);
            cell.addView(label);

            iconViews[i] = icon;
            labelViews[i] = label;
            addView(cell);
        }
        refreshTint();
    }

    private void onTabClicked(int order) {
        if (tabSelectedListener != null) {
            tabSelectedListener.onTabSelected(order);
            return;
        }
        if (!livePageMode) return;
        // 直播页里点首页/我的：记下目标页签后关闭直播页，主界面恢复时自动切过去
        if (order == 1) return;
        MainActivity.setPendingNavTab(order);
        Activity activity = findHostActivity(getContext());
        if (activity != null) {
            activity.finish();
        }
    }

    public void setOnTabSelectedListener(OnTabSelectedListener listener) {
        this.tabSelectedListener = listener;
    }

    /**
     * 选中某个入口，只改颜色；直播页固定选中直播。
     */
    public void selectTab(int order) {
        if (selectedOrder == order) return;
        selectedOrder = order;
        refreshTint();
    }

    private void refreshTint() {
        for (int i = 0; i < TAB_COUNT; i++) {
            boolean selected = livePageMode ? TAB_ORDERS[i] == 1 : TAB_ORDERS[i] == selectedOrder;
            int color = selected ? colorSelected : colorNormal;
            iconViews[i].setColorFilter(color);
            labelViews[i].setTextColor(color);
        }
    }

    private int dp(float value) {
        return (int) (getResources().getDisplayMetrics().density * value + 0.5f);
    }

    private Activity findHostActivity(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }
}
