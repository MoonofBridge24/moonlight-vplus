//皇冠智能隐藏的鼠标锁定判定（光标可见性 + 本地输入法输入态）
package com.limelight.binding.input.advance_setting.element

/**
 * 智能隐藏的鼠标锁定判定。
 *
 * 光标可见 = 鼠标解锁，光标不可见 = 鼠标锁定。但本地输入法弹起后宿主会把系统光标藏起来
 * （文本框焦点 / 自绘插入符），光标报文随之变成「不可见」，只按报文判会把打字误当成
 * 鼠标被游戏捕获。输入期间一律按未锁定处理；收起输入法后宿主侧焦点和光标报文往往还没
 * 跟上，宽限窗口内也先按未锁定算，等宿主刷新光标报文或窗口到期再按真实状态重算。
 */
internal object SmartHideLockPolicy {
    /** 输入态结束后等宿主刷新光标可见性报文的宽限窗口（毫秒）。 */
    const val INPUT_RELEASE_GRACE_MS = 600L

    /** 有没有可用的鼠标状态；输入期间即使还没收到过宿主光标报文也按未锁定算。 */
    fun hasState(hostCursorVisible: Boolean?, textInputActive: Boolean): Boolean =
        textInputActive || hostCursorVisible != null

    /**
     * 当前是否按「鼠标锁定」处理。
     *
     * @param releasingInput 输入态刚结束的宽限窗口内：宿主光标可能还是输入期间隐藏的旧值，先按未锁定算
     */
    fun isLocked(
        hostCursorVisible: Boolean?,
        textInputActive: Boolean,
        releasingInput: Boolean = false,
    ): Boolean = !textInputActive && !releasingInput && hostCursorVisible == false
}
