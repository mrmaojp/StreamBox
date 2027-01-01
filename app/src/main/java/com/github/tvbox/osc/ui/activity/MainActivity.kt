package com.github.tvbox.osc.ui.activity

import android.content.Intent
import android.os.Process
import android.view.MenuItem
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentPagerAdapter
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
    private var liveLoadingDialog: AlertDialog? = null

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

        mBinding.bottomNav.setOnNavigationItemSelectedListener { menuItem: MenuItem ->
            when (menuItem.order) {
                1 -> { // 直播页是独立的播放页（带频道列表、EPG、投屏、设置），点页签直接进，底部导航在直播页里同样保留
                    openLive()
                    false
                }
                else -> {
                    mBinding.vp.setCurrentItem(if (menuItem.order == 0) 0 else 1, false)
                    true
                }
            }
        }
        mBinding.vp.addOnPageChangeListener(object : SimpleOnPageChangeListener() {
            override fun onPageSelected(position: Int) {
                mBinding.bottomNav.menu.getItem(if (position == 0) 0 else 2).setChecked(true)
            }
        })
    }

    override fun onResume() {
        super.onResume()
        // 直播页底部导航点了「首页 / 我的」后会先把目标页签记在这里，回到主界面再切过去
        val tab = pendingNavTab
        if (tab >= 0) {
            pendingNavTab = -1
            mBinding.vp.currentItem = if (tab == 0) 0 else 1
            mBinding.bottomNav.menu.getItem(tab).setChecked(true)
        }
    }

    /**
     * 进直播页之前先把直播源准备好。
     * 老直播页拿到空的频道列表会直接 finish()，拉 txt 时又没有失败兜底，
     * 所以这里统一先预加载 + 重试，失败给出可重试的提示。
     */
    private fun openLive() {
        if (loadingLive) return
        loadingLive = true
        liveLoadingDialog = AlertDialog.Builder(this)
            .setTitle("正在加载直播源")
            .setMessage("请稍候…")
            .setCancelable(false)
            .show()
        LiveSourceLoader.load(object : LiveSourceLoader.Callback {
            override fun onResult(success: Boolean, message: String?) {
                loadingLive = false
                liveLoadingDialog?.dismiss()
                liveLoadingDialog = null
                if (isFinishing || isDestroyed) return
                if (success) {
                    startActivity(Intent(this@MainActivity, LiveActivity::class.java))
                } else {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("直播源加载失败")
                        .setMessage(message ?: "请检查网络后重试")
                        .setPositiveButton("重试") { _, _ -> openLive() }
                        .setNegativeButton("取消", null)
                        .show()
                }
            }
        })
    }

    override fun onBackPressed() {
        if (mBinding.vp.currentItem != 0) {
            mBinding.vp.currentItem = 0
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
    }
}
