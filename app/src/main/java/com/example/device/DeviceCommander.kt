package com.example.device

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import com.example.data.model.ActionStatus
import com.example.data.model.ActionType
import com.example.data.model.DeviceAction
import com.example.localai.OmniSandboxEngine
import com.example.service.OmniAccessibilityService
import com.example.service.ScreenCaptureService
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale

class DeviceCommander(private val context: Context) {

    val approval = ActionApproval()
    var beforeUiAction: (() -> Unit)? = null

    private val cameraManager by lazy {
        context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    }

    private val audioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    companion object {
        var isFlashlightOn: Boolean = false
            private set

        /**
         * Splits compound Russian/English commands into clean ordered segments (supports 10-25+ commands).
         */
        fun splitClauses(input: String): List<String> {
            // Normalize numbered lists like "1. ... 2) ..." and newlines
            val normalized = input
                .replace(Regex("""\s*\n+\s*"""), "; ")
                .replace(Regex("""(?:^|\s)\d{1,2}[.)]\s+"""), "; ")
                .replace(Regex("""(?i)\s+(?:а\s+затем|а\s+потом|после\s+этого|а\s+также|затем|потом|после|далее)\s+"""), "; ")

            // Split on ", " and "; "
            val roughParts = normalized.split(Regex("""\s*[;,]\s*"""))
                .map { it.trim() }
                .filter { it.isNotBlank() }

            // Further split on " и " when the second half clearly starts with a device/UI verb
            val verbBoundaryRegex = Regex(
                """(?i)\s+и\s+(?=(?:включи|вруби|зажги|выключи|выруби|потуши|открой|запусти|поставь|заведи|засеки|сделай|прибавь|убавь|увеличь|уменьши|проверь|найди|поищи|погугли|напиши|введи|напечатай|нажми|кликни|тапни|прокрути|листай|свайпни|вернись|назад|домой|turn\s+on|turn\s+off|open|launch|set|tap|click|type|scroll)(?=\s|$|[,.!?]))"""
            )

            val finalClauses = mutableListOf<String>()
            for (part in roughParts) {
                val sub = part.split(verbBoundaryRegex).map { it.trim() }.filter { it.isNotBlank() }
                finalClauses.addAll(sub)
            }
            return finalClauses
        }
    }

    private fun isInformationalQuestion(lower: String): Boolean {
        val questionPrefixes = listOf(
            "что такое ", "почему ", "зачем ", "как работает ", "расскажи про ",
            "объясни ", "что значит ", "что на экране", "посмотри на экран",
            "что ты видишь", "опиши экран", "what is ", "why does ", "how does "
        )
        return questionPrefixes.any { lower.startsWith(it) }
    }

    private fun isScreenVisionQuery(lower: String): Boolean {
        val cues = listOf(
            "что на экране", "что ты видишь на экране", "посмотри экран",
            "посмотри на экран", "опиши экран", "прочитай с экрана",
            "прочитай экран", "what is on my screen", "look at my screen"
        )
        return cues.any { lower.contains(it) }
    }

    /**
     * Parses and executes 1 or 10+ sequential device commands in a single user prompt.
     * Supports numbered lists ("1. ... 2. ..."), commas, semicolons, newlines,
     * and connectors ("и", "затем", "потом", "после этого", "а также").
     */
    suspend fun tryExecuteMultiCommands(input: String): Pair<List<DeviceAction>, String>? {
        val trimmed = input.trim()
        if (trimmed.startsWith("сценарий ", true)) {
            val name = trimmed.substringAfter(' ').trim().trimEnd('.', '!', '?')
            val routine = com.example.hub.Hub(context).list().firstOrNull { it.title.equals(name, true) }
                ?: throw ActionDeclined("Нет сценария с таким названием.")
            val steps = runCatching { routine.select(getBatteryPercentage()) }
                .getOrElse { throw ActionDeclined("Невозможно проверить заряд.") }
            val actions = steps.map { line ->
                parseSingleClauseActionOnly(line, false)
                    ?: throw ActionDeclined("Не распознано: $line. Сценарий не запущен.")
            }
            val done = executeActionSequence(actions)
            return done to done.joinToString("\n") { it.title + " · " + it.statusText }
        }
        val lower = trimmed.lowercase(Locale.getDefault()).trimEnd('?', '!', '.')
        if (lower.isBlank() || isInformationalQuestion(lower) || isScreenVisionQuery(lower)) {
            return null
        }

        val segments = splitCommandClauses(trimmed)
        if (segments.size <= 1) {
            val single = tryExecuteSingleClause(trimmed, allowImplicitWrite = false) ?: return null
            return Pair(listOf(single.first), single.second)
        }

        val parsedActions = mutableListOf<DeviceAction>()
        var hadAppLaunchBefore = false

        for (seg in segments) {
            val parsed = parseSingleClauseActionOnly(seg, allowImplicitWrite = hadAppLaunchBefore)
                ?: return null // Mixed with conversational AI prompt -> let full AI handle it with all tags!
            if (parsed.type == ActionType.OPEN_APP || parsed.type == ActionType.SETTINGS) {
                hadAppLaunchBefore = true
            }
            parsedActions.add(parsed)
        }

        if (parsedActions.isEmpty()) return null

        val executed = executeActionSequence(parsedActions)
        val summary = buildString {
            append("Выполнено задач (${executed.size}): ")
            append(
                executed.joinToString("; ") { act ->
                    val statusIcon = if (act.status == ActionStatus.SUCCESS) "✓" else "✕"
                    "$statusIcon ${act.title} (${act.statusText})"
                }
            )
        }
        return Pair(executed, summary)
    }

    fun splitCommandClauses(input: String): List<String> = splitClauses(input)

    private suspend fun tryExecuteSingleClause(input: String, allowImplicitWrite: Boolean): Pair<DeviceAction, String>? {
        val planned = parseSingleClauseActionOnly(input, allowImplicitWrite) ?: return null
        val executed = executeActionSequence(listOf(planned)).single()
        if (executed.status == ActionStatus.FAILED) return executed to executed.statusText
        val speech = when (executed.type) {
            ActionType.FLASHLIGHT -> if (executed.status == ActionStatus.SUCCESS) {
                if (executed.detail == "ON") "Фонарик включён." else "Фонарик выключен."
            } else "Не удалось переключить фонарик."
            ActionType.BATTERY -> "Уровень заряда аккумулятора: ${executed.statusText}."
            ActionType.VOLUME -> "Громкость: ${executed.statusText}."
            ActionType.ALARM -> "Будильник установлен на ${executed.detail}."
            ActionType.TIMER -> "Таймер ${executed.statusText}."
            ActionType.UI_TYPE -> if (executed.status == ActionStatus.SUCCESS) "Текст введён: «${executed.detail.take(40)}»." else executed.statusText
            ActionType.UI_TAP -> if (executed.status == ActionStatus.SUCCESS) "Нажато: ${executed.title}." else executed.statusText
            ActionType.UI_SCROLL -> "Прокрутка: ${executed.statusText}."
            ActionType.UI_NAV -> "Навигация: ${executed.title}."
            else -> "${executed.title}: ${executed.statusText}."
        }
        return Pair(executed, speech)
    }

    private fun parseSingleClauseActionOnly(rawClause: String, allowImplicitWrite: Boolean): DeviceAction? {
        val lower = rawClause.trim()
            .lowercase(Locale.getDefault())
            .trimEnd('?', '!', '.')
        if (lower.isBlank() || isInformationalQuestion(lower)) return null

        // 1. Flashlight ON
        if (lower.contains("включи фонарик") || lower.contains("вруби фонарик") ||
            lower.contains("зажги фонарик") || lower.contains("включи фонарь") ||
            lower.contains("включи свет") || lower.contains("включи вспышк") ||
            lower == "фонарик" || lower.contains("turn on flashlight") || lower.contains("flashlight on")
        ) {
            return DeviceAction(ActionType.FLASHLIGHT, "Фонарик", "Включение", ActionStatus.IDLE, "flashlight", "ON")
        }

        // 2. Flashlight OFF
        if (lower.contains("выключи фонарик") || lower.contains("выруби фонарик") ||
            lower.contains("потуши фонарик") || lower.contains("выключи фонарь") ||
            lower.contains("выключи свет") || lower.contains("потуши свет") ||
            lower.contains("выключи вспышк") || lower.contains("turn off flashlight") || lower.contains("flashlight off")
        ) {
            return DeviceAction(ActionType.FLASHLIGHT, "Фонарик", "Выключение", ActionStatus.IDLE, "flashlight", "OFF")
        }

        // 3. UI Typing inside apps ("введи текст ...", "напечатай ...", "напиши в приложении ...")
        val explicitTypeMatch = Regex("""(?i)^(?:введи(?:\s+текст)?|напечатай|впиши|вставь(?:\s+текст)?|type)\s+(.+)$""").find(rawClause.trim())
        if (explicitTypeMatch != null) {
            val payload = explicitTypeMatch.groupValues[1].trim().trim('"', '«', '»')
            if (payload.isNotBlank()) {
                return DeviceAction(ActionType.UI_TYPE, "Ввод текста", payload.take(40), ActionStatus.IDLE, "edit", payload)
            }
        }
        val writeInAppMatch = Regex("""(?i)^(?:напиши|отправь\s+текст)\s+(?:в\s+(?:приложении|поле|поиск|чат|сообщение)|туда|на\s+экране)\s*:?\s*(.+)$""").find(rawClause.trim())
        if (writeInAppMatch != null) {
            val payload = writeInAppMatch.groupValues[1].trim().trim('"', '«', '»')
            if (payload.isNotBlank()) {
                return DeviceAction(ActionType.UI_TYPE, "Ввод текста", payload.take(40), ActionStatus.IDLE, "edit", payload)
            }
        }
        if (allowImplicitWrite) {
            val chainedWrite = Regex("""(?i)^напиши\s+(.+)$""").find(rawClause.trim())
            if (chainedWrite != null) {
                val payload = chainedWrite.groupValues[1].trim().trim('"', '«', '»')
                if (payload.isNotBlank()) {
                    return DeviceAction(ActionType.UI_TYPE, "Ввод текста", payload.take(40), ActionStatus.IDLE, "edit", payload)
                }
            }
        }

        // 4. UI Tap / Click ("нажми ...", "кликни ...", "тапни ...")
        val tapMatch = Regex("""(?i)^(?:нажми(?:\s+на)?|кликни(?:\s+по|\s+на)?|тапни(?:\s+по|\s+на)?|tap|click)\s+(.+)$""").find(rawClause.trim())
        if (tapMatch != null) {
            val target = tapMatch.groupValues[1].trim().trim('"', '«', '»')
            if (target.isNotBlank()) {
                return DeviceAction(ActionType.UI_TAP, "Нажатие: $target", target, ActionStatus.IDLE, "tap", target)
            }
        }

        // 5. UI Scroll ("прокрути вниз/вверх", "листай вниз/вверх")
        if (lower.contains("прокрути") || lower.contains("листай") || lower.contains("свайп") || lower.contains("scroll")) {
            val isUp = lower.contains("вверх") || lower.contains("наверх") || lower.contains("up")
            return DeviceAction(
                type = ActionType.UI_SCROLL,
                title = "Прокрутка",
                statusText = if (isUp) "Вверх" else "Вниз",
                status = ActionStatus.IDLE,
                iconKey = "scroll",
                detail = if (isUp) "UP" else "DOWN"
            )
        }

        // 6. Global System Nav ("назад", "домой", "недавние", "шторка")
        when {
            lower == "назад" || lower == "вернись назад" || lower == "шаг назад" ->
                return DeviceAction(ActionType.UI_NAV, "Назад", "Системная кнопка", ActionStatus.IDLE, "nav", "BACK")
            lower == "домой" || lower == "на главный экран" || lower == "сверни всё" ->
                return DeviceAction(ActionType.UI_NAV, "Домой", "Рабочий стол", ActionStatus.IDLE, "nav", "HOME")
            lower == "недавние" || lower == "недавние приложения" ->
                return DeviceAction(ActionType.UI_NAV, "Недавние", "Список приложений", ActionStatus.IDLE, "nav", "RECENTS")
            lower.contains("открой шторку") || lower.contains("покажи уведомления") ->
                return DeviceAction(ActionType.UI_NAV, "Уведомления", "Шторка", ActionStatus.IDLE, "nav", "NOTIFICATIONS")
        }

        // 7. Open YouTube
        if (lower.contains("ютуб") || lower.contains("youtube")) {
            if (lower.contains("открой") || lower.contains("запусти") || lower.contains("включи") ||
                lower.contains("open") || lower == "youtube" || lower == "ютуб"
            ) {
                return DeviceAction(ActionType.OPEN_APP, "YouTube", "Открытие", ActionStatus.IDLE, "youtube", "com.google.android.youtube")
            }
        }

        // 8. Open Telegram
        if (lower.contains("телеграм") || lower.contains("telegram") || lower == "тг" || lower.contains("открой тг")) {
            if (lower.contains("открой") || lower.contains("запусти") || lower.contains("open") ||
                lower == "телеграм" || lower == "telegram" || lower == "тг"
            ) {
                return DeviceAction(ActionType.OPEN_APP, "Telegram", "Открытие", ActionStatus.IDLE, "telegram", "Telegram")
            }
        }

        // 9. Open Camera
        if (lower.contains("открой камер") || lower.contains("включи камер") ||
            lower.contains("запусти камер") || lower.contains("сделай фото") ||
            lower.contains("сфоткай") || lower.contains("open camera")
        ) {
            return DeviceAction(ActionType.OPEN_APP, "Камера", "Открытие", ActionStatus.IDLE, "camera", "Camera")
        }

        // 10. Set Alarm
        if (lower.contains("будильник") || lower.contains("разбуди") || lower.contains("set alarm")) {
            val (hour, minute) = parseAlarmTime(lower)
            val formatted = "%02d:%02d".format(hour, minute)
            return DeviceAction(ActionType.ALARM, "Будильник", formatted, ActionStatus.IDLE, "alarm", formatted)
        }

        // 11. Set Timer
        if (lower.contains("таймер") || lower.contains("засеки") || lower.contains("set timer")) {
            val (totalSeconds, labelText) = parseTimerDuration(lower)
            return DeviceAction(ActionType.TIMER, "Таймер", labelText, ActionStatus.IDLE, "timer", "$totalSeconds")
        }

        // 12. Volume Control
        if (lower.contains("громкост") || lower.contains("звук") || lower.contains("громче") ||
            lower.contains("тише") || lower.contains("прибавь") || lower.contains("убавь") ||
            lower.contains("volume") || lower.contains("заглуши")
        ) {
            val explicitPct = Regex("""(\d{1,3})\s*%?""").find(lower)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 100)
            val targetPct = when {
                lower.contains("без звука") || lower.contains("выключи звук") || lower.contains("тишина") || lower.contains("заглуши") || explicitPct == 0 -> 0
                lower.contains("максимум") || lower.contains("на всю") || explicitPct == 100 -> 100
                explicitPct != null -> explicitPct
                lower.contains("громче") || lower.contains("прибавь") || lower.contains("увелич") || lower.contains("выше") ->
                    (getCurrentVolumePercent() + 20).coerceIn(0, 100)
                lower.contains("тише") || lower.contains("убавь") || lower.contains("уменьш") || lower.contains("ниже") ->
                    (getCurrentVolumePercent() - 20).coerceIn(0, 100)
                else -> 50
            }
            return DeviceAction(ActionType.VOLUME, "Громкость", "$targetPct%", ActionStatus.IDLE, "volume", targetPct.toString())
        }

        // 13. Battery status
        if (lower.contains("батаре") || lower.contains("заряд") || lower.contains("battery")) {
            return DeviceAction(ActionType.BATTERY, "Батарея", "Проверка", ActionStatus.IDLE, "battery", "")
        }

        // 14. Wi-Fi / Bluetooth / Display / Settings
        if (lower.contains("вайфай") || lower.contains("вай-фай") || lower.contains("wi-fi") || lower.contains("wifi")) {
            if (lower.contains("включи") || lower.contains("выключи") || lower.contains("открой") || lower.contains("настрой")) {
                return DeviceAction(ActionType.SETTINGS, "Wi-Fi", "Панель", ActionStatus.IDLE, "settings", "WIFI")
            }
        }
        if (lower.contains("блютуз") || lower.contains("bluetooth")) {
            if (lower.contains("включи") || lower.contains("выключи") || lower.contains("открой") || lower.contains("настрой")) {
                return DeviceAction(ActionType.SETTINGS, "Bluetooth", "Настройки", ActionStatus.IDLE, "settings", "BLUETOOTH")
            }
        }
        if (lower.contains("открой настройки") || lower.contains("настройки телефона") ||
            lower == "настройки" || lower.contains("open settings")
        ) {
            return DeviceAction(ActionType.SETTINGS, "Настройки", "Открытие", ActionStatus.IDLE, "settings", "SETTINGS")
        }

        // 15. Web search shortcuts
        val searchRegex = Regex("""^(?:пожалуйста\s+|можешь\s+)?(?:найди|поищи|погугли|поиск)\s+(.+)$""")
        val searchMatch = searchRegex.find(lower)
        if (searchMatch != null) {
            val query = searchMatch.groupValues[1].trim()
            if (query.length > 1) {
                return DeviceAction(ActionType.WEB_SEARCH, "Поиск", query, ActionStatus.IDLE, "search", query)
            }
        }

        // 16. Generic App launch
        val appLaunchRegex = Regex("""^(?:пожалуйста\s+|можешь\s+|давай\s+|попробуй\s+)*(?:открой|запусти|включи|open|launch)\s+(.+)$""")
        val appMatch = appLaunchRegex.find(lower)
        if (appMatch != null) {
            val target = appMatch.groupValues[1].trim()
            if (target.length > 1 && !target.contains("секрет") && !target.contains("файл") && !target.contains("трансляц")) {
                val title = target.replaceFirstChar { it.uppercase() }
                return DeviceAction(ActionType.OPEN_APP, title, "Открытие", ActionStatus.IDLE, target.lowercase(), target)
            }
        }

        return null
    }

    /**
     * Executes a sequence of 1..25+ DeviceActions in order, inserting a smart settle delay
     * after app launches so UI typing/tapping lands inside the newly opened window.
     */
    suspend fun executeActionSequence(actions: List<DeviceAction>): List<DeviceAction> {
        if (actions.isEmpty()) return emptyList()
        approval.check(actions)
        if (actions.first().type in setOf(ActionType.UI_TYPE, ActionType.UI_SCROLL, ActionType.UI_NAV, ActionType.UI_TAP))
            beforeUiAction?.invoke()
        return com.example.hub.RunGuard.run(context) { executeApproved(actions) }
    }

    private suspend fun executeApproved(actions: List<DeviceAction>): List<DeviceAction> {
        delay(220L) // Let the confirmation window close before accessibility actions.
        val results = mutableListOf<DeviceAction>()
        for (i in actions.indices) {
            com.example.hub.RunGuard.step(context, i + 1, actions.size)
            val act = actions[i]
            val executed = when (act.type) {
                ActionType.SANDBOX_SH -> {
                    val res = OmniSandboxEngine.runShellCommand(context, act.detail)
                    act.copy(
                        status = if (res.success) ActionStatus.SUCCESS else ActionStatus.FAILED,
                        statusText = res.output.take(160),
                        detail = res.output
                    )
                }
                ActionType.SANDBOX_JS -> {
                    val res = OmniSandboxEngine.runJavaScript(context, act.detail)
                    act.copy(
                        status = if (res.success) ActionStatus.SUCCESS else ActionStatus.FAILED,
                        statusText = res.output.take(160),
                        detail = res.output
                    )
                }
                ActionType.AGENT_WAIT -> {
                    val ms = (act.detail.toLongOrNull() ?: 700L).coerceIn(150L, 4000L)
                    delay(ms)
                    act.copy(status = ActionStatus.SUCCESS, statusText = "Ожидание $ms мс")
                }
                else -> executeAiAction(act)
            }
            results.add(executed)
            if (executed.status == ActionStatus.FAILED) break
            if (i < actions.lastIndex) delay(330L)

            val next = actions.getOrNull(i + 1)
            val isUiNext = next != null && (
                next.type == ActionType.UI_TYPE ||
                    next.type == ActionType.UI_TAP ||
                    next.type == ActionType.UI_SCROLL ||
                    next.type == ActionType.UI_NAV
                )
            if ((act.type == ActionType.OPEN_APP || act.type == ActionType.SETTINGS) &&
                executed.status == ActionStatus.SUCCESS && isUiNext
            ) {
                delay(750L)
            } else if (next != null && isUiNext) {
                delay(220L)
            }
        }
        return results
    }

    /**
     * Executes ANY DeviceAction emitted by Cloud AI, Local GGUF AI, or Multi-Command parser.
     */
    private fun executeAiAction(action: DeviceAction): DeviceAction {
        return when (action.type) {
            ActionType.FLASHLIGHT -> {
                val turnOn = action.detail.equals("ON", ignoreCase = true) ||
                    action.statusText.contains("Включ", ignoreCase = true)
                val ok = setFlashlight(turnOn)
                action.copy(
                    status = if (ok) ActionStatus.SUCCESS else ActionStatus.FAILED,
                    statusText = when {
                        ok && turnOn -> "Включён"
                        ok && !turnOn -> "Выключен"
                        else -> "Недоступно"
                    }
                )
            }

            ActionType.OPEN_APP -> {
                val target = action.detail.ifBlank { action.title }.trim()
                val lower = target.lowercase(Locale.getDefault())
                val ok = when {
                    lower.contains("камер") || lower == "camera" -> openCamera()
                    lower.contains("ютуб") || lower.contains("youtube") -> openYouTube()
                    lower.contains("настрой") || lower == "settings" -> openSettings()
                    lower.contains("wifi") || lower.contains("wi-fi") || lower.contains("вайфай") -> openWifiPanel()
                    lower.contains("bluetooth") || lower.contains("блютуз") -> openBluetoothSettings()
                    lower.contains(".") -> openAppByPackage(target) || openAnyAppByName(target)
                    else -> openAnyAppByName(target)
                }
                action.copy(
                    status = if (ok) ActionStatus.SUCCESS else ActionStatus.FAILED,
                    statusText = if (ok) "Открыто" else "Не найдено"
                )
            }

            ActionType.ALARM -> {
                val (h, m) = parseAlarmTime(action.detail)
                val ok = setAlarm(h, m, "Omni Alarm")
                val formatted = "%02d:%02d".format(h, m)
                action.copy(
                    status = if (ok) ActionStatus.SUCCESS else ActionStatus.FAILED,
                    statusText = if (ok) "Установлен на $formatted" else "Не удалось открыть часы",
                    detail = formatted
                )
            }

            ActionType.TIMER -> {
                val raw = action.detail.trim()
                val seconds = raw.toIntOrNull()?.coerceAtLeast(1)
                    ?: parseTimerDuration(raw).first
                val ok = setTimer(seconds, "Omni Timer")
                val human = formatSecondsLabel(seconds)
                action.copy(
                    status = if (ok) ActionStatus.SUCCESS else ActionStatus.FAILED,
                    statusText = if (ok) "Запущен ($human)" else "Не удалось запустить"
                )
            }

            ActionType.VOLUME -> {
                val d = action.detail.trim().uppercase(Locale.ROOT)
                val pct = when (d) {
                    "UP" -> (getCurrentVolumePercent() + 20).coerceIn(0, 100)
                    "DOWN" -> (getCurrentVolumePercent() - 20).coerceIn(0, 100)
                    "MUTE" -> 0
                    "MAX" -> 100
                    else -> d.removeSuffix("%").toIntOrNull()?.coerceIn(0, 100) ?: 50
                }
                val ok = setVolumePercent(pct)
                action.copy(
                    status = if (ok) ActionStatus.SUCCESS else ActionStatus.FAILED,
                    statusText = if (ok) "$pct%" else "Ошибка",
                    detail = pct.toString()
                )
            }

            ActionType.BATTERY -> {
                val level = getBatteryPercentage()
                action.copy(
                    status = ActionStatus.SUCCESS,
                    statusText = "$level%",
                    detail = "$level%"
                )
            }

            ActionType.SETTINGS -> {
                val d = action.detail.uppercase(Locale.ROOT)
                val ok = when (d) {
                    "WIFI" -> openWifiPanel()
                    "BLUETOOTH" -> openBluetoothSettings()
                    "DISPLAY" -> openDisplaySettings()
                    "ACCESSIBILITY" -> openAccessibilitySettings()
                    else -> openSettings()
                }
                action.copy(
                    status = if (ok) ActionStatus.SUCCESS else ActionStatus.FAILED,
                    statusText = if (ok) "Открыто" else "Ошибка"
                )
            }

            ActionType.WEB_SEARCH -> {
                val ok = if (action.detail.isNotBlank()) searchWeb(action.detail) else false
                action.copy(
                    status = if (ok) ActionStatus.SUCCESS else ActionStatus.FAILED,
                    statusText = if (ok) "Открыто" else "Ошибка"
                )
            }

            ActionType.UI_TYPE -> {
                val acc = OmniAccessibilityService.getInstance()
                if (acc == null) {
                    action.copy(
                        status = ActionStatus.FAILED,
                        statusText = "Включите Спец. возможности (Управление экраном) в Настройках"
                    )
                } else {
                    val raw = action.detail
                    val (hint, textToType) = if (raw.contains("|")) {
                        raw.substringBefore("|").trim() to raw.substringAfter("|").trim()
                    } else {
                        null to raw
                    }
                    val ok = acc.typeTextInApp(textToType, hint)
                    action.copy(
                        status = if (ok) ActionStatus.SUCCESS else ActionStatus.FAILED,
                        statusText = if (ok) "Введено: «${textToType.take(36)}»" else "Поле ввода не найдено на экране",
                        detail = textToType
                    )
                }
            }

            ActionType.UI_TAP -> {
                val acc = OmniAccessibilityService.getInstance()
                if (acc == null) {
                    action.copy(
                        status = ActionStatus.FAILED,
                        statusText = "Включите Спец. возможности (Управление экраном) в Настройках"
                    )
                } else {
                    val raw = action.detail.trim()
                    val xyMatch = Regex("""^(\d+(?:\.\d+)?)\s*[:;,]\s*(\d+(?:\.\d+)?)$""").find(raw)
                    val ok = if (xyMatch != null) {
                        val x = xyMatch.groupValues[1].toFloatOrNull() ?: 0f
                        val y = xyMatch.groupValues[2].toFloatOrNull() ?: 0f
                        acc.tapAt(x, y)
                    } else {
                        acc.tapByText(raw)
                    }
                    action.copy(
                        status = if (ok) ActionStatus.SUCCESS else ActionStatus.FAILED,
                        statusText = if (ok) "Нажато" else "Элемент «$raw» не найден"
                    )
                }
            }

            ActionType.UI_SCROLL -> {
                val acc = OmniAccessibilityService.getInstance()
                if (acc == null) {
                    action.copy(
                        status = ActionStatus.FAILED,
                        statusText = "Включите Спец. возможности в Настройках"
                    )
                } else {
                    val down = !action.detail.equals("UP", ignoreCase = true)
                    val ok = acc.scrollScreen(down)
                    action.copy(
                        status = if (ok) ActionStatus.SUCCESS else ActionStatus.FAILED,
                        statusText = if (ok) (if (down) "Прокручено вниз" else "Прокручено вверх") else "Не удалось прокрутить"
                    )
                }
            }

            ActionType.UI_NAV -> {
                val acc = OmniAccessibilityService.getInstance()
                if (acc == null) {
                    action.copy(
                        status = ActionStatus.FAILED,
                        statusText = "Включите Спец. возможности в Настройках"
                    )
                } else {
                    val ok = acc.performGlobalNav(action.detail)
                    action.copy(
                        status = if (ok) ActionStatus.SUCCESS else ActionStatus.FAILED,
                        statusText = if (ok) "Выполнено" else "Недоступно"
                    )
                }
            }

            ActionType.SCREEN_VISION -> {
                val sharing = ScreenCaptureService.isSharing.value
                action.copy(
                    status = if (sharing) ActionStatus.SUCCESS else ActionStatus.IDLE,
                    statusText = if (sharing) "Экран виден ИИ" else "Трансляция не запущена"
                )
            }

            ActionType.SANDBOX_FILE -> {
                val raw = action.detail.trim()
                when {
                    raw.startsWith("WRITE:", ignoreCase = true) -> {
                        val payload = raw.substringAfter(":")
                        val fileName = payload.substringBefore("|").trim()
                        val content = payload.substringAfter("|", "")
                        val res = OmniSandboxEngine.writeFile(context, fileName, content)
                        action.copy(
                            status = if (res.success) ActionStatus.SUCCESS else ActionStatus.FAILED,
                            statusText = res.output.take(120),
                            detail = res.output
                        )
                    }
                    raw.startsWith("READ:", ignoreCase = true) -> {
                        val fileName = raw.substringAfter(":").trim()
                        val res = OmniSandboxEngine.readFile(context, fileName)
                        action.copy(
                            status = if (res.success) ActionStatus.SUCCESS else ActionStatus.FAILED,
                            statusText = res.output.take(140),
                            detail = res.output
                        )
                    }
                    else -> {
                        val files = OmniSandboxEngine.listFiles(context)
                        val summary = if (files.isEmpty()) {
                            "Песочница пуста"
                        } else {
                            files.joinToString(", ") { "${it.name} (${it.sizeBytes} Б)" }
                        }
                        action.copy(
                            status = ActionStatus.SUCCESS,
                            statusText = summary.take(140),
                            detail = summary
                        )
                    }
                }
            }

            ActionType.SANDBOX_SH, ActionType.SANDBOX_JS, ActionType.AGENT_WAIT, ActionType.NONE -> action
        }
    }

    fun openAccessibilitySettings(): Boolean {
        return try {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun parseAlarmTime(text: String): Pair<Int, Int> {
        val colonMatch = Regex("""(\d{1,2})[:.](\d{2})""").find(text)
        if (colonMatch != null) {
            val h = (colonMatch.groupValues[1].toIntOrNull() ?: 7).coerceIn(0, 23)
            val m = (colonMatch.groupValues[2].toIntOrNull() ?: 0).coerceIn(0, 59)
            return h to m
        }
        val spaceMatch = Regex("""\b(\d{1,2})\s+(\d{2})\b""").find(text)
        if (spaceMatch != null) {
            val h = (spaceMatch.groupValues[1].toIntOrNull() ?: 7).coerceIn(0, 23)
            val m = (spaceMatch.groupValues[2].toIntOrNull() ?: 0).coerceIn(0, 59)
            return h to m
        }
        val relHours = Regex("""через\s+(\d+)\s*час""").find(text)?.groupValues?.get(1)?.toIntOrNull()
        if (relHours != null) {
            val cal = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, relHours) }
            return cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
        }
        val relMins = Regex("""через\s+(\d+)\s*мин""").find(text)?.groupValues?.get(1)?.toIntOrNull()
        if (relMins != null) {
            val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, relMins) }
            return cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
        }
        val hourOnly = Regex("""(?:на|в)\s*(\d{1,2})(?:\s*(?:утра|вечера|дня|ночи|час|ч))?""").find(text)?.groupValues?.get(1)?.toIntOrNull()
        if (hourOnly != null) {
            var h = hourOnly.coerceIn(0, 23)
            if ((text.contains("вечера") || text.contains("дня")) && h in 1..11) {
                h += 12
            }
            return h to 0
        }
        return 7 to 0
    }

    private fun parseTimerDuration(text: String): Pair<Int, String> {
        if (text.contains("полчаса")) {
            return 1800 to "30 мин"
        }
        val unitMatch = Regex("""(\d+)\s*(час|часа|часов|ч|мин|минут|минуту|минуты|м|сек|секунд|секунду|секунды|с)\b""").find(text)
        if (unitMatch != null) {
            val n = (unitMatch.groupValues[1].toIntOrNull() ?: 5).coerceAtLeast(1)
            val unit = unitMatch.groupValues[2]
            return when {
                unit.startsWith("ч") -> (n * 3600) to "$n ч"
                unit.startsWith("с") -> n to "$n сек"
                else -> (n * 60) to "$n мин"
            }
        }
        val bareNum = Regex("""(\d+)""").find(text)?.groupValues?.get(1)?.toIntOrNull()
        if (bareNum != null) {
            val clamped = bareNum.coerceAtLeast(1)
            return (clamped * 60) to "$clamped мин"
        }
        return 300 to "5 мин"
    }

    private fun formatSecondsLabel(seconds: Int): String {
        return when {
            seconds % 3600 == 0 && seconds >= 3600 -> "${seconds / 3600} ч"
            seconds % 60 == 0 && seconds >= 60 -> "${seconds / 60} мин"
            else -> "$seconds сек"
        }
    }

    fun getCurrentVolumePercent(): Int {
        val am = audioManager ?: return 50
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return ((cur.toFloat() / max.toFloat()) * 100f).toInt().coerceIn(0, 100)
    }

    fun setFlashlight(enable: Boolean): Boolean {
        val manager = cameraManager ?: return false
        return try {
            val cameraId = manager.cameraIdList.firstOrNull { id ->
                val chars = manager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val isBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                hasFlash && isBack
            } ?: manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: manager.cameraIdList.firstOrNull() ?: return false

            manager.setTorchMode(cameraId, enable)
            isFlashlightOn = enable
            true
        } catch (_: CameraAccessException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun openYouTube(): Boolean {
        return try {
            val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(appIntent)
            true
        } catch (_: Exception) {
            try {
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(webIntent)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun openCamera(): Boolean {
        return try {
            val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                val fallback = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(fallback)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun setAlarm(hour: Int, minute: Int, message: String): Boolean {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                putExtra(AlarmClock.EXTRA_MESSAGE, message)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun setTimer(seconds: Int, message: String): Boolean {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
                putExtra(AlarmClock.EXTRA_MESSAGE, message)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun setVolumePercent(percent: Int): Boolean {
        val am = audioManager ?: return false
        return try {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val target = ((percent.coerceIn(0, 100) / 100f) * max).toInt().coerceIn(0, max)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getBatteryPercentage(): Int {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        return bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    }

    fun openSettings(): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openWifiPanel(): Boolean {
        return try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_WIFI)
            } else {
                Intent(Settings.ACTION_WIFI_SETTINGS)
            }.apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK })
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun openBluetoothSettings(): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openDisplaySettings(): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_DISPLAY_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun searchWeb(query: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                putExtra(SearchManager.QUERY, query)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                val urlIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(urlIntent)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun openAppByPackage(packageName: String, fallbackUrl: String? = null): Boolean {
        return try {
            val pm = context.packageManager
            val intent = pm.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                context.startActivity(intent)
                true
            } else if (!fallbackUrl.isNullOrEmpty()) {
                val web = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(web)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun openAnyAppByName(name: String): Boolean {
        val pm = context.packageManager
        val query = name.lowercase(Locale.getDefault()).trim()

        when {
            query.contains("камер") || query == "camera" -> return openCamera()
            query.contains("ютуб") || query.contains("youtube") -> return openYouTube()
            query.contains("настрой") || query == "settings" -> return openSettings()
            query.contains("телеграм") || query.contains("telegram") || query == "тг" -> {
                return openAppByPackage("org.telegram.messenger", "https://t.me") ||
                    openAppByPackage("org.telegram.messenger.web", "https://t.me")
            }
            query.contains("браузер") || query.contains("хром") || query.contains("chrome") -> {
                return openAppByPackage("com.android.chrome", "https://google.com") ||
                    openAppByPackage("com.yandex.browser", "https://ya.ru")
            }
            query.contains("яндекс") || query.contains("yandex") -> {
                return openAppByPackage("com.yandex.browser", "https://ya.ru")
            }
            query.contains("ватсап") || query.contains("вотсап") || query.contains("whatsapp") -> {
                return openAppByPackage("com.whatsapp", "https://whatsapp.com")
            }
            query.contains("вк") || query.contains("вконтакте") || query == "vk" -> {
                return openAppByPackage("com.vkontakte.android", "https://vk.com")
            }
            query.contains("карты") || query.contains("maps") -> {
                return openAppByPackage("com.google.android.apps.maps", "https://maps.google.com")
            }
            query.contains("калькулятор") || query.contains("calculator") -> {
                return openAppByPackage("com.google.android.calculator")
            }
            query.contains("музыка") || query.contains("music") || query.contains("спотифай") || query.contains("spotify") -> {
                return openAppByPackage("com.spotify.music")
            }
        }

        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = pm.queryIntentActivities(mainIntent, 0)
        for (info in apps) {
            val label = info.loadLabel(pm).toString().lowercase(Locale.getDefault())
            if (label.contains(query) || query.contains(label)) {
                val launchIntent = pm.getLaunchIntentForPackage(info.activityInfo.packageName)
                if (launchIntent != null) {
                    launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    context.startActivity(launchIntent)
                    return true
                }
            }
        }
        return false
    }
}
