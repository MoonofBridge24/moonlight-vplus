//皇冠智能隐藏配置的持久化
package com.limelight.binding.input.advance_setting.element

import android.content.Context

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * 智能隐藏的配置：是否启用 + 两张互斥的按键列表。
 *
 * 语义（被控端光标可见 = 鼠标解锁，光标不可见 = 鼠标锁定）：
 *  - hideWhenUnlockedIds（面板里叫「鼠标解锁时隐藏」）：解锁时藏、锁定时显示，适合攻击键这类只在视角里用的按键。
 *  - hideWhenLockedIds（面板里叫「鼠标解锁时显示」）：解锁时显示、锁定时藏，适合背包快捷键这类只在菜单里用的按键。
 *  - 两张列表里的按键各按自己的规则走；**两张都不在的按键完全不参与智能隐藏**（例如 ESC）。
 *  - 每张列表自带「包含/排除」解释（exclude）：
 *      包含列表 = 藏在列表里的按键；排除列表 = 藏列表之外的按键（另一张列表里的按键仍归那张列表管）。
 *
 * 两张列表互斥：同一个按键只能属于一张，命中时会从另一张里移出（见 ElementController）。
 *
 * 这些是「配置项」而不是按键的运行状态，所以放在 SharedPreferences 里按配置文件 ID 保存。
 */
class SmartHideSettings(context: Context) {

    data class State(
        val enabled: Boolean = false,
        /** 「鼠标解锁时隐藏」列表：解锁时隐藏、锁定时显示 */
        val hideWhenUnlockedIds: List<Long> = emptyList(),
        /** 「鼠标解锁时显示」列表：锁定时隐藏、解锁时显示 */
        val hideWhenLockedIds: List<Long> = emptyList(),
        /** true = 排除列表：列表外的按键才隐藏 */
        val hideWhenUnlockedExclude: Boolean = false,
        /** true = 排除列表：列表外的按键才隐藏 */
        val hideWhenLockedExclude: Boolean = false
    )

    private val preferences =
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun load(configId: Long): State {
        val raw = preferences.getString(key(configId), null) ?: return State()
        return try {
            parseState(raw)
        } catch (e: Exception) {
            State()
        }
    }

    fun save(configId: Long, state: State) {
        preferences.edit().putString(key(configId), encodeState(state)).apply()
    }

    /** 导出成一段 JSON，随王冠配置一起走；按键 ID 仍是本配置里的原始 ID，由导入方重映射。 */
    fun exportState(configId: Long): String = encodeState(load(configId))

    /**
     * 从导出的 JSON 恢复：按键 ID 按导入时的新旧映射重定向，映射不到的条目直接丢弃。
     * merge 为 true 时与现有条目合并，用于把分享包并进已有配置；此时保留现有配置的包含/排除解释。
     */
    fun importState(configId: Long, raw: String?, idMapping: Map<Long, Long>, merge: Boolean = false) {
        if (raw.isNullOrEmpty()) return
        val imported = try {
            parseState(raw)
        } catch (e: Exception) {
            return
        }
        val hideUnlockedIds = imported.hideWhenUnlockedIds.mapNotNull { idMapping[it] }
        val hideLockedIds = imported.hideWhenLockedIds.mapNotNull { idMapping[it] }
        if (!merge) {
            save(configId, imported.copy(
                    hideWhenUnlockedIds = hideUnlockedIds,
                    hideWhenLockedIds = hideLockedIds))
            return
        }
        val current = load(configId)
        save(
                configId,
                current.copy(
                        enabled = current.enabled || imported.enabled,
                        hideWhenUnlockedIds = (current.hideWhenUnlockedIds + hideUnlockedIds).distinct(),
                        hideWhenLockedIds = (current.hideWhenLockedIds + hideLockedIds).distinct(),
                        hideWhenUnlockedExclude = current.hideWhenUnlockedExclude || imported.hideWhenUnlockedExclude,
                        hideWhenLockedExclude = current.hideWhenLockedExclude || imported.hideWhenLockedExclude
                ).withoutOverlap()
        )
    }

    private fun encodeState(state: State): String {
        val json = JsonObject()
        json.addProperty(KEY_ENABLED, state.enabled)
        json.add(KEY_HIDE_WHEN_UNLOCKED_IDS, toArray(state.hideWhenUnlockedIds))
        json.add(KEY_HIDE_WHEN_LOCKED_IDS, toArray(state.hideWhenLockedIds))
        json.addProperty(KEY_HIDE_WHEN_UNLOCKED_EXCLUDE, state.hideWhenUnlockedExclude)
        json.addProperty(KEY_HIDE_WHEN_LOCKED_EXCLUDE, state.hideWhenLockedExclude)
        return json.toString()
    }

    private fun parseState(raw: String): State {
        val json = JsonParser.parseString(raw).asJsonObject
        val enabled = json.get(KEY_ENABLED)?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false
        if (json.has(KEY_HIDE_WHEN_UNLOCKED_IDS) || json.has(KEY_HIDE_WHEN_LOCKED_IDS)) {
            return State(
                    enabled = enabled,
                    hideWhenUnlockedIds = readIds(json, KEY_HIDE_WHEN_UNLOCKED_IDS),
                    hideWhenLockedIds = readIds(json, KEY_HIDE_WHEN_LOCKED_IDS),
                    hideWhenUnlockedExclude = readBoolean(json, KEY_HIDE_WHEN_UNLOCKED_EXCLUDE),
                    hideWhenLockedExclude = readBoolean(json, KEY_HIDE_WHEN_LOCKED_EXCLUDE)
            ).withoutOverlap()
        }
        // 过渡版本只有一个模式开关 + 一组列表：按当时的模式还原到对应的那张列表
        if (json.has(KEY_INTERIM_IDS)) {
            val ids = readIds(json, KEY_INTERIM_IDS)
            val exclude = readBoolean(json, KEY_INTERIM_EXCLUDE)
            return if (readBoolean(json, KEY_INTERIM_HIDE_WHEN_UNLOCKED, default = true)) {
                State(enabled = enabled, hideWhenUnlockedIds = ids, hideWhenUnlockedExclude = exclude)
            } else {
                State(enabled = enabled, hideWhenLockedIds = ids, hideWhenLockedExclude = exclude)
            }
        }
        // 旧版本：lockedIds = 「锁定时显示」= 解锁时隐藏；unlockedIds = 「解锁时显示」= 锁定时隐藏
        val legacyLockedIds = readIds(json, KEY_LEGACY_LOCKED_IDS)
        val legacyUnlockedIds = readIds(json, KEY_LEGACY_UNLOCKED_IDS)
        if (legacyLockedIds.isNotEmpty() || legacyUnlockedIds.isNotEmpty()) {
            return State(
                    enabled = enabled,
                    hideWhenUnlockedIds = legacyLockedIds,
                    hideWhenLockedIds = legacyUnlockedIds,
                    hideWhenUnlockedExclude = readBoolean(json, KEY_LEGACY_LOCKED_EXCLUDE),
                    hideWhenLockedExclude = readBoolean(json, KEY_LEGACY_UNLOCKED_EXCLUDE)
            ).withoutOverlap()
        }
        // 更早的版本只有一张 targetIds，当时的语义是「被控端鼠标解锁时隐藏」
        return State(enabled = enabled, hideWhenUnlockedIds = readIds(json, KEY_LEGACY_TARGET_IDS))
    }

    /** 复制配置时同步复制智能隐藏设置，列表里的按键 ID 按复制后的新 ID 重定向。 */
    fun copy(fromConfigId: Long, toConfigId: Long, idMapping: Map<Long, Long>) {
        val state = load(fromConfigId)
        save(toConfigId, state.copy(
                hideWhenUnlockedIds = state.hideWhenUnlockedIds.mapNotNull { idMapping[it] },
                hideWhenLockedIds = state.hideWhenLockedIds.mapNotNull { idMapping[it] }))
    }

    /** 两张列表互斥：重叠的按键交给「鼠标解锁时隐藏」那张，另一张里剔除。 */
    private fun State.withoutOverlap(): State {
        if (hideWhenLockedIds.isEmpty() || hideWhenUnlockedIds.isEmpty()) return this
        val overlap = hideWhenUnlockedIds.toSet()
        if (hideWhenLockedIds.none { it in overlap }) return this
        return copy(hideWhenLockedIds = hideWhenLockedIds.filterNot { it in overlap })
    }

    private fun readIds(json: JsonObject, key: String): List<Long> {
        val array = json.getAsJsonArray(key) ?: return emptyList()
        val ids = ArrayList<Long>(array.size())
        for (item in array) {
            val id = item.takeIf { it.isJsonPrimitive }?.asLong ?: continue
            if (id != ID_SENTINEL) {
                ids.add(id)
            }
        }
        return ids
    }

    private fun readBoolean(json: JsonObject, key: String, default: Boolean = false): Boolean =
            json.get(key)?.takeIf { it.isJsonPrimitive }?.asBoolean ?: default

    private fun toArray(ids: List<Long>): JsonArray {
        val array = JsonArray()
        for (id in ids) {
            array.add(id)
        }
        return array
    }

    private fun key(configId: Long): String = "$KEY_PREFIX$configId"

    private companion object {
        const val PREF_NAME = "crown_smart_hide"
        const val KEY_PREFIX = "config_"
        const val KEY_ENABLED = "enabled"
        const val KEY_HIDE_WHEN_UNLOCKED_IDS = "hideWhenUnlockedIds"
        const val KEY_HIDE_WHEN_LOCKED_IDS = "hideWhenLockedIds"
        const val KEY_HIDE_WHEN_UNLOCKED_EXCLUDE = "hideWhenUnlockedExclude"
        const val KEY_HIDE_WHEN_LOCKED_EXCLUDE = "hideWhenLockedExclude"
        const val KEY_INTERIM_IDS = "ids"
        const val KEY_INTERIM_EXCLUDE = "exclude"
        const val KEY_INTERIM_HIDE_WHEN_UNLOCKED = "hideWhenUnlocked"
        const val KEY_LEGACY_LOCKED_IDS = "lockedIds"
        const val KEY_LEGACY_UNLOCKED_IDS = "unlockedIds"
        const val KEY_LEGACY_LOCKED_EXCLUDE = "lockedExclude"
        const val KEY_LEGACY_UNLOCKED_EXCLUDE = "unlockedExclude"
        const val KEY_LEGACY_TARGET_IDS = "targetIds"
        const val ID_SENTINEL = -1L
    }
}
