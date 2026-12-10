package com.limelight.binding.input

/**
 * 宿主光标可见性（来自 LI_CURSOR_UPDATE_FLAG_VISIBLE）。
 *
 * 游戏捕获鼠标时宿主会报告光标不可见，此时绝对坐标无效、必须发相对位移。
 * 这里保存最近一次状态，输入层据此切换手势的发送方式，避免依赖
 * CursorServiceManager 的内部状态（该状态在光标形状解码失败等情况下可能不更新）。
 */
object HostCursorState {
    /** null 表示尚未收到过宿主光标状态。 */
    @Volatile
    var visible: Boolean? = null

    /** 宿主光标被隐藏，等同游戏已捕获鼠标。判定经 [HostCursorLockTracker] 去噪。 */
    val isLocked: Boolean
        get() = HostCursorLockTracker.isLocked

    /** 是否已收到过宿主光标状态（原始报文）。 */
    val isKnown: Boolean
        get() = HostCursorLockTracker.isKnown

    fun reset() {
        visible = null
        HostCursorLockTracker.reset()
    }
}
