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
        } catch (e: Exception) {
            // 兼容旧数据或被手工改坏的 extra_attributes
            excludeMode = false
        }
    }

    private fun parseTargetIds(rawValue: String?) {
        targetElementIds.clear()
        val raw = rawValue?.takeIf { it.isNotEmpty() } ?: return
        for (segment in raw.split(",")) {
            val id = segment.trim().toLongOrNull() ?: continue
            if (id == -1L) {
                continue
            }
            if (!targetElementIds.contains(id)) {
                targetElementIds.add(id)
            }
        }
    }

    /**
     * 在 ElementController.loadAllElement 的第二阶段调用：此时所有按键都已创建完毕。
     */
    fun linkTargetElements(allElements: List<Element>) {
        targetElementList.clear()
        if (targetElementIds.isEmpty()) {
            return
        }
        val elementMap = HashMap<Long, Element>()
        for (element in allElements) {
            val id = element.elementId ?: continue
            elementMap[id] = element
        }
        for (id in targetElementIds) {
            val target = elementMap[id] ?: continue
            if (target === this) {
                continue
            }
            targetElementList.add(target)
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

    private fun updateTargetSummaryText() {
        val summaryView = targetSummaryView ?: return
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

        val currentText = if (targetsHidden) {
            if (hiddenText.isEmpty()) text ?: "" else hiddenText
        } else {
            text ?: ""
        }

        val textSize = getPercent(elementHeight.toFloat(), textSizePercent.toFloat())
        paintText.textSize = textSize
        paintText.setColor(if (targetsHidden) pressedTextColor else normalTextColor)
        paintBorder.strokeWidth = thick.toFloat()
        paintBorder.setColor(if (targetsHidden) pressedColor else normalColor)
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
        val icon = if (targetsHidden) loadHiddenIcon() else loadShownIcon()
        val inset = min(elementWidth, elementHeight) * 0.22f
        icon.setBounds(inset.toInt(), inset.toInt(),
                (elementWidth - inset).toInt(), (elementHeight - inset).toInt())
        icon.setTint(if (targetsHidden) pressedTextColor else normalTextColor)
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
            targetsHidden = !targetsHidden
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

    /** element_value 重新序列化 */
    private fun rebuildValue() {
        val builder = StringBuilder(ID_SENTINEL)
        for (id in targetElementIds) {
            builder.append(',').append(id)
        }
        value = builder.toString()
    }

    /** 本按键此刻是否正在隐藏该按键；其它显隐控制方（智能隐藏）据此避让。 */
    fun hidesElement(element: Element): Boolean {
        return targetsHidden &&
                elementController.getMode() === ElementController.Mode.Normal &&
                controlledElements().contains(element)
    }

    private fun showTargetSelectionDialog() {
        val candidates = candidateElements()
        CrownTargetPicker.show(
                context,
                candidates,
                targetElementIds.toSet(),
                { element -> CrownTargetPicker.describe(element, context) }
        ) { pickedIds ->
            targetElementIds.clear()
            targetElementIds.addAll(pickedIds)
            targetElementList.clear()
            for (element in candidates) {
                val id = element.elementId ?: continue
                if (pickedIds.contains(id)) {
                    targetElementList.add(element)
                }
            }
            rebuildValue()
            save()
            updateTargetVisibility()
            updateTargetSummaryText()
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
        val excludeModeSwitch = page.findViewById<AppSwitchView>(R.id.page_visibility_toggle_button_exclude_mode)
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

        excludeModeSwitch.isChecked = excludeMode
        AppSwitchStyle.apply(excludeModeSwitch)
        excludeModeSwitch.setOnCheckedChangeListener { _, isChecked ->
            excludeMode = isChecked
            save()
            updateTargetVisibility()
        }

        selectTargetButton.setOnClickListener {
            showTargetSelectionDialog()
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

    /** 等比设置大小：宽、高一起变，圆角取宽高较小值的一半（默认就是正圆） */
    private fun setElementSize(size: Int) {
        setElementWidth(size)
        setElementHeight(size)
        setElementRadius(min(getElementWidth(), getElementHeight()) / 2)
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
