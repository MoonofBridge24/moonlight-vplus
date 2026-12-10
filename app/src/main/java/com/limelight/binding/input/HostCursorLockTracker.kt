package com.limelight.binding.input

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.limelight.LimeLog

/**
 * 宿主光标「锁定」判定器：把 LI_CURSOR_UPDATE 的可见性噪声过滤成稳定的锁定状态。
 *
 * 宿主报文里的不可见标志并不等于「游戏捕获了鼠标」：被控端拖动窗口、光标停在
 * 输入框上、系统光标位图抓取失败时，都可能发来一包「不可见」，而下一次真实报文
 * 要等到光标重新可见才有。单看这一位就会把这些场景一直判成锁定，跟着切触控板、
 * 藏按键。
 *
 * 过滤规则：
 * 1. 可见报文（或任何携带真实位图的报文）立刻解锁，不加延迟。
 * 2. 不可见报文只算「候选锁定」，要稳定 [HIDDEN_CONFIRM_MS] 且期间没有可见报文才确认。
 * 3. 候选期间只要按着鼠标键（拖动窗口、框选文字正是这种姿势）就不确认，只轮询；
 *    松开后还要再等 [HIDDEN_AFTER_RELEASE_MS]，让拖动结束时的光标形状报文先到。
 * 4. 确认后的锁定保持到下一次可见报文。
 */
object HostCursorLockTracker {
    /** 不可见状态需要稳定这么久才算锁定。 */
    private const val HIDDEN_CONFIRM_MS = 350L

    /** 按住鼠标键期间的轮询间隔，只轮询不确认。 */
    private const val HIDDEN_REPOLL_MS = 200L

    /** 松开鼠标键后至少再等这么久，给拖动收尾的光标报文留出时间。 */
    private const val HIDDEN_AFTER_RELEASE_MS = 250L

    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var known = false

    @Volatile
    private var locked = false

    /** 按位记录按下的鼠标键，拖动窗口时左键会一直按着。 */
    @Volatile
    private var heldMask = 0

    private var lastReleaseAt = 0L
    private var hiddenSince = 0L
    private var confirmToken = 0
    private var heldDeferLogged = false

    /** 主线程回调：锁定状态真正翻转时触发。 */
    @Volatile
    var onLockStateChanged: ((Boolean) -> Unit)? = null

    /** 是否已收到过宿主光标报文。 */
    val isKnown: Boolean
        get() = known

    /** 宿主光标是否处于锁定状态。 */
    val isLocked: Boolean
        get() = locked

    /**
     * 宿主光标报文。
     *
     * @param visible LI_CURSOR_UPDATE_FLAG_VISIBLE 位
     * @param hasShape 这一包是否携带真实光标位图（抓到位图就说明光标正在被渲染）
     */
    fun onHostCursorReport(visible: Boolean, hasShape: Boolean) {
        val effectivelyVisible = visible || hasShape
        handler.post { handleReport(effectivelyVisible) }
    }

    /** 记录本地鼠标键状态，用于识别「按住拖动」场景。 */
    fun onMouseButtonChanged(button: Byte, down: Boolean) {
        val bit = 1 shl (button.toInt() and 0x1F)
        synchronized(this) {
            if (down) {
                heldMask = heldMask or bit
            } else {
                heldMask = heldMask and bit.inv()
                if (heldMask == 0) {
                    lastReleaseAt = SystemClock.elapsedRealtime()
                }
            }
        }
    }

    /** 流重启、重连时清空，重新等宿主报文。 */
    fun reset() {
        handler.removeCallbacksAndMessages(null)
        confirmToken++
        synchronized(this) {
            heldMask = 0
            lastReleaseAt = 0L
        }
        hiddenSince = 0L
        locked = false
        known = false
    }

    private fun handleReport(visible: Boolean) {
        val firstReport = !known
        known = true
        if (visible) {
            cancelPending()
            setLocked(false)
            // 首次报文就把「未锁定」告诉上层，智能隐藏的规则才能凭已知状态生效
            if (firstReport) {
                onLockStateChanged?.invoke(locked)
            }
            return
        }
        // 已锁定或已在候选期：宿主不会重复上报，等可见报文或确认计时器即可
        if (locked || hiddenSince != 0L) {
            return
        }
        hiddenSince = SystemClock.elapsedRealtime()
        heldDeferLogged = false
        scheduleConfirm(HIDDEN_CONFIRM_MS)
    }

    private fun cancelPending() {
        hiddenSince = 0L
        heldDeferLogged = false
        confirmToken++
        handler.removeCallbacksAndMessages(null)
    }

    private fun scheduleConfirm(delay: Long = HIDDEN_CONFIRM_MS) {
        val token = ++confirmToken
        handler.postDelayed({
            if (token != confirmToken) {
                return@postDelayed
            }
            if (hiddenSince == 0L || locked) {
                return@postDelayed
            }
            val now = SystemClock.elapsedRealtime()
            when {
                // 还按着键：拖动窗口/框选文字，这种「不可见」不可信，等松手
                heldMask != 0 -> {
                    if (!heldDeferLogged) {
                        heldDeferLogged = true
                        LimeLog.info("Host cursor lock deferred: mouse button held")
                    }
                    scheduleConfirm(HIDDEN_REPOLL_MS)
                }
                // 刚松手：先让拖动收尾的形状报文到达
                lastReleaseAt != 0L && now - lastReleaseAt < HIDDEN_AFTER_RELEASE_MS ->
                    scheduleConfirm(HIDDEN_AFTER_RELEASE_MS)
                now - hiddenSince < HIDDEN_CONFIRM_MS -> scheduleConfirm(HIDDEN_CONFIRM_MS)
                else -> setLocked(true)
            }
        }, delay)
    }

    private fun setLocked(next: Boolean) {
        if (locked == next) {
            return
        }
        locked = next
        LimeLog.info("Host cursor lock: locked=$next")
        onLockStateChanged?.invoke(next)
    }
}
