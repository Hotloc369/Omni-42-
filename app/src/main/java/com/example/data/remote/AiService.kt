package com.example.data.remote

import com.example.data.model.ActionStatus
import com.example.data.model.ActionType
import com.example.data.model.AiConfig
import com.example.data.model.AiProvider
import com.example.data.model.DeviceAction
import com.example.data.util.ApiKeyUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class AiResponse(
    val replyText: String,
    val parsedActions: List<DeviceAction> = emptyList(),
    val parsedAction: DeviceAction? = parsedActions.firstOrNull(),
    val needsAgentContinuation: Boolean = false
)

data class ParsedAiReply(
    val actions: List<DeviceAction>,
    val cleanText: String,
    val needsAgentContinuation: Boolean
)

class AiService {

    companion object {
        const val APP_CONTEXT_PROMPT =
            "Ты — ИИ-помощник внутри Android-приложения Omni. Пользователь общается с тобой в Omni; используй только переданный контекст и реально доступные инструменты. Не утверждай, что видишь экран или состояние телефона, если они не переданы."
    }

    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun resolveModelName(provider: AiProvider, rawModel: String): String {
        val trimmed = rawModel.trim()
        if (trimmed.isBlank()) return provider.defaultModel
        return when (provider) {
            AiProvider.GEMINI -> {
                val clean = trimmed.removePrefix("models/")
                when (clean) {
                    "gemini-2.0-flash", "gemini-2.0-flash-lite", "gemini-1.5-flash", "gemini-1.5-pro" -> "gemini-3.8-flash"
                    else -> clean
                }
            }
            AiProvider.OPEN_AI -> {
                if (trimmed == "GPT-4o") "gpt-6.2-sol" else trimmed
            }
            AiProvider.ANTHROPIC -> {
                if (trimmed == "claude-3-5-sonnet-20241022") "claude-sonnet-5-5" else trimmed
            }
            AiProvider.X_AI -> {
                when (trimmed) {
                    "grok-2-latest", "grok-2-vision-latest", "grok-beta" -> "grok-4.7"
                    else -> trimmed
                }
            }
            else -> trimmed
        }
    }

    private fun usesCompletionTokensParam(provider: AiProvider, model: String): Boolean {
        if (provider != AiProvider.OPEN_AI) return false
        val lower = model.lowercase()
        return lower.startsWith("gpt-5") ||
            lower.startsWith("gpt-6") ||
            lower.startsWith("o1") ||
            lower.startsWith("o3") ||
            lower.startsWith("o4")
    }

    private fun supportsCustomTemperature(provider: AiProvider, model: String): Boolean {
        if (provider != AiProvider.OPEN_AI) return true
        val lower = model.lowercase()
        return !(lower.startsWith("o1") || lower.startsWith("o3") || lower.startsWith("o4") || lower.startsWith("gpt-5-pro"))
    }

    suspend fun fetchAvailableModels(config: AiConfig): Result<List<String>> = withContext(Dispatchers.IO) {
        if (config.provider == AiProvider.LOCAL_ON_DEVICE) {
            return@withContext Result.success(emptyList())
        }
        val cleanKey = ApiKeyUtils.cleanApiKey(config.apiKey)
        val allowsNoKeyForModels = config.provider == AiProvider.OLLAMA ||
            config.provider == AiProvider.LM_STUDIO ||
            config.provider == AiProvider.OPEN_ROUTER ||
            config.provider == AiProvider.CUSTOM

        if (cleanKey.isBlank() && !allowsNoKeyForModels) {
            return@withContext Result.failure(Exception("Введите API-ключ для загрузки списка моделей с сервера (или используйте OpenRouter / Ollama / Локальный ИИ)."))
        }

        if (cleanKey.isNotBlank()) {
            val mismatchWarning = ApiKeyUtils.checkProviderMismatch(config.provider, cleanKey)
            if (mismatchWarning != null) {
                return@withContext Result.failure(Exception(mismatchWarning))
            }
        }

        try {
            when (config.provider) {
                AiProvider.GEMINI -> {
                    val url = "https://generativelanguage.googleapis.com/v1beta/models"
                    val request = Request.Builder().url(url).header("x-goog-api-key", cleanKey).get().build()
                    val response = client.newCall(request).execute()
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(Exception(formatFriendlyError(config.provider, response.code, body)))
                    }
                    val modelsArray = JSONObject(body).optJSONArray("models") ?: JSONArray()
                    val list = mutableListOf<String>()
                    for (i in 0 until modelsArray.length()) {
                        val obj = modelsArray.getJSONObject(i)
                        val methods = obj.optJSONArray("supportedGenerationMethods")
                        var supportsChat = false
                        if (methods != null) {
                            for (j in 0 until methods.length()) {
                                if (methods.optString(j) == "generateContent") {
                                    supportsChat = true
                                    break
                                }
                            }
                        }
                        if (supportsChat) {
                            val id = obj.optString("name").removePrefix("models/").trim()
                            if (id.isNotBlank() && !id.contains("embedding") && !id.contains("aqa")) {
                                list.add(id)
                            }
                        }
                    }
                    Result.success(list.distinct().sortedDescending())
                }

                AiProvider.ANTHROPIC -> {
                    val url = "https://api.anthropic.com/v1/models"
                    val request = Request.Builder()
                        .url(url)
                        .header("x-api-key", cleanKey)
                        .header("anthropic-version", "2023-06-01")
                        .get()
                        .build()
                    val response = client.newCall(request).execute()
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(Exception(formatFriendlyError(config.provider, response.code, body)))
                    }
                    val data = JSONObject(body).optJSONArray("data") ?: JSONArray()
                    val list = mutableListOf<String>()
                    for (i in 0 until data.length()) {
                        val id = data.getJSONObject(i).optString("id").trim()
                        if (id.isNotBlank()) list.add(id)
                    }
                    Result.success(list.distinct())
                }

                AiProvider.COHERE -> {
                    val url = "https://api.cohere.com/v1/models"
                    val request = Request.Builder()
                        .url(url)
                        .header("Authorization", "Bearer $cleanKey")
                        .get()
                        .build()
                    val response = client.newCall(request).execute()
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(Exception(formatFriendlyError(config.provider, response.code, body)))
                    }
                    val models = JSONObject(body).optJSONArray("models") ?: JSONArray()
                    val list = mutableListOf<String>()
                    for (i in 0 until models.length()) {
                        val name = models.getJSONObject(i).optString("name").trim()
                        if (name.isNotBlank()) list.add(name)
                    }
                    Result.success(list.distinct())
                }

                AiProvider.PERPLEXITY -> {
                    Result.success(AiProvider.PERPLEXITY.popularModels)
                }

                else -> {
                    val baseUrl = when (config.provider) {
                        AiProvider.CUSTOM, AiProvider.OLLAMA, AiProvider.LM_STUDIO -> config.customBaseUrl.ifBlank { config.provider.defaultBaseUrl }.removeSuffix("/")
                        AiProvider.DEEPSEEK -> "https://api.deepseek.com"
                        else -> config.provider.defaultBaseUrl.removeSuffix("/")
                    }
                    val url = "$baseUrl/models"
                    val reqBuilder = Request.Builder().url(url).get()
                    if (cleanKey.isNotBlank()) {
                        reqBuilder.header("Authorization", "Bearer $cleanKey")
                    }
                    val response = client.newCall(reqBuilder.build()).execute()
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(Exception(formatFriendlyError(config.provider, response.code, body)))
                    }
                    val root = JSONObject(body)
                    val data = root.optJSONArray("data") ?: root.optJSONArray("models") ?: JSONArray()
                    val list = mutableListOf<String>()
                    for (i in 0 until data.length()) {
                        val obj = data.getJSONObject(i)
                        val id = obj.optString("id").ifBlank { obj.optString("name") }.trim()
                        val lower = id.lowercase()
                        if (id.isNotBlank() &&
                            !lower.contains("embedding") &&
                            !lower.contains("whisper") &&
                            !lower.contains("tts") &&
                            !lower.contains("moderation") &&
                            !lower.contains("dall-e")
                        ) {
                            list.add(id)
                        }
                    }
                    Result.success(list.distinct().sorted())
                }
            }
        } catch (e: Exception) {
            Result.failure(Exception("Не удалось загрузить модели: ${e.localizedMessage ?: "ошибка сети"}"))
        }
    }

    suspend fun testConnection(config: AiConfig): Result<String> = withContext(Dispatchers.IO) {
        if (config.provider == AiProvider.LOCAL_ON_DEVICE) {
            return@withContext Result.success("Локальный ИИ (GGUF на устройстве) активен — подключение к облаку не требуется.")
        }
        val cleanKey = ApiKeyUtils.cleanApiKey(config.apiKey)

        val allowsNoKey = config.provider == AiProvider.OLLAMA ||
            config.provider == AiProvider.LM_STUDIO ||
            config.provider == AiProvider.CUSTOM
        if (cleanKey.isBlank() && !allowsNoKey) {
            return@withContext Result.failure(Exception("API-ключ не может быть пустым. Введите ключ провайдера."))
        }

        // Check for evident provider format mismatches (e.g. Gemini key in DeepSeek or vice versa)
        if (cleanKey.isNotBlank()) {
            val mismatchWarning = ApiKeyUtils.checkProviderMismatch(config.provider, cleanKey)
            if (mismatchWarning != null) {
                return@withContext Result.failure(Exception(mismatchWarning))
            }
        }

        val resolvedModel = resolveModelName(config.provider, config.model)

        try {
            when (config.provider) {
                AiProvider.ANTHROPIC -> {
                    val url = "https://api.anthropic.com/v1/messages"
                    val json = JSONObject().apply {
                        put("model", resolvedModel)
                        put("max_tokens", 5)
                        put("messages", JSONArray().apply {
                            put(JSONObject().apply {
                                put("role", "user")
                                put("content", "ping")
                            })
                        })
                    }

                    val request = Request.Builder()
                        .url(url)
                        .header("x-api-key", cleanKey)
                        .header("anthropic-version", "2023-06-01")
                        .header("content-type", "application/json")
                        .post(json.toString().toRequestBody(jsonMediaType))
                        .build()

                    val response = client.newCall(request).execute()
                    val body = response.body?.string().orEmpty()

                    if (response.isSuccessful) {
                        Result.success("Соединение с ${config.provider.displayName} ($resolvedModel) успешно!")
                    } else {
                        Result.failure(Exception(formatFriendlyError(config.provider, response.code, body, resolvedModel)))
                    }
                }

                AiProvider.GEMINI -> {
                    val url = "https://generativelanguage.googleapis.com/v1beta/models/$resolvedModel:generateContent"
                    val json = JSONObject().apply {
                        put("contents", JSONArray().apply {
                            put(JSONObject().apply {
                                put("role", "user")
                                put("parts", JSONArray().apply {
                                    put(JSONObject().put("text", "ping"))
                                })
                            })
                        })
                    }

                    val request = Request.Builder()
                        .url(url).header("x-goog-api-key", cleanKey)
                        .header("Content-Type", "application/json")
                        .post(json.toString().toRequestBody(jsonMediaType))
                        .build()

                    val response = client.newCall(request).execute()
                    val body = response.body?.string().orEmpty()

                    if (response.isSuccessful) {
                        Result.success("Соединение с Google Gemini ($resolvedModel) успешно установлено!")
                    } else {
                        Result.failure(Exception(formatFriendlyError(config.provider, response.code, body, resolvedModel)))
                    }
                }

                AiProvider.COHERE -> {
                    val url = "https://api.cohere.com/v2/chat"
                    val json = JSONObject().apply {
                        put("model", resolvedModel)
                        put("messages", JSONArray().apply {
                            put(JSONObject().apply {
                                put("role", "user")
                                put("content", JSONObject().apply {
                                    put("type", "text")
                                    put("text", "ping")
                                })
                            })
                        })
                    }

                    val request = Request.Builder()
                        .url(url)
                        .header("Authorization", "Bearer $cleanKey")
                        .header("Content-Type", "application/json")
                        .post(json.toString().toRequestBody(jsonMediaType))
                        .build()

                    val response = client.newCall(request).execute()
                    val body = response.body?.string().orEmpty()

                    if (response.isSuccessful) {
                        Result.success("Соединение с Cohere ($resolvedModel) успешно!")
                    } else {
                        Result.failure(Exception(formatFriendlyError(config.provider, response.code, body, resolvedModel)))
                    }
                }

                // All OpenAI-compatible providers: OpenAI, DeepSeek, Groq, OpenRouter, Mistral, Perplexity, xAI, Together, Ollama, Custom
                else -> {
                    val baseUrl = when (config.provider) {
                        AiProvider.CUSTOM, AiProvider.OLLAMA, AiProvider.LM_STUDIO -> config.customBaseUrl.ifBlank { config.provider.defaultBaseUrl }.removeSuffix("/")
                        AiProvider.DEEPSEEK -> "https://api.deepseek.com"
                        else -> config.provider.defaultBaseUrl.removeSuffix("/")
                    }
                    val url = "$baseUrl/chat/completions"
                    val json = JSONObject().apply {
                        put("model", resolvedModel)
                        put("messages", JSONArray().apply {
                            put(JSONObject().apply {
                                put("role", "user")
                                put("content", "ping")
                            })
                        })
                        if (usesCompletionTokensParam(config.provider, resolvedModel)) {
                            put("max_completion_tokens", 16)
                        } else {
                            put("max_tokens", 5)
                        }
                    }

                    val reqBuilder = Request.Builder()
                        .url(url)
                        .header("Content-Type", "application/json")
                        .post(json.toString().toRequestBody(jsonMediaType))

                    if (cleanKey.isNotBlank()) {
                        reqBuilder.header("Authorization", "Bearer $cleanKey")
                    }

                    val response = client.newCall(reqBuilder.build()).execute()
                    val body = response.body?.string().orEmpty()

                    if (response.isSuccessful) {
                        Result.success("Соединение с ${config.provider.displayName} ($resolvedModel) успешно!")
                    } else {
                        Result.failure(Exception(formatFriendlyError(config.provider, response.code, body, resolvedModel)))
                    }
                }
            }
        } catch (e: Exception) {
            Result.failure(Exception("Ошибка сети: ${e.localizedMessage ?: "Не удалось подключиться к серверу"}"))
        }
    }

    suspend fun sendMessage(
        userMessage: String,
        history: List<Pair<String, String>>,
        config: AiConfig,
        imageBase64: String? = null,
        systemPromptOverride: String? = null
    ): Result<AiResponse> = withContext(Dispatchers.IO) {
        val cleanKey = ApiKeyUtils.cleanApiKey(config.apiKey)

        val allowsNoKey = config.provider == AiProvider.OLLAMA ||
            config.provider == AiProvider.LM_STUDIO ||
            config.provider == AiProvider.CUSTOM
        if (cleanKey.isBlank() && !allowsNoKey) {
            return@withContext Result.failure(Exception("NO_API_KEY"))
        }

        val enrichedSystemPrompt = systemPromptOverride ?: buildDeviceControlPrompt(config)

        val sanitizedConfig = config.copy(apiKey = cleanKey)

        try {
            val rawReply = when (sanitizedConfig.provider) {
                AiProvider.ANTHROPIC -> callAnthropic(userMessage, history, enrichedSystemPrompt, sanitizedConfig, imageBase64)
                AiProvider.GEMINI -> callGemini(userMessage, history, enrichedSystemPrompt, sanitizedConfig, imageBase64)
                AiProvider.COHERE -> callCohere(userMessage, history, enrichedSystemPrompt, sanitizedConfig)
                else -> callOpenAiCompatible(userMessage, history, enrichedSystemPrompt, sanitizedConfig, imageBase64)
            }

            val parsed = extractAgentActionsFromAiReply(rawReply)
            Result.success(
                AiResponse(
                    replyText = parsed.cleanText,
                    parsedActions = parsed.actions,
                    parsedAction = parsed.actions.firstOrNull(),
                    needsAgentContinuation = parsed.needsAgentContinuation
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun looksLikeToolOrScreenQuery(text: String): Boolean {
        val lower = text.lowercase()
        if (lower.isBlank()) return false
        val keywords = listOf(
            "фонарик", "камер", "будильник", "таймер", "громк", "звук", "батаре", "заряд",
            "настройк", "wi-fi", "wifi", "bluetooth", "открой", "запусти", "включи", "выключи",
            "экран", "нажми", "клик", "тап", "прокрут", "скрол", "введи", "напиши в",
            "песочниц", "sandbox", "файл", "скрипт", "shell", "bash", "js", "javascript",
            "код ", "выполни", "поиск", "найди", "погугли", "память", "чат"
        )
        return keywords.any { lower.contains(it) }
    }

    fun buildDeviceControlPrompt(
        config: AiConfig,
        compactForLocal: Boolean = false,
        screenUiSummary: String = "",
        ultraCompact: Boolean = false,
        userMessageHint: String = ""
    ): String {
        return buildString {
            append(APP_CONTEXT_PROMPT)
            if (compactForLocal && ultraCompact) {
                append(" Отвечай кратко и ясно.")
                if (config.pluginDeviceControl && looksLikeToolOrScreenQuery(userMessageHint)) {
                    append(" Теги действий (в начале ответа): ")
                    append("[[ACTION:FLASHLIGHT_ON/OFF]] [[ACTION:OPEN_APP:Имя]] [[ACTION:ALARM:HH:MM]] [[ACTION:TIMER:сек]] [[ACTION:VOLUME:0-100]] [[ACTION:BATTERY]] [[ACTION:SETTINGS]] [[ACTION:SEARCH:запрос]] [[ACTION:TAP_TEXT:текст]] [[ACTION:TYPE_TEXT:текст]] [[ACTION:SCROLL:DOWN/UP]] [[ACTION:SANDBOX_SH:ls]] [[ACTION:SANDBOX_JS:code]] [[ACTION:SANDBOX_WRITE:file|text]] [[ACTION:SANDBOX_READ:file]]")
                }
                if (screenUiSummary.isNotBlank()) {
                    append("\nЭкран:\n").append(screenUiSummary.take(600))
                }
                return@buildString
            }

            append("\n\n")
            append(config.systemPrompt)
            if (config.pluginDeviceControl) {
                if (compactForLocal) {
                    append("\n\nИНСТРУМЕНТЫ И ПЕСОЧНИЦА: для действий добавь В НАЧАЛЕ ответа нужные теги:")
                    append("\n[[ACTION:FLASHLIGHT_ON]] [[ACTION:FLASHLIGHT_OFF]] [[ACTION:CAMERA]] [[ACTION:OPEN_APP:YouTube]] [[ACTION:ALARM:07:00]] [[ACTION:TIMER:60]] [[ACTION:VOLUME:50]] [[ACTION:BATTERY]] [[ACTION:SETTINGS]] [[ACTION:SEARCH:запрос]] [[ACTION:TAP_TEXT:кнопка]] [[ACTION:TYPE_TEXT:текст]] [[ACTION:SCROLL:DOWN]] [[ACTION:NAV:BACK]] [[ACTION:SANDBOX_SH:ls -la]] [[ACTION:SANDBOX_JS:2+2]] [[ACTION:SANDBOX_WRITE:note.txt|текст]] [[ACTION:SANDBOX_READ:note.txt]]")
                    append("\nЕсли после выполнения нужно увидеть обновлённый экран или вывод песочницы для следующего шага, добавь [[AGENT_NEXT]].")
                } else {
                    append("\n\nВАЖНО: У тебя есть прямой доступ к телефону, управлению экраном и изолированной песочнице. Если нужно выполнить 1 или много (10+) задач, выведи В НАЧАЛЕ ответа теги [[ACTION:...]] по порядку:\n")
                    append("[[ACTION:FLASHLIGHT_ON]] / [[ACTION:FLASHLIGHT_OFF]] — фонарик\n")
                    append("[[ACTION:CAMERA]] — открыть камеру\n")
                    append("[[ACTION:OPEN_APP:Название]] — открыть приложение (YouTube, Telegram, WhatsApp, Chrome, Settings и др.)\n")
                    append("[[ACTION:ALARM:ЧАСЫ:МИНУТЫ]] / [[ACTION:TIMER:СЕКУНДЫ]] — будильник и таймер\n")
                    append("[[ACTION:VOLUME:ПРОЦЕНТ]] / [[ACTION:BATTERY]] — громкость и батарея\n")
                    append("[[ACTION:WIFI]] / [[ACTION:BLUETOOTH]] / [[ACTION:SETTINGS]] / [[ACTION:SEARCH:запрос]]\n")
                    append("[[ACTION:TAP_TEXT:кнопка]] / [[ACTION:TAP_XY:x:y]] — нажать на элемент экрана\n")
                    append("[[ACTION:TYPE_TEXT:текст]] / [[ACTION:TYPE:поле|текст]] — ввести текст в приложении\n")
                    append("[[ACTION:SCROLL:DOWN|UP]] / [[ACTION:NAV:BACK|HOME|RECENTS|NOTIFICATIONS]]\n")
                    append("[[ACTION:SANDBOX_SH:ls]] — разрешены только ls, date, info\n")
                    append("[[ACTION:SANDBOX_JS:js_код]] — выполнить JavaScript-вычисления/скрипт в изолированной песочнице\n")
                    append("[[ACTION:SANDBOX_WRITE:файл.txt|содержимое]] / [[ACTION:SANDBOX_READ:файл.txt]] / [[ACTION:SANDBOX_LIST]] — файлы в песочнице\n")
                    append("[[ACTION:WAIT:800]] — подождать (мс)\n")
                    append("АВТОНОМНЫЙ ЦИКЛ АГЕНТА: если задача требует посмотреть результат команды песочницы ИЛИ открыть приложение → дождаться нового экрана → нажать/написать дальше, добавь тег [[AGENT_NEXT]] — система выполнит текущий шаг, обновит снимок экрана/вывод и вернёт тебе управление.\n")
                    append("После тегов напиши короткий понятный ответ на русском языке.")
                }
            }
            if (config.pluginWebSearch && !compactForLocal) {
                append("\nПлагин «Поиск в сети» активен: отвечай актуальными и точными сведениями.")
            }
            if (config.pluginFileAnalysis && !compactForLocal) {
                append("\nПлагин «Анализ файлов и кода» активен: детально анализируй код, документы и фото.")
            }
            if (screenUiSummary.isNotBlank()) {
                append("\n\nТЕКУЩЕЕ СОДЕРЖИМОЕ ЭКРАНА УСТРОСТВА:\n")
                append(screenUiSummary)
            }
        }
    }

    private fun callOpenAiCompatible(
        userMessage: String,
        history: List<Pair<String, String>>,
        systemPrompt: String,
        config: AiConfig,
        imageBase64: String? = null
    ): String {
        val baseUrl = when (config.provider) {
            AiProvider.CUSTOM, AiProvider.OLLAMA, AiProvider.LM_STUDIO -> config.customBaseUrl.ifBlank { config.provider.defaultBaseUrl }.removeSuffix("/")
            AiProvider.DEEPSEEK -> "https://api.deepseek.com"
            else -> config.provider.defaultBaseUrl.removeSuffix("/")
        }
        val url = "$baseUrl/chat/completions"

        val messagesArray = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", systemPrompt)
            })
            for ((role, text) in history) {
                put(JSONObject().apply {
                    put("role", if (role == "user") "user" else "assistant")
                    put("content", text)
                })
            }
            put(JSONObject().apply {
                put("role", "user")
                if (!imageBase64.isNullOrBlank() && config.pluginVision) {
                    val contentParts = JSONArray().apply {
                        put(JSONObject().apply {
                            put("type", "text")
                            put("text", userMessage.ifBlank { "Что изображено на этом фото?" })
                        })
                        put(JSONObject().apply {
                            put("type", "image_url")
                            put("image_url", JSONObject().apply {
                                put("url", "data:image/jpeg;base64,$imageBase64")
                            })
                        })
                    }
                    put("content", contentParts)
                } else {
                    put("content", userMessage)
                }
            })
        }

        val resolvedModel = resolveModelName(config.provider, config.model)

        val json = JSONObject().apply {
            put("model", resolvedModel)
            put("messages", messagesArray)
            if (supportsCustomTemperature(config.provider, resolvedModel)) {
                put("temperature", 0.7)
            }
            if (usesCompletionTokensParam(config.provider, resolvedModel)) {
                put("max_completion_tokens", 1200)
            } else {
                put("max_tokens", 1200)
            }
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .post(json.toString().toRequestBody(jsonMediaType))

        if (config.apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${config.apiKey}")
        }

        val response = client.newCall(reqBuilder.build()).execute()
        val body = response.body?.string().orEmpty()

        if (!response.isSuccessful) {
            val err = formatFriendlyError(config.provider, response.code, body, resolvedModel)
            throw Exception(err)
        }

        val jsonObj = JSONObject(body)
        val choices = jsonObj.getJSONArray("choices")
        if (choices.length() > 0) {
            val message = choices.getJSONObject(0).getJSONObject("message")
            return message.getString("content")
        }
        return ""
    }

    private fun callAnthropic(
        userMessage: String,
        history: List<Pair<String, String>>,
        systemPrompt: String,
        config: AiConfig,
        imageBase64: String? = null
    ): String {
        val url = "https://api.anthropic.com/v1/messages"

        val messagesArray = JSONArray().apply {
            for ((role, text) in history) {
                put(JSONObject().apply {
                    put("role", if (role == "user") "user" else "assistant")
                    put("content", text)
                })
            }
            put(JSONObject().apply {
                put("role", "user")
                if (!imageBase64.isNullOrBlank() && config.pluginVision) {
                    val contentParts = JSONArray().apply {
                        put(JSONObject().apply {
                            put("type", "image")
                            put("source", JSONObject().apply {
                                put("type", "base64")
                                put("media_type", "image/jpeg")
                                put("data", imageBase64)
                            })
                        })
                        put(JSONObject().apply {
                            put("type", "text")
                            put("text", userMessage.ifBlank { "Что изображено на этом фото?" })
                        })
                    }
                    put("content", contentParts)
                } else {
                    put("content", userMessage)
                }
            })
        }

        val resolvedModel = resolveModelName(config.provider, config.model)

        val json = JSONObject().apply {
            put("model", resolvedModel)
            put("system", systemPrompt)
            put("max_tokens", 1200)
            put("messages", messagesArray)
        }

        val request = Request.Builder()
            .url(url)
            .header("x-api-key", config.apiKey)
            .header("anthropic-version", "2023-06-01")
            .header("content-type", "application/json")
            .post(json.toString().toRequestBody(jsonMediaType))
            .build()

        val response = client.newCall(request).execute()
        val body = response.body?.string().orEmpty()

        if (!response.isSuccessful) {
            val err = formatFriendlyError(config.provider, response.code, body, resolvedModel)
            throw Exception(err)
        }

        val jsonObj = JSONObject(body)
        val contents = jsonObj.getJSONArray("content")
        val sb = StringBuilder()
        for (i in 0 until contents.length()) {
            val item = contents.getJSONObject(i)
            if (item.optString("type") == "text") {
                sb.append(item.optString("text"))
            }
        }
        return sb.toString()
    }

    private fun callGemini(
        userMessage: String,
        history: List<Pair<String, String>>,
        systemPrompt: String,
        config: AiConfig,
        imageBase64: String? = null
    ): String {
        val model = resolveModelName(config.provider, config.model)
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"

        val contentsArray = JSONArray().apply {
            for ((role, text) in history) {
                put(JSONObject().apply {
                    put("role", if (role == "user") "user" else "model")
                    put("parts", JSONArray().apply {
                        put(JSONObject().put("text", text))
                    })
                })
            }
            put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().apply {
                    if (!imageBase64.isNullOrBlank() && config.pluginVision) {
                        put(JSONObject().apply {
                            put("inline_data", JSONObject().apply {
                                put("mime_type", "image/jpeg")
                                put("data", imageBase64)
                            })
                        })
                    }
                    put(JSONObject().put("text", userMessage.ifBlank { "Что изображено на этом фото?" }))
                })
            })
        }

        val json = JSONObject().apply {
            put("contents", contentsArray)
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().apply {
                    put(JSONObject().put("text", systemPrompt))
                })
            })
        }

        val request = Request.Builder()
            .url(url).header("x-goog-api-key", config.apiKey)
            .header("Content-Type", "application/json")
            .post(json.toString().toRequestBody(jsonMediaType))
            .build()

        val response = client.newCall(request).execute()
        val body = response.body?.string().orEmpty()

        if (!response.isSuccessful) {
            val err = formatFriendlyError(config.provider, response.code, body, model)
            throw Exception(err)
        }

        val jsonObj = JSONObject(body)
        val candidates = jsonObj.optJSONArray("candidates")
        if (candidates != null && candidates.length() > 0) {
            val content = candidates.getJSONObject(0).optJSONObject("content")
            val parts = content?.optJSONArray("parts")
            if (parts != null && parts.length() > 0) {
                return parts.getJSONObject(0).optString("text")
            }
        }
        return ""
    }

    private fun callCohere(
        userMessage: String,
        history: List<Pair<String, String>>,
        systemPrompt: String,
        config: AiConfig
    ): String {
        val url = "https://api.cohere.com/v2/chat"

        val messagesArray = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", JSONObject().apply {
                    put("type", "text")
                    put("text", systemPrompt)
                })
            })
            for ((role, text) in history) {
                put(JSONObject().apply {
                    put("role", if (role == "user") "user" else "assistant")
                    put("content", JSONObject().apply {
                        put("type", "text")
                        put("text", text)
                    })
                })
            }
            put(JSONObject().apply {
                put("role", "user")
                put("content", JSONObject().apply {
                    put("type", "text")
                    put("text", userMessage)
                })
            })
        }

        val resolvedModel = resolveModelName(config.provider, config.model)

        val json = JSONObject().apply {
            put("model", resolvedModel)
            put("messages", messagesArray)
        }

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${config.apiKey}")
            .header("Content-Type", "application/json")
            .post(json.toString().toRequestBody(jsonMediaType))
            .build()

        val response = client.newCall(request).execute()
        val body = response.body?.string().orEmpty()

        if (!response.isSuccessful) {
            val err = formatFriendlyError(config.provider, response.code, body, resolvedModel)
            throw Exception(err)
        }

        val jsonObj = JSONObject(body)
        val message = jsonObj.optJSONObject("message")
        val contentArray = message?.optJSONArray("content")
        if (contentArray != null && contentArray.length() > 0) {
            return contentArray.getJSONObject(0).optString("text")
        }
        return ""
    }

    fun extractActionFromAiReply(reply: String): Pair<DeviceAction?, String> {
        val (actions, clean) = extractAllActionsFromAiReply(reply)
        return Pair(actions.firstOrNull(), clean)
    }

    fun extractAllActionsFromAiReply(reply: String): Pair<List<DeviceAction>, String> {
        val parsed = extractAgentActionsFromAiReply(reply)
        return Pair(parsed.actions, parsed.cleanText)
    }

    fun extractAgentActionsFromAiReply(reply: String): ParsedAiReply {
        val agentNextRegex = Regex("""\[\[?AGENT_NEXT\]\]?""", RegexOption.IGNORE_CASE)
        val needsAgentContinuation = agentNextRegex.containsMatchIn(reply)
        val replyNoAgentMarker = reply.replace(agentNextRegex, "").trim()

        val tagRegex = Regex("""\[\[?ACTION:([^\]]+)\]\]?""", RegexOption.IGNORE_CASE)
        val matches = tagRegex.findAll(replyNoAgentMarker).take(25).toList()
        if (matches.isEmpty()) {
            return ParsedAiReply(emptyList(), replyNoAgentMarker.trim(), needsAgentContinuation)
        }

        val cleanReply = replyNoAgentMarker.replace(tagRegex, "").trim()
        val parsedList = mutableListOf<DeviceAction>()

        for (match in matches) {
            val actionCommand = match.groupValues[1].trim()
            val upperCmd = actionCommand.uppercase()

            val action = when {
                upperCmd == "FLASHLIGHT_ON" || upperCmd == "FLASHLIGHT:ON" -> DeviceAction(
                    type = ActionType.FLASHLIGHT,
                    title = "Фонарик",
                    statusText = "Включён",
                    status = ActionStatus.SUCCESS,
                    iconKey = "flashlight",
                    detail = "ON"
                )
                upperCmd == "FLASHLIGHT_OFF" || upperCmd == "FLASHLIGHT:OFF" -> DeviceAction(
                    type = ActionType.FLASHLIGHT,
                    title = "Фонарик",
                    statusText = "Выключен",
                    status = ActionStatus.SUCCESS,
                    iconKey = "flashlight",
                    detail = "OFF"
                )
                upperCmd == "CAMERA" || upperCmd == "OPEN_CAMERA" -> DeviceAction(
                    type = ActionType.OPEN_APP,
                    title = "Камера",
                    statusText = "Открыто",
                    status = ActionStatus.SUCCESS,
                    iconKey = "camera",
                    detail = "Camera"
                )
                upperCmd.startsWith("OPEN_APP:") -> {
                    val app = actionCommand.substringAfter(":").trim()
                    DeviceAction(
                        type = ActionType.OPEN_APP,
                        title = app,
                        statusText = "Открыто",
                        status = ActionStatus.SUCCESS,
                        iconKey = app.lowercase(),
                        detail = app
                    )
                }
                upperCmd.startsWith("ALARM:") -> {
                    val time = actionCommand.substringAfter(":").trim()
                    DeviceAction(
                        type = ActionType.ALARM,
                        title = "Будильник",
                        statusText = "Установлен на $time",
                        status = ActionStatus.SUCCESS,
                        iconKey = "alarm",
                        detail = time
                    )
                }
                upperCmd.startsWith("TIMER:") -> {
                    val sec = actionCommand.substringAfter(":").trim()
                    DeviceAction(
                        type = ActionType.TIMER,
                        title = "Таймер",
                        statusText = "Запущен ($sec)",
                        status = ActionStatus.SUCCESS,
                        iconKey = "timer",
                        detail = sec
                    )
                }
                upperCmd.startsWith("VOLUME:") -> {
                    val vol = actionCommand.substringAfter(":").trim()
                    DeviceAction(
                        type = ActionType.VOLUME,
                        title = "Громкость",
                        statusText = "$vol%",
                        status = ActionStatus.SUCCESS,
                        iconKey = "volume",
                        detail = vol
                    )
                }
                upperCmd == "BATTERY" -> DeviceAction(
                    type = ActionType.BATTERY,
                    title = "Батарея",
                    statusText = "Проверено",
                    status = ActionStatus.SUCCESS,
                    iconKey = "battery"
                )
                upperCmd == "WIFI" || upperCmd == "WI-FI" -> DeviceAction(
                    type = ActionType.SETTINGS,
                    title = "Wi-Fi",
                    statusText = "Панель открыта",
                    status = ActionStatus.SUCCESS,
                    iconKey = "settings",
                    detail = "WIFI"
                )
                upperCmd == "BLUETOOTH" -> DeviceAction(
                    type = ActionType.SETTINGS,
                    title = "Bluetooth",
                    statusText = "Настройки открыты",
                    status = ActionStatus.SUCCESS,
                    iconKey = "settings",
                    detail = "BLUETOOTH"
                )
                upperCmd == "SETTINGS" || upperCmd == "OPEN_SETTINGS" -> DeviceAction(
                    type = ActionType.SETTINGS,
                    title = "Настройки",
                    statusText = "Открыто",
                    status = ActionStatus.SUCCESS,
                    iconKey = "settings",
                    detail = "SETTINGS"
                )
                upperCmd.startsWith("SEARCH:") || upperCmd.startsWith("WEB_SEARCH:") -> {
                    val query = actionCommand.substringAfter(":").trim()
                    DeviceAction(
                        type = ActionType.WEB_SEARCH,
                        title = "Поиск",
                        statusText = query,
                        status = ActionStatus.SUCCESS,
                        iconKey = "search",
                        detail = query
                    )
                }
                upperCmd.startsWith("TYPE_TEXT:") || upperCmd.startsWith("UI_TYPE:") || upperCmd.startsWith("TYPE:") -> {
                    val text = actionCommand.substringAfter(":").trim()
                    DeviceAction(
                        type = ActionType.UI_TYPE,
                        title = "Ввод текста",
                        statusText = text.take(36),
                        status = ActionStatus.IDLE,
                        iconKey = "edit",
                        detail = text
                    )
                }
                upperCmd.startsWith("TAP_TEXT:") || upperCmd.startsWith("UI_TAP:") || upperCmd.startsWith("TAP_XY:") || upperCmd.startsWith("TAP:") -> {
                    val target = actionCommand.substringAfter(":").trim()
                    DeviceAction(
                        type = ActionType.UI_TAP,
                        title = "Нажатие: $target",
                        statusText = target,
                        status = ActionStatus.IDLE,
                        iconKey = "tap",
                        detail = target
                    )
                }
                upperCmd.startsWith("SCROLL:") || upperCmd.startsWith("UI_SCROLL:") -> {
                    val dir = actionCommand.substringAfter(":").trim().uppercase()
                    DeviceAction(
                        type = ActionType.UI_SCROLL,
                        title = "Прокрутка",
                        statusText = if (dir == "UP") "Вверх" else "Вниз",
                        status = ActionStatus.IDLE,
                        iconKey = "scroll",
                        detail = if (dir == "UP") "UP" else "DOWN"
                    )
                }
                upperCmd.startsWith("NAV:") || upperCmd.startsWith("UI_NAV:") || upperCmd.startsWith("GLOBAL:") -> {
                    val cmd = actionCommand.substringAfter(":").trim().uppercase()
                    DeviceAction(
                        type = ActionType.UI_NAV,
                        title = "Навигация: $cmd",
                        statusText = cmd,
                        status = ActionStatus.IDLE,
                        iconKey = "nav",
                        detail = cmd
                    )
                }
                upperCmd.startsWith("SANDBOX_SH:") || upperCmd.startsWith("SHELL:") -> {
                    val cmd = actionCommand.substringAfter(":").trim()
                    DeviceAction(
                        type = ActionType.SANDBOX_SH,
                        title = "Диагностика",
                        statusText = cmd.take(40),
                        status = ActionStatus.IDLE,
                        iconKey = "terminal",
                        detail = cmd
                    )
                }
                upperCmd.startsWith("SANDBOX_JS:") || upperCmd.startsWith("JS:") -> {
                    val code = actionCommand.substringAfter(":").trim()
                    DeviceAction(
                        type = ActionType.SANDBOX_JS,
                        title = "Песочница JS",
                        statusText = code.take(40),
                        status = ActionStatus.IDLE,
                        iconKey = "code",
                        detail = code
                    )
                }
                upperCmd.startsWith("SANDBOX_WRITE:") -> {
                    val spec = actionCommand.substringAfter(":").trim()
                    DeviceAction(
                        type = ActionType.SANDBOX_FILE,
                        title = "Запись файла",
                        statusText = spec.substringBefore("|").trim(),
                        status = ActionStatus.IDLE,
                        iconKey = "folder",
                        detail = "WRITE:$spec"
                    )
                }
                upperCmd.startsWith("SANDBOX_READ:") -> {
                    val fname = actionCommand.substringAfter(":").trim()
                    DeviceAction(
                        type = ActionType.SANDBOX_FILE,
                        title = "Чтение файла",
                        statusText = fname,
                        status = ActionStatus.IDLE,
                        iconKey = "folder",
                        detail = "READ:$fname"
                    )
                }
                upperCmd == "SANDBOX_LIST" -> {
                    DeviceAction(
                        type = ActionType.SANDBOX_FILE,
                        title = "Файлы песочницы",
                        statusText = "Список файлов",
                        status = ActionStatus.IDLE,
                        iconKey = "folder",
                        detail = "LIST"
                    )
                }
                upperCmd.startsWith("WAIT:") -> {
                    val ms = actionCommand.substringAfter(":").trim()
                    DeviceAction(
                        type = ActionType.AGENT_WAIT,
                        title = "Пауза",
                        statusText = "$ms мс",
                        status = ActionStatus.IDLE,
                        iconKey = "wait",
                        detail = ms
                    )
                }
                else -> null
            }
            if (action != null) parsedList.add(action)
        }

        return ParsedAiReply(parsedList, cleanReply, needsAgentContinuation)
    }

    private fun formatFriendlyError(
        provider: AiProvider,
        code: Int,
        body: String,
        model: String = ""
    ): String {
        val rawMessage = parseErrorMessage(body)

        return when (code) {
            400 -> {
                if (provider == AiProvider.GEMINI && rawMessage.contains("API key", ignoreCase = true)) {
                    "Недействительный ключ Google Gemini (Код 400). Ключ Gemini должен начинаться с «AIzaSy» и быть активным в Google AI Studio."
                } else {
                    "${provider.displayName} (Код 400): $rawMessage"
                }
            }
            401 -> {
                if (provider == AiProvider.DEEPSEEK) {
                    "Ошибка авторизации DeepSeek (Код 401). Проверьте правильность ключа в кабинете platform.deepseek.com или переключите провайдера, если это ключ от другого сервиса."
                } else {
                    "${provider.displayName} (Код 401): Неверный API-ключ. Проверьте правильность копирования."
                }
            }
            402 -> "${provider.displayName} (Код 402): Недостаточно средств на балансе аккаунта."
            404 -> {
                val modelInfo = if (model.isNotBlank()) "Модель «$model»" else "Указанная модель"
                "${provider.displayName} (Код 404): $modelInfo не найдена или устарела. Выберите новую модель из списка или нажмите «Загрузить с API».\n($rawMessage)"
            }
            429 -> "${provider.displayName} (Код 429): Превышен лимит запросов (Rate limit). Подождите минуту."
            else -> "${provider.displayName} (Код $code): $rawMessage"
        }
    }

    private fun parseErrorMessage(responseBody: String): String {
        return try {
            val json = JSONObject(responseBody)
            if (json.has("error")) {
                val error = json.get("error")
                if (error is JSONObject) {
                    error.optString("message", error.toString())
                } else {
                    error.toString()
                }
            } else if (json.has("message")) {
                json.optString("message")
            } else {
                responseBody.take(150)
            }
        } catch (_: Exception) {
            responseBody.take(150)
        }
    }
}
