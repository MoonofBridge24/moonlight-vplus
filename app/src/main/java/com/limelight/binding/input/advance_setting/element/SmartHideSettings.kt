//皇冠智能隐藏配置的持久化
package com.limelight.binding.input.advance_setting.element

import android.content.Context

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * 智能隐藏的配置：是否启用，以及「锁定视角时显示」与「解锁时显示」两组按键 ID。
 *
 * 两组列表是互斥切换的方案：鼠标锁定时显示第一组、隐藏第二组；鼠标解锁时反过来。
 * 不在任何一组里的按键不受影响，所以可以同时做到「显示一部分、隐藏一部分」。
 *
 * 这些是「配置项」而不是按键的运行状态，所以放在 SharedPreferences 里按配置文件 ID 保存。
 */
class SmartHideSettings(context: Context) {

    data class State(
        val enabled: Boolean = false,
        /** 鼠标锁定视角（游戏中控制视角）时列表里的按键 */
        val lockedIds: List<Long> = emptyList(),
        /** 鼠标解锁（游戏中打开背包等）时列表里的按键 */
        val unlockedIds: List<Long> = emptyList(),
        /** 锁定组是否按排除列表解释：true = 列表里的隐藏、其余显示 */
        val lockedExclude: Boolean = false,
        /** 解锁组是否按排除列表解释：true = 列表里的隐藏、其余显示 */
        val unlockedExclude: Boolean = false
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
     * merge 为 true 时与现有条目合并，用于把分享包并进已有配置。
     */
    fun importState(configId: Long, raw: String?, idMapping: Map<Long, Long>, merge: Boolean = false) {
        if (raw.isNullOrEmpty()) return
        val imported = try {
            parseState(raw)
        } catch (e: Exception) {
            return
        }
        val lockedIds = imported.lockedIds.mapNotNull { idMapping[it] }
        val unlockedIds = imported.unlockedIds.mapNotNull { idMapping[it] }
        if (!merge) {
            save(configId, imported.copy(lockedIds = lockedIds, unlockedIds = unlockedIds))
            return
        }
        val current = load(configId)
        save(
                configId,
                current.copy(
                        enabled = current.enabled || imported.enabled,
                        lockedIds = (current.lockedIds + lockedIds).distinct(),
                        unlockedIds = (current.unlockedIds + unlockedIds).distinct(),
                        lockedExclude = current.lockedExclude || imported.lockedExclude,
                        unlockedExclude = current.unlockedExclude || imported.unlockedExclude
                )
        )
    }

    private fun encodeState(state: State): String {
        val json = JsonObject()
        json.addProperty(KEY_ENABLED, state.enabled)
        json.add(KEY_LOCKED_IDS, toArray(state.lockedIds))
        json.add(KEY_UNLOCKED_IDS, toArray(state.unlockedIds))
        json.addProperty(KEY_LOCKED_EXCLUDE, state.lockedExclude)
        json.addProperty(KEY_UNLOCKED_EXCLUDE, state.unlockedExclude)
        return json.toString()
    }

    private fun parseState(raw: String): State {
        val json = JsonParser.parseString(raw).asJsonObject
        // 旧版本只保存了一组 targetIds，按「锁定视角时显示」迁移
        val lockedIds = readIds(json, KEY_LOCKED_IDS)
                .ifEmpty { readIds(json, KEY_LEGACY_TARGET_IDS) }
        return State(
                enabled = json.get(KEY_ENABLED)?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false,
                lockedIds = lockedIds,
                unlockedIds = readIds(json, KEY_UNLOCKED_IDS),
                lockedExclude = json.get(KEY_LOCKED_EXCLUDE)
                        ?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false,
                unlockedExclude = json.get(KEY_UNLOCKED_EXCLUDE)
                        ?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false
        )
    }

    /** 复制配置时同步复制智能隐藏设置，列表里的按键 ID 按复制后的新 ID 重定向。 */
    fun copy(fromConfigId: Long, toConfigId: Long, idMapping: Map<Long, Long>) {
        val state = load(fromConfigId)
        save(
                toConfigId,
                state.copy(
                        lockedIds = state.lockedIds.mapNotNull { idMapping[it] },
                        unlockedIds = state.unlockedIds.mapNotNull { idMapping[it] }
                )
        )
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
        const val KEY_LOCKED_IDS = "lockedIds"
        const val KEY_UNLOCKED_IDS = "unlockedIds"
        const val KEY_LOCKED_EXCLUDE = "lockedExclude"
        const val KEY_UNLOCKED_EXCLUDE = "unlockedExclude"
        const val KEY_LEGACY_TARGET_IDS = "targetIds"
        const val ID_SENTINEL = -1L
    }
}
