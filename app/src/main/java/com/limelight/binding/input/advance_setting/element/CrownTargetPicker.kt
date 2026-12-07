//皇冠按键多选对话框
package com.limelight.binding.input.advance_setting.element

import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

import androidx.core.content.ContextCompat

import com.limelight.R
import com.limelight.utils.AppDialogStyler
import com.limelight.utils.AppSwitchSpec
import com.limelight.utils.AppSwitchStyle
import com.limelight.utils.AppSwitchView

/**
 * 「选择按键」的多选列表对话框，显隐控制按键与智能隐藏共用同一套交互：
 * 顶部一键全选 / 取消全选，下面逐项勾选，确认后回调选中的按键 ID。
 * 也可以切到屏幕上直接点选（复用分组按键的 Select 模式），两种方式共存。
 *
 * 每一行都是「文字 + 开关」的独立行，整行可点，避免开关本体太小点不中。
 */
object CrownTargetPicker {

    private const val ROW_HEIGHT_DP = 52
    private const val LIST_MAX_HEIGHT_DP = 328

    fun show(
        context: Context,
        candidates: List<Element>,
        selectedIds: Set<Long>,
        describe: (Element) -> String,
        onApply: (Set<Long>) -> Unit,
        onScreenSelect: ((Set<Long>) -> Unit)? = null,
        excludeState: Boolean = false,
        onExcludeChanged: ((Boolean) -> Unit)? = null,
        excludeLabelRes: Int = R.string.crown_smart_hide_exclude_toggle,
        titleRes: Int = R.string.crown_visibility_toggle_target_title
    ) {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density + 0.5f).toInt()
        // 开关只占本体高度，由行负责垂直居中；给足 48dp 高度会让轨道贴着顶部画
        val switchHeight = dp(AppSwitchSpec.HEIGHT_DP)
        var dialogHolder: AlertDialog? = null

        val switchViews = ArrayList<AppSwitchView>()
        val listContainer = LinearLayout(context)
        listContainer.orientation = LinearLayout.VERTICAL
        listContainer.setPadding(0, dp(4), 0, dp(4))

        val selectAllButton = Button(context)
        selectAllButton.isAllCaps = false
        selectAllButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        selectAllButton.minimumHeight = dp(44)
        selectAllButton.setPadding(dp(8), 0, dp(8), 0)

        if (candidates.isEmpty()) {
            val emptyView = TextView(context)
            emptyView.text = context.getString(R.string.crown_visibility_toggle_no_target)
            emptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            emptyView.setTextColor(ContextCompat.getColor(context, R.color.app_dialog_text_secondary))
            emptyView.setPadding(dp(14), dp(20), dp(14), dp(20))
            listContainer.addView(emptyView, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        for (element in candidates) {
            val elementId = element.elementId
            val switchView = AppSwitchView(context)
            switchView.text = ""
            switchView.isChecked = elementId != null && selectedIds.contains(elementId)
            switchView.minimumWidth = dp(56)
            switchView.minimumHeight = switchHeight
            switchView.background = null
            // 开关只负责显示状态，点击统一交给整行处理，避免双重切换
            switchView.isClickable = false
            switchView.isFocusable = false
            AppSwitchStyle.apply(switchView)

            val labelView = TextView(context)
            labelView.text = describe(element)
            labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            labelView.setTextColor(ContextCompat.getColor(context, R.color.app_dialog_text_primary))
            labelView.setPadding(dp(12), dp(8), dp(8), dp(8))

            val row = LinearLayout(context)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.minimumHeight = dp(ROW_HEIGHT_DP)
            row.setBackgroundResource(R.drawable.app_dialog_list_item_bg)
            row.isClickable = true
            row.isFocusable = true
            row.addView(labelView, LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(switchView, LinearLayout.LayoutParams(dp(56), switchHeight))
            row.setOnClickListener { switchView.isChecked = !switchView.isChecked }

            val rowParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            rowParams.bottomMargin = dp(4)
            listContainer.addView(row, rowParams)
            switchViews.add(switchView)
        }

        for (view in switchViews) {
            view.setOnCheckedChangeListener { _, _ ->
                updateSelectAllLabel(context, selectAllButton, switchViews)
            }
        }
        selectAllButton.setOnClickListener {
            val allChecked = switchViews.isNotEmpty() && switchViews.all { it.isChecked }
            for (view in switchViews) {
                view.isChecked = !allChecked
            }
            updateSelectAllLabel(context, selectAllButton, switchViews)
        }
        updateSelectAllLabel(context, selectAllButton, switchViews)

        fun collectChecked(): Set<Long> {
            val picked = LinkedHashSet<Long>()
            for (index in candidates.indices) {
                if (!switchViews[index].isChecked) {
                    continue
                }
                val id = candidates[index].elementId ?: continue
                picked.add(id)
            }
            return picked
        }

        // 每行除了最小高度还有 4dp 行距，列表容器上下各 4dp 内边距，都要算进去
        val rowsHeightDp = if (switchViews.isEmpty()) {
            ROW_HEIGHT_DP + 8
        } else {
            switchViews.size * (ROW_HEIGHT_DP + 4) + 8
        }
        val listHeightDp = minOf(rowsHeightDp, LIST_MAX_HEIGHT_DP)

        val dialogLayout = LinearLayout(context)
        dialogLayout.orientation = LinearLayout.VERTICAL
        dialogLayout.setPadding(dp(16), dp(8), dp(16), 0)

        val scrollView = ScrollView(context)
        scrollView.isFillViewport = false
        scrollView.addView(listContainer, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        scrollView.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(listHeightDp))

        // 列表高度上限按「窗口里真正能用的那段」算：列表顶边到对话框按钮栏上沿。
        // 只按内容区高度算不够——整张对话框比屏幕高时内容区会被屏幕边界裁掉，
        // 列表最后一行就压在确定/取消栏后面，内部滚到底也永远露不全
        var windowListCap = 0

        fun availableListHeight(): Int =
            if (windowListCap > 0) windowListCap else dp(LIST_MAX_HEIGHT_DP)

        fun measureWindowListCap(dlg: AlertDialog) {
            val decorView = dlg.window?.decorView ?: return
            val listLocation = IntArray(2)
            scrollView.getLocationInWindow(listLocation)
            if (listLocation[1] <= 0) {
                return
            }
            // 按钮栏的上沿：直接量「确定」按钮自己的顶边。框架把按钮放在
            // com.android.internal.R.id.buttonPanel 里，那个 id 不是公开的，只能这样反推
            val positiveButton = dlg.getButton(DialogInterface.BUTTON_POSITIVE)
            val bottom: Int
            if (positiveButton != null) {
                val buttonLocation = IntArray(2)
                positiveButton.getLocationInWindow(buttonLocation)
                bottom = buttonLocation[1]
            } else {
                val decorLocation = IntArray(2)
                decorView.getLocationInWindow(decorLocation)
                bottom = decorLocation[1] + decorView.height
            }
            // 按钮栏上沿再留 6dp，别贴在一起
            val available = bottom - listLocation[1] - dp(6)
            if (available > 0) {
                windowListCap = minOf(available, dp(LIST_MAX_HEIGHT_DP))
            }
        }

        fun fitListHeight(contentHeight: Int) {
            if (contentHeight <= 0) {
                return
            }
            val target = minOf(contentHeight, availableListHeight())
            // 差 2dp 以内就不动，免得内容高度和可视高度互相牵制时来回抖
            if (Math.abs(scrollView.layoutParams.height - target) <= dp(2)) {
                return
            }
            scrollView.layoutParams = scrollView.layoutParams.also { it.height = target }
            scrollView.requestLayout()
        }

        // 行高只是最小值：文字换行、系统字号放大都会让真实内容更高，布局后按实际内容高度校正
        listContainer.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
            override fun onLayoutChange(
                view: View,
                left: Int,
                top: Int,
                right: Int,
                bottom: Int,
                oldLeft: Int,
                oldTop: Int,
                oldRight: Int,
                oldBottom: Int
            ) {
                fitListHeight(bottom - top)
            }
        })
        val excludeListener = onExcludeChanged
        if (excludeListener != null) {
            // 排除列表开关放在面板右上角：勾选的是「要隐藏/不影响」的那一组时直接在这里切
            val excludeSwitch = AppSwitchView(context)
            excludeSwitch.text = ""
            excludeSwitch.isChecked = excludeState
            excludeSwitch.minimumWidth = dp(56)
            excludeSwitch.minimumHeight = switchHeight
            excludeSwitch.background = null
            excludeSwitch.isClickable = false
            excludeSwitch.isFocusable = false
            AppSwitchStyle.apply(excludeSwitch)

            val excludeLabel = TextView(context)
            excludeLabel.text = context.getString(excludeLabelRes)
            excludeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            excludeLabel.setTextColor(ContextCompat.getColor(context, R.color.app_dialog_text_secondary))
            excludeLabel.setPadding(dp(8), dp(6), dp(8), dp(6))

            val excludeRow = LinearLayout(context)
            excludeRow.orientation = LinearLayout.HORIZONTAL
            excludeRow.gravity = Gravity.END or Gravity.CENTER_VERTICAL
            excludeRow.addView(excludeLabel, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            excludeRow.addView(excludeSwitch, LinearLayout.LayoutParams(dp(56), switchHeight))
            excludeRow.setOnClickListener {
                excludeSwitch.isChecked = !excludeSwitch.isChecked
                excludeListener(excludeSwitch.isChecked)
            }
            dialogLayout.addView(excludeRow)
        }
        val buttonParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        buttonParams.bottomMargin = dp(4)
        val actionsRow = LinearLayout(context)
        actionsRow.orientation = LinearLayout.HORIZONTAL
        actionsRow.addView(selectAllButton, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val screenSelect = onScreenSelect
        if (screenSelect != null) {
            val screenButton = Button(context)
            screenButton.isAllCaps = false
            screenButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            screenButton.minimumHeight = dp(44)
            screenButton.setPadding(dp(8), 0, dp(8), 0)
            screenButton.text = context.getString(R.string.crown_select_on_screen)
            screenButton.setOnClickListener {
                // 让出屏幕给按键点选，选完由调用方决定是回到列表还是回到原对话框
                dialogHolder?.dismiss()
                screenSelect(collectChecked())
            }
            actionsRow.addView(screenButton, LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        dialogLayout.addView(actionsRow, buttonParams)
        dialogLayout.addView(scrollView)

        val dialog = AlertDialog.Builder(context, R.style.AppDialogStyle)
            .setTitle(titleRes)
            .setView(dialogLayout)
            .setPositiveButton(android.R.string.ok) { _, _ -> onApply(collectChecked()) }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialogHolder = dialog
        dialog.setOnShowListener { AppDialogStyler.styleAlertDialog(dialog, context) }
        dialog.show()
        // 弹窗完成布局后才知道窗口里真正可用的高度，先量出上限再按内容高度夹一次
        dialogLayout.post {
            measureWindowListCap(dialog)
            fitListHeight(listContainer.height)
        }
    }

    private fun updateSelectAllLabel(
        context: Context,
        button: Button,
        switchViews: List<AppSwitchView>
    ) {
        val allChecked = switchViews.isNotEmpty() && switchViews.all { it.isChecked }
        button.text = context.getString(
            if (allChecked) R.string.crown_visibility_toggle_select_none
            else R.string.crown_visibility_toggle_select_all)
    }

    /** 统一的目标按键名称：自定义名称（若有）排最前，然后类型标题 + ID 后四位。 */
    fun describe(element: Element, context: Context): String {
        val title = element.getCrownInspectorTitle()
        val typeName = if (title.isEmpty()) {
            context.getString(R.string.crown_visibility_toggle_unknown_element)
        } else {
            title
        }
        val customName = element.getCrownDisplayName()
        val name = if (customName.isEmpty()) typeName else "$customName · $typeName"
        val id = element.elementId
        return if (id == null) name else "$name #${id.toString().takeLast(4)}"
    }
}
