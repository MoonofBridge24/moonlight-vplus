//皇冠智能隐藏配置的持久化
package com.limelight.binding.input.advance_setting.element

import android.content.Context

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * 智能隐藏的配置：是否启用、一组按键 ID、这组按键按「包含列表」还是「排除列表」解释，
 * 以及鼠标解锁时这组按键是显示还是隐藏（鼠标锁定时自动取反）。
 *
 * 语义（被控端光标可见 = 鼠标解锁，光标不可见 = 鼠标锁定）：
 *  - hideWhenUnlocked = false（鼠标解锁时显示）：解锁时选中的按键显示、其余隐藏；锁定时反过来。
 *  - hideWhenUnlocked = true（鼠标解锁时隐藏）：解锁时选中的按键隐藏、其余显示；锁定时反过来。
 *  - exclude = true（排除列表）：列表里的按键取上述结果的反面，
 *    也就是「鼠标解锁时显示」的排除列表 = 列表里的按键在解锁时隐藏。
 *
 * 无论是哪种组合，光标状态一变，两套可见性都整体互换，命中或没命中的按键都会被重新排布。
 *
 * 这些是「配置项」而不是按键的运行状态，所以放在 SharedPreferences 里按配置文件 ID 保存。
 */
class SmartHideSettings(context: Context) {

    data class State(
        val enabled: Boolean = false,
        /** 选中的按键；按 exclude 解释成包含列表或排除列表 */
        val ids: List<Long> = emptyList(),
        /** true = 排除列表：列表里的按键与「选中」的含义相反 */
        val exclude: Boolean = false,
        /** false = 鼠标解锁时显示（锁定时隐藏）；true = 鼠标解锁时隐藏（锁定时显示） */
        val hideWhenUnlocked: Boolean = true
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
     * merge 为 true 时与现有条目合并，用于把分享包并进已有配置；此时保留现有配置的显示/隐藏模式。
     */
    fun importState(configId: Long, raw: String?, idMapping: Map<Long, Long>, merge: Boolean = false) {
        if (raw.isNullOrEmpty()) return
        val imported = try {
            parseState(raw)
        } catch (e: Exception) {
            return
        }
        val ids = imported.ids.mapNotNull { idMapping[it] }
        if (!merge) {
            save(configId, imported.copy(ids = ids))
            return
        }
        val current = load(configId)
        save(
                configId,
                current.copy(
                        enabled = current.enabled || imported.enabled,
                        ids = (current.ids + ids).distinct(),
                        exclude = current.exclude || imported.exclude
                )
        )
    }

    private fun encodeState(state: State): String {
        val json = JsonObject()
        json.addProperty(KEY_ENABLED, state.enabled)
        json.add(KEY_IDS, toArray(state.ids))
        json.addProperty(KEY_EXCLUDE, state.exclude)
        json.addProperty(KEY_HIDE_WHEN_UNLOCKED, state.hideWhenUnlocked)
        return json.toString()
    }

    private fun parseState(raw: String): State {
        val json = JsonParser.parseString(raw).asJsonObject
        val enabled = json.get(KEY_ENABLED)?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false
        if (json.has(KEY_IDS)) {
            return State(
                    enabled = enabled,
                    ids = readIds(json, KEY_IDS),
                    exclude = readBoolean(json, KEY_EXCLUDE),
                    hideWhenUnlocked = readBoolean(json, KEY_HIDE_WHEN_UNLOCKED, default = true)
            )
        }
        // 旧版本存的是「锁定时显示 / 解锁时显示」两组列表，合并成一组：
        // 解锁组优先（hideWhenUnlocked = 旧的「解锁时隐藏」= unlockedExclude），
        // 否则用锁定组（锁定时显示 ⇒ 解锁时隐藏，即 hideWhenUnlocked = !lockedExclude）。
        val unlockedIds = readIds(json, KEY_LEGACY_UNLOCKED_IDS)
        if (unlockedIds.isNotEmpty()) {
            val unlockedExclude = readBoolean(json, KEY_LEGACY_UNLOCKED_EXCLUDE)
            return State(
                    enabled = enabled,
                    ids = unlockedIds,
                    exclude = unlockedExclude,
                    hideWhenUnlocked = unlockedExclude
            )
        }
        val lockedExclude = readBoolean(json, KEY_LEGACY_LOCKED_EXCLUDE)
        return State(
                enabled = enabled,
                ids = readIds(json, KEY_LEGACY_LOCKED_IDS).ifEmpty { readIds(json, KEY_LEGACY_TARGET_IDS) },
                exclude = lockedExclude,
                hideWhenUnlocked = !lockedExclude
        )
    }

    /** 复制配置时同步复制智能隐藏设置，列表里的按键 ID 按复制后的新 ID 重定向。 */
    fun copy(fromConfigId: Long, toConfigId: Long, idMapping: Map<Long, Long>) {
        val state = load(fromConfigId)
        save(toConfigId, state.copy(ids = state.ids.mapNotNull { idMapping[it] }))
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
        const val KEY_IDS = "ids"
        const val KEY_EXCLUDE = "exclude"
        const val KEY_HIDE_WHEN_UNLOCKED = "hideWhenUnlocked"
        const val KEY_LEGACY_LOCKED_IDS = "lockedIds"
        const val KEY_LEGACY_UNLOCKED_IDS = "unlockedIds"
        const val KEY_LEGACY_LOCKED_EXCLUDE = "lockedExclude"
        const val KEY_LEGACY_UNLOCKED_EXCLUDE = "unlockedExclude"
        const val KEY_LEGACY_TARGET_IDS = "targetIds"
        const val ID_SENTINEL = -1L
    }
}
