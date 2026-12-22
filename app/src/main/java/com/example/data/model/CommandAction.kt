package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject

enum class ActionType {
    FLASHLIGHT,
    OPEN_APP,
    ALARM,
    TIMER,
    VOLUME,
    BATTERY,
    WEB_SEARCH,
    SETTINGS,
    UI_TYPE,
    UI_TAP,
    UI_SCROLL,
    UI_NAV,
    SCREEN_VISION,
    SANDBOX_SH,
    SANDBOX_JS,
    SANDBOX_FILE,
    AGENT_WAIT,
    NONE
}

enum class ActionStatus {
    IDLE,
    RUNNING,
    SUCCESS,
    FAILED
}

data class DeviceAction(
    val type: ActionType = ActionType.NONE,
    val title: String = "",
    val statusText: String = "",
    val status: ActionStatus = ActionStatus.SUCCESS,
    val iconKey: String = "",
    val detail: String = ""
)

object DeviceActionSerializer {
    fun toJson(actions: List<DeviceAction>): String {
        if (actions.isEmpty()) return ""
        return try {
            val arr = JSONArray()
            for (action in actions) {
                arr.put(JSONObject().apply {
                    put("type", action.type.name)
                    put("title", action.title)
                    put("statusText", action.statusText)
                    put("status", action.status.name)
                    put("iconKey", action.iconKey)
                    put("detail", action.detail)
                })
            }
            arr.toString()
        } catch (_: Exception) {
            ""
        }
    }

    fun fromJson(json: String): List<DeviceAction> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            val list = ArrayList<DeviceAction>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val type = try {
                    ActionType.valueOf(obj.optString("type", ActionType.NONE.name))
                } catch (_: Exception) {
                    ActionType.NONE
                }
                val status = try {
                    ActionStatus.valueOf(obj.optString("status", ActionStatus.SUCCESS.name))
                } catch (_: Exception) {
                    ActionStatus.SUCCESS
                }
                list.add(
                    DeviceAction(
                        type = type,
                        title = obj.optString("title"),
                        statusText = obj.optString("statusText"),
                        status = status,
                        iconKey = obj.optString("iconKey"),
                        detail = obj.optString("detail")
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }
}
