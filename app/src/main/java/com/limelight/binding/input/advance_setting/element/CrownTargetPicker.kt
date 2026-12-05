//皇冠按键多选对话框
package com.limelight.binding.input.advance_setting.element

import android.app.AlertDialog
import android.content.Context
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

import androidx.core.content.ContextCompat

import com.limelight.R
import com.limelight.utils.AppDialogStyler
import com.limelight.utils.AppSwitchStyle
import com.limelight.utils.AppSwitchView

/**
 * 「选择按键」的多选列表对话框，显隐控制按键与智能隐藏共用同一套交互：
 * 顶部一键全选 / 取消全选，下面逐项勾选，确认后回调选中的按键 ID。
 */
object CrownTargetPicker {

    fun show(
        context: Context,
        candidates: List<Element>,
        selectedIds: Set<Long>,
        describe: (Element) -> String,
        onApply: (Set<Long>) -> Unit
    ) {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density + 0.5f).toInt()

        val checkViews = ArrayList<AppSwitchView>()
        val container = LinearLayout(context)
        container.orientation = LinearLayout.VERTICAL
        container.setPadding(dp(12), dp(4), dp(12), dp(4))

        if (candidates.isEmpty()) {
            val emptyView = TextView(context)
            emptyView.text = context.getString(R.string.crown_visibility_toggle_no_target)
            emptyView.setPadding(dp(8), dp(12), dp(8), dp(12))
            container.addView(emptyView, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        for (element in candidates) {
            val switchView = AppSwitchView(context)
            switchView.text = describe(element)
            switchView.textSize = 13f
            switchView.setTextColor(ContextCompat.getColor(context, R.color.crown_text_primary))
            switchView.isChecked = element.elementId != null && selectedIds.contains(element.elementId)
            switchView.setPadding(dp(8), dp(6), dp(8), dp(6))
            AppSwitchStyle.apply(switchView)
            checkViews.add(switchView)
            container.addView(switchView, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        val scrollView = ScrollView(context)
        scrollView.addView(container)
        scrollView.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)

        val selectAllButton = Button(context)
        selectAllButton.setOnClickListener {
            val allChecked = checkViews.isNotEmpty() && checkViews.all { it.isChecked }
            for (view in checkViews) {
                view.isChecked = !allChecked
            }
            updateSelectAllLabel(context, selectAllButton, checkViews)
        }
        for (view in checkViews) {
            view.setOnCheckedChangeListener { _, _ ->
                updateSelectAllLabel(context, selectAllButton, checkViews)
            }
        }
        updateSelectAllLabel(context, selectAllButton, checkViews)

        val dialogLayout = LinearLayout(context)
        dialogLayout.orientation = LinearLayout.VERTICAL
        dialogLayout.setPadding(dp(12), dp(8), dp(12), dp(0))
        dialogLayout.addView(selectAllButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        dialogLayout.addView(scrollView)

        val dialog = AlertDialog.Builder(context, R.style.AppDialogStyle)
            .setTitle(R.string.crown_visibility_toggle_target_title)
            .setView(dialogLayout)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val picked = LinkedHashSet<Long>()
                for (index in candidates.indices) {
                    if (!checkViews[index].isChecked) {
                        continue
                    }
                    val id = candidates[index].elementId ?: continue
                    picked.add(id)
                }
                onApply(picked)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.setOnShowListener { AppDialogStyler.styleAlertDialog(dialog, context) }
        dialog.show()
    }

    private fun updateSelectAllLabel(
        context: Context,
        button: Button,
        checkViews: List<AppSwitchView>
    ) {
        val allChecked = checkViews.isNotEmpty() && checkViews.all { it.isChecked }
        button.text = context.getString(
            if (allChecked) R.string.crown_visibility_toggle_select_none
            else R.string.crown_visibility_toggle_select_all)
    }

    /** 统一的目标按键名称：类型标题 + ID 后四位，便于区分同类按键。 */
    fun describe(element: Element, context: Context): String {
        val title = element.getCrownInspectorTitle()
        val name = if (title.isEmpty()) {
            context.getString(R.string.crown_visibility_toggle_unknown_element)
        } else {
            title
        }
        val id = element.elementId
        return if (id == null) name else "$name #${id.toString().takeLast(4)}"
    }
}
