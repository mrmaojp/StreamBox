package com.github.tvbox.osc.ui.activity

import android.content.Intent
import android.os.Process
import android.view.MenuItem
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentPagerAdapter
import androidx.viewpager.widget.ViewPager.SimpleOnPageChangeListener
import com.blankj.utilcode.util.ActivityUtils
import com.blankj.utilcode.util.ToastUtils
import com.github.tvbox.osc.R
import com.github.tvbox.osc.base.BaseVbActivity
import com.github.tvbox.osc.constant.IntentKey
import com.github.tvbox.osc.databinding.ActivityMainBinding
import com.github.tvbox.osc.ui.fragment.GridFragment
import com.github.tvbox.osc.ui.fragment.HomeFragment
import com.github.tvbox.osc.ui.fragment.MyFragment
import com.github.tvbox.osc.util.live.LiveSourceLoader
import kotlin.system.exitProcess

class MainActivity : BaseVbActivity<ActivityMainBinding>() {

    var fragments = listOf(HomeFragment(), MyFragment())
    var useCacheConfig = false
    private var exitTime = 0L
    private var loadingLive = false

    override fun init() {

        useCacheConfig = intent.extras?.getBoolean(IntentKey.CACHE_CONFIG_CHANGED, false) ?: false

        mBinding.vp.adapter = object : FragmentPagerAdapter(supportFragmentManager) {
            override fun getItem(position: Int): Fragment {
                return fragments[position]
            }

            override fun getCount(): Int {
                return fragments.size
            }
        }

        // 直播不是 ViewPager 里的页签（点它直接进独立播放页），
        // 所以不让它在底栏进入选中态，否则点下去的瞬间图标会变大变蓝
        mBinding.bottomNav.menu.findItem(R.id.navigation_live)?.isCheckable = false

        mBinding.bottomNav.setOnNavigationItemSelectedListener { menuItem: MenuItem ->
            when (menuItem.order) {
                1 -> { // 直播页是独立的播放页（带频道列表、EPG、投屏、设置），点页签直接进，底部导航在直播页里同样保留
                    openLive()
                    // 恢复当前页签的选中态，直播项保持不选中
                    mBinding.bottomNav.menu.getItem(if (currentTab == 0) 0 else 2).isChecked = true
                    false
                }
                else -> {
                    hideLiveEmpty()
                    currentTab = menuItem.order
                    mBinding.vp.setCurrentItem(if (menuItem.order == 0) 0 else 1, false)
                    true
                }
            }
        }
        mBinding.vp.addOnPageChangeListener(object : SimpleOnPageChangeListener() {
            override fun onPageSelected(position: Int) {
                currentTab = if (position == 0) 0 else 2
                mBinding.bottomNav.menu.getItem(if (position == 0) 0 else 2).setChecked(true)
            }
        })
        mBinding.btnLiveRefresh.setOnClickListener { openLive() }
    }

    override fun onResume() {
        super.onResume()
        // 直播页底部导航点了「首页 / 我的」后会先把目标页签记在这里，回到主界面再切过去
        val tab = pendingNavTab
        if (tab >= 0) {
            pendingNavTab = -1
            hideLiveEmpty()
            mBinding.vp.setCurrentItem(if (tab == 0) 0 else 1, false)
            currentTab = tab
            mBinding.bottomNav.menu.getItem(tab).setChecked(true)
        }
    }

    /**
     * 进直播页之前先把直播源准备好：
     * 拉不到时不弹窗、不卡住，直接在当前页显示直播的空布局（带刷新入口），
     * 拉到之后无缝进入直播播放页（关掉切换动画，避免底部导航闪一下）。
     */
    private fun openLive() {
        if (loadingLive) return
        loadingLive = true
        showLiveLoading()
        LiveSourceLoader.load(object : LiveSourceLoader.Callback {
            override fun onResult(success: Boolean, message: String?) {
                loadingLive = false
                if (isFinishing || isDestroyed) return
                if (success) {
                    hideLiveEmpty()
                    startActivity(Intent(this@MainActivity, LiveActivity::class.java))
                    overridePendingTransition(0, 0)
                } else {
                    showLiveEmpty(message ?: "暂时没有可用的直播源")
                }
            }
        })
    }

    private fun showLiveLoading() {
        mBinding.vp.visibility = View.GONE
        mBinding.liveEmptyView.visibility = View.VISIBLE
        mBinding.pbLiveLoading.visibility = View.VISIBLE
        mBinding.tvLiveEmptyTitle.text = "正在加载直播源…"
        mBinding.tvLiveEmptyMsg.text = "首次进入需要先拉取直播源，请稍候"
        mBinding.btnLiveRefresh.visibility = View.GONE
    }

    private fun showLiveEmpty(reason: String) {
        mBinding.vp.visibility = View.GONE
        mBinding.liveEmptyView.visibility = View.VISIBLE
        mBinding.pbLiveLoading.visibility = View.GONE
        mBinding.tvLiveEmptyTitle.text = "暂无可用直播源"
        mBinding.tvLiveEmptyMsg.text = reason
        mBinding.btnLiveRefresh.visibility = View.VISIBLE
    }

    private fun hideLiveEmpty() {
        if (mBinding.liveEmptyView.visibility != View.VISIBLE) return
        mBinding.liveEmptyView.visibility = View.GONE
        mBinding.pbLiveLoading.visibility = View.GONE
        mBinding.vp.visibility = View.VISIBLE
    }

    override fun onBackPressed() {
        if (mBinding.liveEmptyView.visibility == View.VISIBLE) {
            hideLiveEmpty()
            mBinding.vp.setCurrentItem(0, false)
            currentTab = 0
            mBinding.bottomNav.menu.getItem(0).isChecked = true
            return
        }
        if (mBinding.vp.currentItem != 0) {
            mBinding.vp.setCurrentItem(0, false)
            currentTab = 0
            mBinding.bottomNav.menu.getItem(0).isChecked = true
            return
        }
        val homeFragment = fragments[0] as HomeFragment
        if (!homeFragment.isAdded) { // 资源不足销毁重建时未挂载到activity时getChildFragmentManager会崩溃
            confirmExit()
            return
        }
        val childFragments = homeFragment.allFragments
        if (childFragments.isEmpty()) { //加载中(没有tab)
            confirmExit()
            return
        }
        val fragment: Fragment = childFragments[homeFragment.tabIndex]
        if (fragment is GridFragment) { // 首页数据源动态加载的tab
            if (!fragment.restoreView()) { // 有回退的view,先回退(AList等文件夹列表),没有可回退的,返到主页tab
                if (!homeFragment.scrollToFirstTab()) {
                    confirmExit()
                }
            }
        } else {
            confirmExit()
        }
    }

    private fun confirmExit() {
        if (System.currentTimeMillis() - exitTime > 2000) {
            ToastUtils.showShort("再按一次退出程序")
            exitTime = System.currentTimeMillis()
        } else {
            ActivityUtils.finishAllActivities(true)
            Process.killProcess(Process.myPid())
            exitProcess(0)
        }
    }

    companion object {
        // -1 表示没有待切换的页签；0 首页，2 我的
        @JvmStatic
        var pendingNavTab = -1

        // 当前选中的页签 order（0 首页，2 我的）；直播不是页签，不进选中态
        @JvmStatic
        var currentTab = 0
    }
}
