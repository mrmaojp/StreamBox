package com.github.tvbox.osc.ui.activity

import android.content.Intent
import android.os.Process
import android.view.View
import android.view.animation.PathInterpolator
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentPagerAdapter
import androidx.viewpager.widget.ViewPager
import androidx.viewpager.widget.ViewPager.SimpleOnPageChangeListener
import com.blankj.utilcode.util.ActivityUtils
import com.blankj.utilcode.util.ToastUtils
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

        // 底栏三个入口：0 首页，1 直播（直接进独立播放页，不占页签），2 我的
        mBinding.bottomNav.setOnTabSelectedListener { order ->
            when (order) {
                1 -> openLive()
                else -> switchTab(order, true)
            }
        }
        mBinding.vp.addOnPageChangeListener(object : SimpleOnPageChangeListener() {
            override fun onPageSelected(position: Int) {
                currentTab = if (position == 0) 0 else 2
                mBinding.bottomNav.selectTab(currentTab)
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
            switchTab(tab, true)
        }
    }

    /**
     * 切换页签：先切底栏高亮，再切内容页，最后给内容页做「流光淡入」。
     * 动画只作用于 ViewPager 里的页面，底栏完全不参与，避免底栏整体滑动/图标放大。
     */
    private fun switchTab(order: Int, animate: Boolean) {
        hideLiveEmpty()
        val index = if (order == 0) 0 else 1
        val previous = mBinding.vp.currentItem
        currentTab = order
        mBinding.bottomNav.selectTab(order)
        mBinding.vp.setCurrentItem(index, false)
        if (animate && previous != index) animatePageIn()
    }

    private fun animatePageIn(attempt: Int = 0) {
        mBinding.vp.post {
            if (isFinishing || isDestroyed) return@post
            val vp = mBinding.vp
            val density = resources.displayMetrics.density
            var target: View? = null
            for (i in 0 until vp.childCount) {
                val child = vp.getChildAt(i) ?: continue
                val lp = child.layoutParams
                if (lp !is ViewPager.LayoutParams) continue
                child.animate().cancel()
                if (lp.position == vp.currentItem) {
                    target = child
                } else {
                    // 复用的页面先把动画残留状态复位
                    child.alpha = 1f
                    child.translationY = 0f
                    child.scaleX = 1f
                    child.scaleY = 1f
                }
            }
            val page = target
            if (page == null) {
                // 页面可能还没 attach，稍后再来一次
                if (attempt < 3) vp.postDelayed({ animatePageIn(attempt + 1) }, 32L)
                return@post
            }
            page.alpha = 0f
            page.translationY = 16f * density
            page.scaleX = 0.985f
            page.scaleY = 0.985f
            page.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(280L)
                .setInterpolator(PathInterpolator(0.22f, 0.85f, 0.2f, 1f))
                .start()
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
                    overridePendingTransition(R.anim.fade_in, R.anim.no_anim)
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
            // 直播源加载中/加载失败的空布局也属于「直播」入口，按返回直接走退出逻辑
            confirmExit()
            return
        }
        if (mBinding.vp.currentItem != 0) {
            // 在「我的」等页签按返回直接走退出逻辑，不再先退回首页多按一次
            confirmExit()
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
