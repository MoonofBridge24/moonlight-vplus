//皇冠智能隐藏配置的持久化
package com.limelight.binding.input.advance_setting.element

import android.content.Context

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * 智能隐藏的配置：是否启用、包含/排除模式、受控按键 ID 列表。
 * 这些是「配置项」而不是按键的运行状态，所以放在 SharedPreferences 里按配置文件 ID 保存。
 */
class SmartHideSettings(context: Context) {

    data class State(
        val enabled: Boolean = false,
        val excludeMode: Boolean = false,
        val targetIds: List<Long> = emptyList()
    )

    private val preferences =
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun load(configId: Long): State {
        val raw = preferences.getString(key(configId), null) ?: return State()
        return try {
            val json = JsonParser.parseString(raw).asJsonObject
            val idArray = json.getAsJsonArray(KEY_TARGET_IDS)
            val ids = ArrayList<Long>(idArray?.size() ?: 0)
            if (idArray != null) {
                for (item in idArray) {
                    val id = item.takeIf { it.isJsonPrimitive }?.asLong ?: continue
                    if (id != ID_SENTINEL) {
                        ids.add(id)
                    }
                }
            }
            State(
                    enabled = json.get(KEY_ENABLED)?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false,
                    excludeMode = json.get(KEY_EXCLUDE_MODE)?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false,
                    targetIds = ids
            )
        } catch (e: Exception) {
            State()
        }
    }

    fun save(configId: Long, state: State) {
        val idArray = JsonArray()
        for (id in state.targetIds) {
            idArray.add(id)
        }
        val json = JsonObject()
        json.addProperty(KEY_ENABLED, state.enabled)
        json.addProperty(KEY_EXCLUDE_MODE, state.excludeMode)
        json.add(KEY_TARGET_IDS, idArray)
        preferences.edit().putString(key(configId), json.toString()).apply()
    }

    private fun key(configId: Long): String = "$KEY_PREFIX$configId"

    private companion object {
        const val PREF_NAME = "crown_smart_hide"
        const val KEY_PREFIX = "config_"
        const val KEY_ENABLED = "enabled"
        const val KEY_EXCLUDE_MODE = "excludeMode"
        const val KEY_TARGET_IDS = "targetIds"
        const val ID_SENTINEL = -1L
    }
}
