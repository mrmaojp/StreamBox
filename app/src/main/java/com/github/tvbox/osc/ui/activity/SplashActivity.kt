package com.github.tvbox.osc.ui.activity

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Intent
import android.view.animation.LinearInterpolator
import com.github.tvbox.osc.R
import com.github.tvbox.osc.base.App
import com.github.tvbox.osc.base.BaseVbActivity
import com.github.tvbox.osc.databinding.ActivitySplashBinding

/**
 * 启动页：深空底 + 夜光图标呼吸 + 霓虹环扫描。
 * 水墨渐显进场，最短停留 1s，源加载完成照旧直接进主界面。
 */
class SplashActivity : BaseVbActivity<ActivitySplashBinding>() {

    private var ringAnim: ObjectAnimator? = null
    private var breatheAnim: ObjectAnimator? = null

    override fun init() {
        App.getInstance().isNormalStart = true

        startAnimations()

        mBinding.root.alpha = 0f
        mBinding.root.animate().alpha(1f).setDuration(220L).start()

        mBinding.root.postDelayed({
            startActivity(Intent(this@SplashActivity, MainActivity::class.java))
            overridePendingTransition(R.anim.fade_in, R.anim.fade_out)
            finish()
        }, 1000L)
    }

    private fun startAnimations() {
        // 外圈霓虹弧匀速旋转
        ringAnim = ObjectAnimator.ofFloat(mBinding.ivSplashRing, "rotation", 0f, 360f).apply {
            duration = 1400L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            start()
        }

        // 图标轻微呼吸
        val sx = PropertyValuesHolder.ofFloat("scaleX", 1f, 1.05f, 1f)
        val sy = PropertyValuesHolder.ofFloat("scaleY", 1f, 1.05f, 1f)
        breatheAnim = ObjectAnimator.ofPropertyValuesHolder(mBinding.ivSplashLogo, sx, sy).apply {
            duration = 2600L
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    override fun onDestroy() {
        ringAnim?.cancel()
        breatheAnim?.cancel()
        ringAnim = null
        breatheAnim = null
        super.onDestroy()
    }
}
