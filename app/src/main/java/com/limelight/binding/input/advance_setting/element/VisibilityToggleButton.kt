//显隐控制按键
package com.limelight.binding.input.advance_setting.element

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.DisplayMetrics
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.limelight.Game
import com.limelight.R
import com.limelight.binding.input.advance_setting.superpage.ElementEditText
import com.limelight.binding.input.advance_setting.superpage.NumberSeekbar
import com.limelight.binding.input.advance_setting.superpage.SuperPageLayout
import com.limelight.utils.AppSwitchStyle
import com.limelight.utils.AppSwitchView
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 显隐控制按键。
 *
 * 一个按键即可切换「显示 / 隐藏」画布上指定的其他按键：
 * - 包含列表模式：只控制列表中勾选的按键；
 * - 排除列表模式：控制除列表中勾选的按键之外的所有按键。
 *
 * 目标按键 ID 保存在 element_value 中（"-1,id,id" 格式，与 GroupButton 一致，
 * 这样导入 / 导出配置时可以直接复用 ElementReferenceRemapper 的重映射逻辑）。
 *
 * 默认外观为圆形按钮：不填文字时按状态显示睁眼 / 闭眼图标（Phosphor 成套图标），
 * 「大小」滑条按比例同时缩放宽、高与圆角。
 */
class VisibilityToggleButton(attributesMap: Map<String, Any>,
                             controller: ElementController,
                             context: Context) : Element(attributesMap, controller, context) {

    companion object {
        /** extra_attributes 中的排除列表模式标记 */
        private const val EXTRA_EXCLUDE_MODE = "excludeMode"

        /** extra_attributes 中的双方案模式标记 */
        private const val EXTRA_DUAL_SCHEME = "dualScheme"

        /** element_value 的前导哨兵，与 GroupButton 保持一致 */
        private const val ID_SENTINEL = "-1"

        @JvmStatic
        fun getInitialInfo(): ContentValues {
            val contentValues = ContentValues()
            contentValues.put(COLUMN_INT_ELEMENT_TYPE, ELEMENT_TYPE_VISIBILITY_TOGGLE_BUTTON)
            // 文字留空 → 默认画睁眼 / 闭眼图标；填了文字才画文字
            contentValues.put(COLUMN_STRING_ELEMENT_TEXT, "")
            contentValues.put(COLUMN_STRING_ELEMENT_MIDDLE_VALUE, "")
            contentValues.put(COLUMN_STRING_ELEMENT_VALUE, ID_SENTINEL)
            contentValues.put(COLUMN_INT_ELEMENT_WIDTH, 100)
            contentValues.put(COLUMN_INT_ELEMENT_HEIGHT, 100)
            contentValues.put(COLUMN_INT_ELEMENT_LAYER, 50)
            contentValues.put(COLUMN_INT_ELEMENT_CENTRAL_X, 100)
            contentValues.put(COLUMN_INT_ELEMENT_CENTRAL_Y, 100)
            // 100 x 100 配半径 50 → 正圆
            contentValues.put(COLUMN_INT_ELEMENT_RADIUS, 50)
            contentValues.put(COLUMN_INT_ELEMENT_THICK, 5)
            contentValues.put(COLUMN_INT_ELEMENT_NORMAL_COLOR, 0xF0888888.toInt())
            contentValues.put(COLUMN_INT_ELEMENT_PRESSED_COLOR, 0xF00000FF.toInt())
            contentValues.put(COLUMN_INT_ELEMENT_BACKGROUND_COLOR, 0x00FFFFFF)
            contentValues.put(COLUMN_INT_ELEMENT_NORMAL_TEXT_COLOR, 0xFFFFFFFF.toInt())
            contentValues.put(COLUMN_INT_ELEMENT_PRESSED_TEXT_COLOR, 0xFFCCCCCC.toInt())
            contentValues.put(COLUMN_INT_ELEMENT_TEXT_SIZE_PERCENT, 25)

            val extraAttrs = JsonObject()
            extraAttrs.addProperty(EXTRA_EXCLUDE_MODE, false)
            contentValues.put(COLUMN_STRING_EXTRA_ATTRIBUTES, Gson().toJson(extraAttrs))
            return contentValues
        }
    }

    private var text: String?
    private var hiddenText: String
    private var value: String?

    private var radius: Int
    private var thick: Int
    private var normalColor: Int
    private var pressedColor: Int
    private var backgroundColor: Int
    private var normalTextColor: Int
    private var pressedTextColor: Int
    private var textSizePercent: Int

    private var excludeMode = false

    /** element_value 中记录的原始目标 ID */
    private val targetElementIds = ArrayList<Long>()

    /** 已解析成实体的目标按键 */
    private val targetElementList = ArrayList<Element>()

    /** 被本按键隐藏过的按键 ID，用于恢复时只点亮自己隐藏过的那部分 */
    private val hiddenElementIds = HashSet<Long>()

    /** 当前是否处于「目标按键已被隐藏」的状态（运行态，不持久化） */
    private var targetsHidden = false

    /** 双方案模式：按下时在方案一 / 方案二之间切换 */
    private var dualScheme = false

    /** 方案二的目标 ID 与实体，仅在双方案模式下使用 */
    private val schemeBIds = ArrayList<Long>()
    private val schemeBList = ArrayList<Element>()

    /** 双方案模式下当前是否生效方案一（运行态，不持久化） */
    private var schemeAActive = true

    /** 双方案模式下被本按键隐藏过的按键 ID */
    private val dualHiddenIds = HashSet<Long>()

    private var visibilityToggleButtonPage: SuperPageLayout? = null
    private var centralXNumberSeekbar: NumberSeekbar? = null
    private var centralYNumberSeekbar: NumberSeekbar? = null
    private var targetSummaryView: TextView? = null

    private val paintBorder = Paint()
    private val paintBackground = Paint()
    private val paintText = Paint()
    private val paintEdit = Paint()
    private val rect = RectF()

    /** 睁眼 / 闭眼图标（Phosphor 成套图标），懒加载 */
    private var shownIcon: Drawable? = null
    private var hiddenIcon: Drawable? = null

    init {
        val displayMetrics = DisplayMetrics()
        (context as Game).windowManager.defaultDisplay.getRealMetrics(displayMetrics)
        centralXMax = displayMetrics.widthPixels
        centralXMin = 0
        centralYMax = displayMetrics.heightPixels
        centralYMin = 0
        widthMax = displayMetrics.widthPixels / 2
        widthMin = 50
        heightMax = displayMetrics.heightPixels / 2
        heightMin = 50

        paintEdit.style = Paint.Style.STROKE
        paintEdit.strokeWidth = 4f
        paintEdit.pathEffect = DashPathEffect(floatArrayOf(10f, 20f), 0f)
        paintText.textAlign = Paint.Align.CENTER
        paintBorder.style = Paint.Style.STROKE
        paintBackground.style = Paint.Style.FILL

        text = attributesMap[COLUMN_STRING_ELEMENT_TEXT] as? String
        hiddenText = attributesMap[COLUMN_STRING_ELEMENT_MIDDLE_VALUE] as? String ?: ""
        value = attributesMap[COLUMN_STRING_ELEMENT_VALUE] as? String

        radius = attributesMap.getInt(COLUMN_INT_ELEMENT_RADIUS, 10)
        thick = attributesMap.getInt(COLUMN_INT_ELEMENT_THICK, 5)
        normalColor = attributesMap.getInt(COLUMN_INT_ELEMENT_NORMAL_COLOR, 0xF0888888.toInt())
        pressedColor = attributesMap.getInt(COLUMN_INT_ELEMENT_PRESSED_COLOR, 0xF00000FF.toInt())
        backgroundColor = attributesMap.getInt(COLUMN_INT_ELEMENT_BACKGROUND_COLOR, 0x00FFFFFF)
        normalTextColor = attributesMap.getInt(COLUMN_INT_ELEMENT_NORMAL_TEXT_COLOR, normalColor)
        pressedTextColor = attributesMap.getInt(COLUMN_INT_ELEMENT_PRESSED_TEXT_COLOR, pressedColor)
        textSizePercent = attributesMap.getInt(COLUMN_INT_ELEMENT_TEXT_SIZE_PERCENT, 25)

        parseExtraAttributes(attributesMap[COLUMN_STRING_EXTRA_ATTRIBUTES] as? String)
        parseTargetIds(value)
    }

    private fun Map<String, Any>.getInt(key: String, defaultValue: Int): Int {
        return (this[key] as? Number)?.toInt() ?: defaultValue
    }

    private fun parseExtraAttributes(extraAttributesJson: String?) {
        if (extraAttributesJson.isNullOrEmpty()) {
            return
        }
        try {
            val jsonObject = JsonParser.parseString(extraAttributesJson).asJsonObject
            excludeMode = jsonObject.get(EXTRA_EXCLUDE_MODE)?.asBoolean ?: false
            dualScheme = jsonObject.get(EXTRA_DUAL_SCHEME)?.asBoolean ?: false
        } catch (e: Exception) {
            // 兼容旧数据或被手工改坏的 extra_attributes
            excludeMode = false
            dualScheme = false
        }
    }

    /**
     * element_value 形如 "-1,id,id"；双方案模式下为 "-1,id,id;-1,id,id"，
     * 两段分别对应方案一与方案二，这样导入导出时两段都能被重映射。
     */
    private fun parseTargetIds(rawValue: String?) {
        targetElementIds.clear()
        schemeBIds.clear()
        val raw = rawValue?.takeIf { it.isNotEmpty() } ?: return
        val parts = raw.split(";")
        appendIds(parts.getOrNull(0), targetElementIds)
        if (parts.size > 1) {
            appendIds(parts[1], schemeBIds)
        }
    }

    private fun appendIds(rawPart: String?, target: MutableList<Long>) {
        val part = rawPart?.takeIf { it.isNotEmpty() } ?: return
        for (segment in part.split(",")) {
            val id = segment.trim().toLongOrNull() ?: continue
            if (id == -1L) {
                continue
            }
            if (!target.contains(id)) {
                target.add(id)
            }
        }
    }

    /**
     * 在 ElementController.loadAllElement 的第二阶段调用：此时所有按键都已创建完毕。
     */
    fun linkTargetElements(allElements: List<Element>) {
        targetElementList.clear()
        val elementMap = HashMap<Long, Element>()
        for (element in allElements) {
            val id = element.elementId ?: continue
            elementMap[id] = element
        }
        linkElements(targetElementIds, targetElementList, elementMap)
        linkElements(schemeBIds, schemeBList, elementMap)
    }

    private fun linkElements(ids: List<Long>, out: MutableList<Element>,
                             elementMap: Map<Long, Element>) {
        out.clear()
        for (id in ids) {
            val element = elementMap[id] ?: continue
            if (element === this) {
                continue
            }
            out.add(element)
        }
    }

    /** 可被本按键控制的候选按键（排除自己和其它显隐按键，避免互相锁死） */
    private fun candidateElements(): List<Element> {
        return elementController.elements.filter {
            it !== this && it !is VisibilityToggleButton
        }
    }

    /** 当前生效的受控按键集合 */
    private fun controlledElements(): List<Element> {
        val candidates = candidateElements()
        return if (excludeMode) {
            candidates.filter { !targetElementList.contains(it) }
        } else {
            candidates.filter { targetElementList.contains(it) }
        }
    }

    /**
     * 按当前状态同步受控按键的可见性。
     *
     * 只有 Normal 模式下才隐藏；编辑 / 选择模式下强制显示，
     * 否则用户会看不到、点不到被隐藏的按键。
     */
    private fun updateTargetVisibility() {
        if (dualScheme) {
            updateDualVisibility()
            updateTargetSummaryText()
            return
        }
        val targets = controlledElements()
        val shouldHide = targetsHidden && elementController.getMode() === ElementController.Mode.Normal
        val targetIds = HashSet<Long>()
        for (target in targets) {
            val id = target.elementId ?: continue
            targetIds.add(id)
            if (shouldHide) {
                if (target.visibility == View.VISIBLE) {
                    target.visibility = View.INVISIBLE
                    hiddenElementIds.add(id)
                }
            } else if (hiddenElementIds.remove(id)) {
                target.visibility = View.VISIBLE
            }
        }
        // 目标列表变更后，把已经不再受控、但仍被本按键隐藏过的按键恢复显示
        if (hiddenElementIds.isNotEmpty()) {
            val iterator = hiddenElementIds.iterator()
            while (iterator.hasNext()) {
                val id = iterator.next()
                if (targetIds.contains(id) && shouldHide) {
                    continue
                }
                elementController.elements.firstOrNull { it.elementId == id }?.visibility = View.VISIBLE
                iterator.remove()
            }
        }
        updateTargetSummaryText()
    }

    /**
     * 双方案模式：方案一组的按键在方案一生效时显示、方案二生效时隐藏；
     * 方案二组反之。编辑 / 选择模式下一律显示。
     */
    private fun updateDualVisibility() {
        val normalMode = elementController.getMode() === ElementController.Mode.Normal
        applyDualScheme(targetElementList, shouldShow = schemeAActive, normalMode = normalMode)
        applyDualScheme(schemeBList, shouldShow = !schemeAActive, normalMode = normalMode)

        if (dualHiddenIds.isEmpty()) {
            return
        }
        val stillHidden = HashSet<Long>()
        if (normalMode) {
            val hiddenGroup = if (schemeAActive) schemeBList else targetElementList
            for (element in hiddenGroup) {
                element.elementId?.let { stillHidden.add(it) }
            }
        }
        val iterator = dualHiddenIds.iterator()
        while (iterator.hasNext()) {
            val id = iterator.next()
            if (stillHidden.contains(id)) {
                continue
            }
            elementController.elements.firstOrNull { it.elementId == id }?.visibility = View.VISIBLE
            iterator.remove()
        }
    }

    private fun applyDualScheme(elements: List<Element>, shouldShow: Boolean, normalMode: Boolean) {
        for (element in elements) {
            val id = element.elementId ?: continue
            if (normalMode && !shouldShow) {
                if (element.visibility == View.VISIBLE) {
                    element.visibility = View.INVISIBLE
                    dualHiddenIds.add(id)
                }
            } else if (dualHiddenIds.remove(id)) {
                element.visibility = View.VISIBLE
            }
        }
    }

    /** 按键此刻是否处于「隐藏态」：单方案看 targetsHidden，双方案看是否停在方案二 */
    private fun isInHiddenState(): Boolean = if (dualScheme) !schemeAActive else targetsHidden

    private fun updateTargetSummaryText() {
        val summaryView = targetSummaryView ?: return
        if (dualScheme) {
            summaryView.text = context.getString(R.string.crown_visibility_toggle_summary_dual,
                    targetElementIds.size, schemeBIds.size)
            return
        }
        val controlledCount = controlledElements().size
        summaryView.text = if (excludeMode) {
            context.getString(R.string.crown_visibility_toggle_summary_exclude,
                    controlledCount, candidateElements().size)
        } else {
            context.getString(R.string.crown_visibility_toggle_summary_include, controlledCount)
        }
    }

    override fun onElementDraw(canvas: Canvas) {
        val elementWidth = getElementWidth()
        val elementHeight = getElementHeight()

        val currentText = if (isInHiddenState()) {
            if (hiddenText.isEmpty()) text ?: "" else hiddenText
        } else {
            text ?: ""
        }

        val textSize = getPercent(elementHeight.toFloat(), textSizePercent.toFloat())
        paintText.textSize = textSize
        paintText.setColor(if (isInHiddenState()) pressedTextColor else normalTextColor)
        paintBorder.strokeWidth = thick.toFloat()
        paintBorder.setColor(if (isInHiddenState()) pressedColor else normalColor)
        paintBackground.setColor(backgroundColor)

        val centerX = elementWidth / 2f
        val fontMetrics = paintText.fontMetrics
        val baselineY = elementHeight / 2f - (fontMetrics.top + fontMetrics.bottom) / 2f

        rect.left = thick.toFloat() / 2
        rect.top = rect.left
        rect.right = elementWidth - rect.left
        rect.bottom = elementHeight - rect.top
        canvas.drawRoundRect(rect, radius.toFloat(), radius.toFloat(), paintBackground)
        canvas.drawRoundRect(rect, radius.toFloat(), radius.toFloat(), paintBorder)
        if (hasCustomText()) {
            canvas.drawText(currentText, centerX, baselineY, paintText)
        } else {
            drawStateIcon(canvas, elementWidth, elementHeight)
        }

        val mode = elementController.getMode()
        if (mode === ElementController.Mode.Edit || mode === ElementController.Mode.Select) {
            rect.left = 2f
            rect.top = rect.left
            rect.right = width - 2f
            rect.bottom = height - 2f
            paintEdit.setColor(editColor)
            canvas.drawRect(rect, paintEdit)
        }
    }

    /** 是否配置了自定义文字；两个状态都留空时改用睁眼 / 闭眼图标 */
    private fun hasCustomText(): Boolean {
        return !text.isNullOrEmpty() || hiddenText.isNotEmpty()
    }

    private fun drawStateIcon(canvas: Canvas, elementWidth: Int, elementHeight: Int) {
        val icon = if (isInHiddenState()) loadHiddenIcon() else loadShownIcon()
        val inset = min(elementWidth, elementHeight) * 0.22f
        icon.setBounds(inset.toInt(), inset.toInt(),
                (elementWidth - inset).toInt(), (elementHeight - inset).toInt())
        icon.setTint(if (isInHiddenState()) pressedTextColor else normalTextColor)
        icon.draw(canvas)
    }

    private fun loadShownIcon(): Drawable {
        var icon = shownIcon
        if (icon == null) {
            icon = AppCompatResources.getDrawable(context, R.drawable.phc_eye)!!
            shownIcon = icon
        }
        return icon
    }

    private fun loadHiddenIcon(): Drawable {
        var icon = hiddenIcon
        if (icon == null) {
            icon = AppCompatResources.getDrawable(context, R.drawable.phc_eye_slash)!!
            hiddenIcon = icon
        }
        return icon
    }

    override fun onElementTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            elementController.buttonVibrator()
            if (dualScheme) {
                schemeAActive = !schemeAActive
            } else {
                targetsHidden = !targetsHidden
            }
            updateTargetVisibility()
            invalidate()
        }
        return true
    }

    override fun onModeChanged(newMode: ElementController.Mode) {
        super.onModeChanged(newMode)
        updateTargetVisibility()
        invalidate()
    }

    override fun save() {
        val contentValues = ContentValues()
        rebuildValue()
        contentValues.put(COLUMN_STRING_ELEMENT_TEXT, text)
        contentValues.put(COLUMN_STRING_ELEMENT_MIDDLE_VALUE, hiddenText)
        contentValues.put(COLUMN_STRING_ELEMENT_VALUE, value)
        contentValues.put(COLUMN_INT_ELEMENT_WIDTH, getElementWidth())
        contentValues.put(COLUMN_INT_ELEMENT_HEIGHT, getElementHeight())
        contentValues.put(COLUMN_INT_ELEMENT_CENTRAL_X, getElementCentralX())
        contentValues.put(COLUMN_INT_ELEMENT_CENTRAL_Y, getElementCentralY())
        contentValues.put(COLUMN_INT_ELEMENT_RADIUS, radius)
        contentValues.put(COLUMN_INT_ELEMENT_THICK, thick)
        contentValues.put(COLUMN_INT_ELEMENT_LAYER, layer)
        contentValues.put(COLUMN_INT_ELEMENT_NORMAL_COLOR, normalColor)
        contentValues.put(COLUMN_INT_ELEMENT_PRESSED_COLOR, pressedColor)
        contentValues.put(COLUMN_INT_ELEMENT_BACKGROUND_COLOR, backgroundColor)
        contentValues.put(COLUMN_INT_ELEMENT_NORMAL_TEXT_COLOR, normalTextColor)
        contentValues.put(COLUMN_INT_ELEMENT_PRESSED_TEXT_COLOR, pressedTextColor)
        contentValues.put(COLUMN_INT_ELEMENT_TEXT_SIZE_PERCENT, textSizePercent)

        val extraAttrs = JsonObject()
        extraAttrs.addProperty(EXTRA_EXCLUDE_MODE, excludeMode)
        extraAttrs.addProperty(EXTRA_DUAL_SCHEME, dualScheme)
        contentValues.put(COLUMN_STRING_EXTRA_ATTRIBUTES, Gson().toJson(extraAttrs))

        elementController.updateElement(elementId!!, contentValues)
    }

    override fun updatePage() {
        if (visibilityToggleButtonPage != null) {
            centralXNumberSeekbar!!.setValueWithNoCallBack(getElementCentralX())
            centralYNumberSeekbar!!.setValueWithNoCallBack(getElementCentralY())
            updateTargetSummaryText()
        }
    }

    override fun getCrownInspectorTitle(): String {
        return context.getString(R.string.crown_visibility_toggle_title)
    }

    override fun getCrownDisplayName(): String {
        return text?.trim().orEmpty()
    }

    /** element_value 重新序列化 */
    private fun rebuildValue() {
        val builder = StringBuilder(ID_SENTINEL)
        for (id in targetElementIds) {
            builder.append(',').append(id)
        }
        if (dualScheme && schemeBIds.isNotEmpty()) {
            builder.append(';').append(ID_SENTINEL)
            for (id in schemeBIds) {
                builder.append(',').append(id)
            }
        }
        value = builder.toString()
    }

    /** 本按键此刻是否正在隐藏该按键；其它显隐控制方（智能隐藏）据此避让。 */
    fun hidesElement(element: Element): Boolean {
        if (elementController.getMode() !== ElementController.Mode.Normal) {
            return false
        }
        if (dualScheme) {
            val hiddenGroup = if (schemeAActive) schemeBList else targetElementList
            return hiddenGroup.contains(element)
        }
        return targetsHidden && controlledElements().contains(element)
    }

    private fun showTargetSelectionDialog(dualPartB: Boolean) {
        val candidates = candidateElements()
        CrownTargetPicker.show(
                context,
                candidates,
                if (dualPartB) schemeBIds.toSet() else targetElementIds.toSet(),
                { element -> CrownTargetPicker.describe(element, context) },
                { pickedIds -> applyPickedTargets(dualPartB, pickedIds, candidates) },
                { screenPick ->
                    elementController.startScreenSelection(screenPick) { picked ->
                        applyPickedTargets(dualPartB, picked, candidates)
                        // 屏幕点选完回到列表，方便核对后按确定
                        showTargetSelectionDialog(dualPartB)
                    }
                },
                excludeState = excludeMode,
                onExcludeChanged = { exclude ->
                    // 包含/排除在选按键面板右上角切换，跟着列表一起保存
                    excludeMode = exclude
                    save()
                    updateTargetVisibility()
                    updateTargetSummaryText()
                },
                excludeLabelRes = R.string.crown_visibility_toggle_exclude_mode
        )
    }

    private fun applyPickedTargets(dualPartB: Boolean, pickedIds: Set<Long>, candidates: List<Element>) {
        val thisIds = if (dualPartB) schemeBIds else targetElementIds
        val otherIds = if (dualPartB) targetElementIds else schemeBIds
        thisIds.clear()
        thisIds.addAll(pickedIds)
        // 同一个按键不能同时属于两套方案，否则两次按下会互相打架
        otherIds.removeAll(pickedIds)
        refreshLinkedElements(candidates)
        rebuildValue()
        save()
        updateTargetVisibility()
        updateTargetSummaryText()
    }

    private fun refreshLinkedElements(candidates: List<Element>) {
        targetElementList.clear()
        schemeBList.clear()
        for (element in candidates) {
            val id = element.elementId ?: continue
            if (targetElementIds.contains(id)) {
                targetElementList.add(element)
            }
            if (schemeBIds.contains(id)) {
                schemeBList.add(element)
            }
        }
    }

    override fun getInfoPage(): SuperPageLayout {
        if (visibilityToggleButtonPage == null) {
            visibilityToggleButtonPage = LayoutInflater.from(context)
                    .inflate(R.layout.page_visibility_toggle_button_clean, null) as SuperPageLayout
            centralXNumberSeekbar = visibilityToggleButtonPage!!.findViewById(R.id.page_visibility_toggle_button_central_x)
            centralYNumberSeekbar = visibilityToggleButtonPage!!.findViewById(R.id.page_visibility_toggle_button_central_y)
            targetSummaryView = visibilityToggleButtonPage!!.findViewById(R.id.page_visibility_toggle_button_target_summary)
        }

        val page = visibilityToggleButtonPage!!
        val centralXBar = centralXNumberSeekbar!!
        val centralYBar = centralYNumberSeekbar!!

        val widthNumberSeekbar = page.findViewById<NumberSeekbar>(R.id.page_visibility_toggle_button_width)
        val heightNumberSeekbar = page.findViewById<NumberSeekbar>(R.id.page_visibility_toggle_button_height)
        val sizeNumberSeekbar = page.findViewById<NumberSeekbar>(R.id.page_visibility_toggle_button_size)
        val radiusNumberSeekbar = page.findViewById<NumberSeekbar>(R.id.page_visibility_toggle_button_radius)
        val thickNumberSeekbar = page.findViewById<NumberSeekbar>(R.id.page_visibility_toggle_button_thick)
        val layerNumberSeekbar = page.findViewById<NumberSeekbar>(R.id.page_visibility_toggle_button_layer)
        val textSizeNumberSeekbar = page.findViewById<NumberSeekbar>(R.id.page_visibility_toggle_button_text_size)
        val textElementEditText = page.findViewById<ElementEditText>(R.id.page_visibility_toggle_button_text)
        val hiddenTextElementEditText = page.findViewById<ElementEditText>(R.id.page_visibility_toggle_button_hidden_text)
        val selectTargetButton = page.findViewById<LinearLayout>(R.id.page_visibility_toggle_button_select_target)
        val normalColorElementEditText = page.findViewById<ElementEditText>(R.id.page_visibility_toggle_button_normal_color)
        val pressedColorElementEditText = page.findViewById<ElementEditText>(R.id.page_visibility_toggle_button_pressed_color)
        val backgroundColorElementEditText = page.findViewById<ElementEditText>(R.id.page_visibility_toggle_button_background_color)
        val normalTextColorElementEditText = page.findViewById<ElementEditText>(R.id.page_visibility_toggle_button_normal_text_color)
        val pressedTextColorElementEditText = page.findViewById<ElementEditText>(R.id.page_visibility_toggle_button_pressed_text_color)
        val copyButton = page.findViewById<Button>(R.id.page_visibility_toggle_button_copy)
        val deleteButton = page.findViewById<Button>(R.id.page_visibility_toggle_button_delete)

        textElementEditText.setTextWithNoTextChangedCallBack(text ?: "")
        textElementEditText.setOnTextChangedListener(object : ElementEditText.OnTextChangedListener {
            override fun textChanged(text: String) {
                setElementText(text)
                save()
            }
        })

        hiddenTextElementEditText.setTextWithNoTextChangedCallBack(hiddenText)
        hiddenTextElementEditText.setOnTextChangedListener(object : ElementEditText.OnTextChangedListener {
            override fun textChanged(text: String) {
                setElementHiddenText(text)
                save()
            }
        })

        val dualSchemeSwitch = page.findViewById<AppSwitchView>(R.id.page_visibility_toggle_button_dual_scheme)
        val selectTargetButtonB = page.findViewById<LinearLayout>(R.id.page_visibility_toggle_button_select_target_b)
        val selectTargetLabel = page.findViewById<TextView>(R.id.page_visibility_toggle_button_select_target_label)

        fun refreshSelectionUi() {
            selectTargetLabel.text = context.getString(
                    if (dualScheme) R.string.crown_visibility_toggle_select_target_a
                    else R.string.crown_visibility_toggle_select_target)
            selectTargetButtonB.visibility = if (dualScheme) View.VISIBLE else View.GONE
        }

        dualSchemeSwitch.isChecked = dualScheme
        AppSwitchStyle.apply(dualSchemeSwitch)
        dualSchemeSwitch.setOnCheckedChangeListener { _, isChecked ->
            dualScheme = isChecked
            schemeAActive = true
            save()
            refreshSelectionUi()
            updateTargetVisibility()
        }
        refreshSelectionUi()

        selectTargetButtonB.setOnClickListener {
            showTargetSelectionDialog(true)
        }

        selectTargetButton.setOnClickListener {
            showTargetSelectionDialog(false)
        }
        updateTargetSummaryText()

        centralXBar.setProgressMin(centralXMin)
        centralXBar.setProgressMax(centralXMax)
        centralXBar.setValueWithNoCallBack(getElementCentralX())
        centralXBar.setOnNumberSeekbarChangeListener(object : NumberSeekbar.OnNumberSeekbarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                setElementCentralX(progress)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                save()
            }
        })

        centralYBar.setProgressMin(centralYMin)
        centralYBar.setProgressMax(centralYMax)
        centralYBar.setValueWithNoCallBack(getElementCentralY())
        centralYBar.setOnNumberSeekbarChangeListener(object : NumberSeekbar.OnNumberSeekbarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                setElementCentralY(progress)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                save()
            }
        })

        widthNumberSeekbar.setProgressMax(widthMax)
        widthNumberSeekbar.setProgressMin(widthMin)
        widthNumberSeekbar.setValueWithNoCallBack(getElementWidth())
        widthNumberSeekbar.setOnNumberSeekbarChangeListener(object : NumberSeekbar.OnNumberSeekbarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                setElementWidth(progress)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                radiusNumberSeekbar.setProgressMax(Math.min(getElementWidth(), getElementHeight()) / 2)
                sizeNumberSeekbar.setValueWithNoCallBack(min(getElementWidth(), getElementHeight()))
                save()
            }
        })

        // 「大小」滑条：等比缩放宽、高与圆角（默认圆形按钮）
        sizeNumberSeekbar.setProgressMin(widthMin)
        sizeNumberSeekbar.setProgressMax(min(widthMax, heightMax))
        sizeNumberSeekbar.setValueWithNoCallBack(min(getElementWidth(), getElementHeight()))
        sizeNumberSeekbar.setOnNumberSeekbarChangeListener(object : NumberSeekbar.OnNumberSeekbarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                setElementSize(progress)
                widthNumberSeekbar.setValueWithNoCallBack(getElementWidth())
                heightNumberSeekbar.setValueWithNoCallBack(getElementHeight())
                radiusNumberSeekbar.setProgressMax(Math.min(getElementWidth(), getElementHeight()) / 2)
                radiusNumberSeekbar.setValueWithNoCallBack(radius)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                save()
            }
        })

        heightNumberSeekbar.setProgressMax(heightMax)
        heightNumberSeekbar.setProgressMin(heightMin)
        heightNumberSeekbar.setValueWithNoCallBack(getElementHeight())
        heightNumberSeekbar.setOnNumberSeekbarChangeListener(object : NumberSeekbar.OnNumberSeekbarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                setElementHeight(progress)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                radiusNumberSeekbar.setProgressMax(Math.min(getElementWidth(), getElementHeight()) / 2)
                sizeNumberSeekbar.setValueWithNoCallBack(min(getElementWidth(), getElementHeight()))
                save()
            }
        })

        radiusNumberSeekbar.setProgressMax(Math.min(getElementWidth(), getElementHeight()) / 2)
        radiusNumberSeekbar.setValueWithNoCallBack(radius)
        radiusNumberSeekbar.setOnNumberSeekbarChangeListener(object : NumberSeekbar.OnNumberSeekbarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                setElementRadius(progress)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                save()
            }
        })

        thickNumberSeekbar.setValueWithNoCallBack(thick)
        thickNumberSeekbar.setOnNumberSeekbarChangeListener(object : NumberSeekbar.OnNumberSeekbarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                setElementThick(progress)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                save()
            }
        })

        layerNumberSeekbar.setValueWithNoCallBack(layer)
        layerNumberSeekbar.setOnNumberSeekbarChangeListener(object : NumberSeekbar.OnNumberSeekbarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                setElementLayer(layerNumberSeekbar.value)
                save()
            }
        })

        textSizeNumberSeekbar.setProgressMin(10)
        textSizeNumberSeekbar.setProgressMax(150)
        textSizeNumberSeekbar.setValueWithNoCallBack(textSizePercent)
        textSizeNumberSeekbar.setOnNumberSeekbarChangeListener(object : NumberSeekbar.OnNumberSeekbarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                setElementTextSizePercent(progress)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                save()
            }
        })

        CrownColorPickerBinder.bind(this, normalColorElementEditText, { this.normalColor }, this::setElementNormalColor)
        CrownColorPickerBinder.bind(this, pressedColorElementEditText, { this.pressedColor }, this::setElementPressedColor)
        CrownColorPickerBinder.bind(this, backgroundColorElementEditText, { this.backgroundColor }, this::setElementBackgroundColor)
        CrownColorPickerBinder.bind(this, normalTextColorElementEditText, { this.normalTextColor }, this::setElementNormalTextColor)
        CrownColorPickerBinder.bind(this, pressedTextColorElementEditText, { this.pressedTextColor }, this::setElementPressedTextColor)

        copyButton.setOnClickListener(object : OnClickListener {
            override fun onClick(v: View) {
                val contentValues = ContentValues()
                contentValues.put(COLUMN_INT_ELEMENT_TYPE, ELEMENT_TYPE_VISIBILITY_TOGGLE_BUTTON)
                contentValues.put(COLUMN_STRING_ELEMENT_TEXT, text)
                contentValues.put(COLUMN_STRING_ELEMENT_MIDDLE_VALUE, hiddenText)
                contentValues.put(COLUMN_STRING_ELEMENT_VALUE, value)
                contentValues.put(COLUMN_INT_ELEMENT_WIDTH, getElementWidth())
                contentValues.put(COLUMN_INT_ELEMENT_HEIGHT, getElementHeight())
                contentValues.put(COLUMN_INT_ELEMENT_LAYER, layer)
                contentValues.put(COLUMN_INT_ELEMENT_CENTRAL_X,
                        Math.max(Math.min(getElementCentralX() + getElementWidth(), centralXMax), centralXMin))
                contentValues.put(COLUMN_INT_ELEMENT_CENTRAL_Y, getElementCentralY())
                contentValues.put(COLUMN_INT_ELEMENT_RADIUS, radius)
                contentValues.put(COLUMN_INT_ELEMENT_THICK, thick)
                contentValues.put(COLUMN_INT_ELEMENT_NORMAL_COLOR, normalColor)
                contentValues.put(COLUMN_INT_ELEMENT_PRESSED_COLOR, pressedColor)
                contentValues.put(COLUMN_INT_ELEMENT_BACKGROUND_COLOR, backgroundColor)
                contentValues.put(COLUMN_INT_ELEMENT_NORMAL_TEXT_COLOR, normalTextColor)
                contentValues.put(COLUMN_INT_ELEMENT_PRESSED_TEXT_COLOR, pressedTextColor)
                contentValues.put(COLUMN_INT_ELEMENT_TEXT_SIZE_PERCENT, textSizePercent)

                val extraAttrs = JsonObject()
                extraAttrs.addProperty(EXTRA_EXCLUDE_MODE, excludeMode)
                contentValues.put(COLUMN_STRING_EXTRA_ATTRIBUTES, Gson().toJson(extraAttrs))
                elementController.addElement(contentValues)
            }
        })

        deleteButton.setOnClickListener(object : OnClickListener {
            override fun onClick(v: View) {
                elementController.toggleInfoPage(page)
                elementController.deleteElement(this@VisibilityToggleButton)
            }
        })

        return page
    }

    private fun setElementText(text: String?) {
        this.text = text
        invalidate()
    }

    private fun setElementHiddenText(hiddenText: String) {
        this.hiddenText = hiddenText
        invalidate()
    }

    private fun setElementRadius(radius: Int) {
        this.radius = radius
        invalidate()
    }

    /** 等比设置大小：宽、高与圆角按同一比例缩放（圆形按键缩放后仍是正圆） */
    private fun setElementSize(size: Int) {
        val baseSize = min(getElementWidth(), getElementHeight())
        if (baseSize <= 0) {
            return
        }
        val scale = size.toFloat() / baseSize
        setElementWidth((getElementWidth() * scale).roundToInt())
        setElementHeight((getElementHeight() * scale).roundToInt())
        setElementRadius((radius * scale).roundToInt())
        invalidate()
    }

    private fun setElementThick(thick: Int) {
        this.thick = thick
        invalidate()
    }

    private fun setElementNormalColor(normalColor: Int) {
        this.normalColor = normalColor
        invalidate()
    }

    private fun setElementPressedColor(pressedColor: Int) {
        this.pressedColor = pressedColor
        invalidate()
    }

    private fun setElementBackgroundColor(backgroundColor: Int) {
        this.backgroundColor = backgroundColor
        invalidate()
    }

    private fun setElementNormalTextColor(normalTextColor: Int) {
        this.normalTextColor = normalTextColor
        invalidate()
    }

    private fun setElementPressedTextColor(pressedTextColor: Int) {
        this.pressedTextColor = pressedTextColor
        invalidate()
    }

    private fun setElementTextSizePercent(textSizePercent: Int) {
        this.textSizePercent = textSizePercent
        invalidate()
    }
}
