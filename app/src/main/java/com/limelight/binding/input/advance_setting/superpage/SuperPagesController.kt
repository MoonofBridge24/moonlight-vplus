package com.limelight.binding.input.advance_setting.superpage

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout

import com.limelight.R

class SuperPagesController(
    private val superPagesBox: FrameLayout,
    private val context: Context
) {
    enum class BoxPosition {
        Right,
        Left
    }

    private var boxPosition = BoxPosition.Right
    private val rightListener: SuperPageLayout.DoubleFingerSwipeListener
    private val leftListener: SuperPageLayout.DoubleFingerSwipeListener
    val pageNull: SuperPageLayout
    var pageNow: SuperPageLayout
        private set

    private var openingPage: SuperPageLayout? = null
    private var closingPage: SuperPageLayout? = null

    init {
        rightListener = object : SuperPageLayout.DoubleFingerSwipeListener {
            override fun onRightSwipe() {}
            override fun onLeftSwipe() {
                setPosition(BoxPosition.Left)
            }
        }
        leftListener = object : SuperPageLayout.DoubleFingerSwipeListener {
            override fun onRightSwipe() {
                setPosition(BoxPosition.Right)
            }
            override fun onLeftSwipe() {}
        }
        pageNull = LayoutInflater.from(context).inflate(R.layout.page_null, null) as SuperPageLayout
        pageNow = pageNull
        superPagesBox.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if ((right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) &&
                pageNow.parent === superPagesBox) {
                openingPage?.endAnimator()
                closingPage?.endAnimator()
                pageNow.layoutParams = pageNow.layoutParams.apply {
                    width = resolvePageWidth(pageNow, pageNow.fitToViewport)
                }
                pageNow.x = getVisiblePosition(pageNow).toFloat()
            }
        }
    }

    fun setPosition(position: BoxPosition) {
        openingPage?.endAnimator()
        closingPage?.endAnimator()

        val previousPosition = getVisiblePosition(pageNow)
        boxPosition = position
        val nextPosition = getVisiblePosition(pageNow)
        openingPage = pageNow
        pageNow.startAnimator(previousPosition.toFloat(), nextPosition.toFloat(), object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                pageNow.x = nextPosition.toFloat()
                val doubleFingerSwipeListener = if (boxPosition == BoxPosition.Right) rightListener else leftListener
                pageNow.setDoubleFingerSwipeListener(doubleFingerSwipeListener)
                openingPage = null
            }
        })
    }

    fun openNewPage(pageNew: SuperPageLayout) {
        openNewPage(pageNew, fitToViewport = false)
    }

    fun openNewPage(pageNew: SuperPageLayout, fitToViewport: Boolean) {
        openPage(pageNew, fitToViewport, rememberCurrentPage = true)
    }

    fun returnToPreviousPage(page: SuperPageLayout) {
        if (page !== pageNow) return
        val previousPage = page.lastPage ?: return
        openPage(previousPage, fitToViewport = previousPage.fitToViewport, rememberCurrentPage = false)
    }

    private fun openPage(
        pageNew: SuperPageLayout,
        fitToViewport: Boolean,
        rememberCurrentPage: Boolean
    ) {
        // 只有「就是当前页，而且确实挂在容器里」才算已经在显示。翻页被打断过的话
        // pageNow 可能停在一个已经脱离父容器的页上，那时提前返回会让后续翻页全部失效。
        if (pageNew === pageNow && pageNew.parent === superPagesBox) return

        closingPage?.endAnimator()
        openingPage?.endAnimator()

        // 用局部变量固定本次翻页涉及的两张页：监听器可能被 endAnimator() 和自然结束
        // 各触发一次，也可能被下一次翻页覆盖字段，直接引用字段会拿到 null 或别的页。
        val closing = pageNow
        closingPage = closing
        val closingPagePreviousPosition = getVisiblePosition(closing)
        val closingPageNextPosition = getHidePosition(closing)
        closing.startAnimator(closingPagePreviousPosition.toFloat(), closingPageNextPosition.toFloat(), object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                closing.x = closingPageNextPosition.toFloat()
                if (closing.parent === superPagesBox) {
                    superPagesBox.removeView(closing)
                }
                if (closingPage === closing) {
                    closingPage = null
                }
            }
        })

        val opening = pageNew
        openingPage = opening
        opening.fitToViewport = fitToViewport
        val layoutParams = FrameLayout.LayoutParams(
            resolvePageWidth(opening, fitToViewport),
            ViewGroup.LayoutParams.MATCH_PARENT
        ).apply {
            topMargin = dpToPx(20)
            bottomMargin = dpToPx(20)
        }
        // 目标页若还挂在别的父容器上（上一次退场动画没走完），先摘干净，
        // 否则 addView 会抛 IllegalStateException，整个翻页就断在这一步。
        (opening.parent as? ViewGroup)?.let { staleParent ->
            android.util.Log.w("CrownPages", "detach opening page from stale parent: ${opening::class.java.simpleName}")
            staleParent.removeView(opening)
        }
        superPagesBox.addView(opening, layoutParams)
        opening.setDoubleFingerSwipeListener(if (boxPosition == BoxPosition.Right) rightListener else leftListener)
        val previousPosition = getHidePosition(opening)
        val nextPosition = getVisiblePosition(opening)
        opening.x = previousPosition.toFloat()

        opening.startAnimator(previousPosition.toFloat(), nextPosition.toFloat(), object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                opening.x = nextPosition.toFloat()
                if (openingPage === opening) {
                    openingPage = null
                }
            }
        })

        if (rememberCurrentPage) {
            pageNew.lastPage = pageNow
        }
        pageNow = pageNew
    }

    fun returnOperation() {
        pageNow.pageReturn()
    }

    fun boxWidth(): Int = superPagesBox.width

    /**
     * 页面已经挂进容器，却停在屏幕外（进场动画没跑完 / 容器宽度当时还是 0）时，把它摆回可见位置。
     * 返回是否真的挪动过。
     */
    fun ensurePageVisible(page: SuperPageLayout = pageNow): Boolean {
        if (page !== pageNow || page.parent !== superPagesBox) return false
        if (superPagesBox.width <= 0) return false
        openingPage?.endAnimator()
        closingPage?.endAnimator()
        page.layoutParams = page.layoutParams.apply {
            width = resolvePageWidth(page, page.fitToViewport)
        }
        val target = getVisiblePosition(page).toFloat()
        val moved = page.x != target
        page.x = target
        return moved
    }

    private fun getHidePosition(page: SuperPageLayout): Int {
        return if (boxPosition == BoxPosition.Right) {
            superPagesBox.width
        } else {
            -pageWidth(page)
        }
    }

    private fun getVisiblePosition(page: SuperPageLayout): Int {
        return if (boxPosition == BoxPosition.Right) {
            superPagesBox.width - dpToPx(PAGE_EDGE_MARGIN_DP) - pageWidth(page)
        } else {
            dpToPx(PAGE_EDGE_MARGIN_DP)
        }
    }

    private fun resolvePageWidth(page: SuperPageLayout, fitToViewport: Boolean): Int {
        val requestedWidth = requestedPageWidth(page)
        if (!fitToViewport || superPagesBox.width <= 0) return requestedWidth

        val availableWidth = superPagesBox.width - dpToPx(PAGE_EDGE_MARGIN_DP * 2)
        return requestedWidth.coerceAtMost(availableWidth.coerceAtLeast(1))
    }

    private fun pageWidth(page: SuperPageLayout): Int {
        val layoutWidth = page.layoutParams?.width ?: 0
        return layoutWidth.takeIf { it > 0 } ?: requestedPageWidth(page)
    }

    private fun requestedPageWidth(page: SuperPageLayout): Int =
        dpToPx(page.tag.toString().toInt())

    private fun dpToPx(dp: Int): Int {
        return (dp * context.resources.displayMetrics.density).toInt()
    }

    companion object {
        private const val PAGE_EDGE_MARGIN_DP = 20
    }
}
