package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AiConfig
import com.example.data.model.AiProvider
import com.example.data.model.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import androidx.datastore.core.DataMigration

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "omni_settings",
    produceMigrations = { listOf(LegacyKeyMigration) }
)

private fun storageKey(provider: AiProvider) = stringPreferencesKey("sealed_key_" + provider.name)
private fun scopeFor(provider: AiProvider, url: String) = when (provider) {
    AiProvider.CUSTOM, AiProvider.OLLAMA, AiProvider.LM_STUDIO -> provider.name + "|" + url.trim().trimEnd('/')
    else -> provider.name
}

private object LegacyKeyMigration : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences) =
        currentData[DataStoreManager.KEY_API_KEY] != null

    override suspend fun migrate(currentData: Preferences): Preferences {
        val prefs = currentData.toMutablePreferences()
        val legacy = prefs.remove(DataStoreManager.KEY_API_KEY).orEmpty()
        // Old versions shared one unscoped key. Require explicit re-entry instead of
        // assigning an unknown credential to the currently selected server.
        if (legacy.isNotBlank()) prefs[DataStoreManager.KEY_REENTER] = true
        return prefs
    }

    override suspend fun cleanUp() = Unit
}

class DataStoreManager(private val context: Context) {

    companion object {
        val ACCOUNT = stringPreferencesKey("router_account")
        val USE_ACCOUNT = booleanPreferencesKey("router_use_account")
        val KEY_REENTER = booleanPreferencesKey("reenter_key")
        val KEY_SCREEN = booleanPreferencesKey("share_screen")
        val KEY_MEMORY = booleanPreferencesKey("share_memory")
        val KEY_PROVIDER = stringPreferencesKey("provider")
        val KEY_API_KEY = stringPreferencesKey("api_key")
        val KEY_CUSTOM_BASE_URL = stringPreferencesKey("custom_base_url")
        val KEY_MODEL = stringPreferencesKey("model")
        val KEY_SYSTEM_PROMPT = stringPreferencesKey("system_prompt")
        val KEY_VOICE_FEEDBACK = booleanPreferencesKey("voice_feedback")
        val KEY_FLOATING_OVERLAY = booleanPreferencesKey("floating_overlay")
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_PLUGIN_DEVICE_CONTROL = booleanPreferencesKey("plugin_device_control")
        val KEY_PLUGIN_WEB_SEARCH = booleanPreferencesKey("plugin_web_search")
        val KEY_PLUGIN_FILE_ANALYSIS = booleanPreferencesKey("plugin_file_analysis")
        val KEY_PLUGIN_VISION = booleanPreferencesKey("plugin_vision")
        val KEY_ACTIVE_LOCAL_MODEL_ID = stringPreferencesKey("active_local_model_id")
        val KEY_KEEP_LOCAL_IN_MEMORY = booleanPreferencesKey("keep_local_in_memory")
    }

    val aiConfigFlow: Flow<AiConfig> = context.dataStore.data.map { preferences ->
        val providerName = preferences[KEY_PROVIDER] ?: AiProvider.OPEN_AI.name
        val provider = try {
            AiProvider.valueOf(providerName)
        } catch (_: Exception) {
            AiProvider.OPEN_AI
        }
        val customUrl = preferences[KEY_CUSTOM_BASE_URL] ?: provider.defaultBaseUrl
        val usingAccount = provider == AiProvider.OPEN_ROUTER && preferences[USE_ACCOUNT] == true && preferences[ACCOUNT] != null
        val sealedKey = if (usingAccount) preferences[ACCOUNT] else preferences[storageKey(provider)]
        val apiKey = sealedKey?.let { runCatching { KeyVault.open(it, if (usingAccount) "router-login" else scopeFor(provider, customUrl)) }.getOrNull() }.orEmpty()
        val rawModel = preferences[KEY_MODEL] ?: provider.defaultModel
        val model = migrateDeprecatedModel(provider, rawModel)
        val systemPrompt = preferences[KEY_SYSTEM_PROMPT] ?: "Ты — Omni, умный голосовой ассистент для смартфона. Ты умеешь отвечать на любые вопросы и управлять устройством (включать фонарик, открывать приложения, ставить таймеры и будильники). Если пользователь просит выполнить команду на устройстве, отвечай коротко и подтверждай действие."
        val voiceFeedback = preferences[KEY_VOICE_FEEDBACK] ?: true
        val floatingOverlay = preferences[KEY_FLOATING_OVERLAY] ?: false
        val themeModeName = preferences[KEY_THEME_MODE] ?: AppThemeMode.LIGHT.name
        val themeMode = try {
            AppThemeMode.valueOf(themeModeName)
        } catch (_: Exception) {
            AppThemeMode.LIGHT
        }
        val pluginDeviceControl = preferences[KEY_PLUGIN_DEVICE_CONTROL] ?: false
        val pluginWebSearch = preferences[KEY_PLUGIN_WEB_SEARCH] ?: true
        val pluginFileAnalysis = preferences[KEY_PLUGIN_FILE_ANALYSIS] ?: true
        val pluginVision = preferences[KEY_PLUGIN_VISION] ?: true
        val activeLocalModelId = preferences[KEY_ACTIVE_LOCAL_MODEL_ID] ?: ""
        val keepLocalModelInMemory = preferences[KEY_KEEP_LOCAL_IN_MEMORY] ?: true

        AiConfig(
            provider = provider,
            apiKey = apiKey,
            customBaseUrl = customUrl,
            model = model,
            systemPrompt = systemPrompt,
            voiceFeedbackEnabled = voiceFeedback,
            floatingOverlayEnabled = floatingOverlay,
            themeMode = themeMode,
            usingAccount = usingAccount,
            hasAccount = preferences[ACCOUNT] != null,
            keyNeedsReentry = preferences[KEY_REENTER] == true || (sealedKey != null && apiKey.isEmpty()),
            shareScreen = preferences[KEY_SCREEN] ?: false,
            shareMemory = preferences[KEY_MEMORY] ?: false,
            pluginDeviceControl = pluginDeviceControl,
            pluginWebSearch = pluginWebSearch,
            pluginFileAnalysis = pluginFileAnalysis,
            pluginVision = pluginVision,
            activeLocalModelId = activeLocalModelId,
            keepLocalModelInMemory = keepLocalModelInMemory
        )
    }.flowOn(Dispatchers.IO)

    suspend fun saveScreenContext(enabled: Boolean) { context.dataStore.edit { it[KEY_SCREEN] = enabled } }
    suspend fun saveMemoryContext(enabled: Boolean) { context.dataStore.edit { it[KEY_MEMORY] = enabled } }

    suspend fun savePluginDeviceControl(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_PLUGIN_DEVICE_CONTROL] = enabled
        }
    }

    suspend fun savePluginWebSearch(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_PLUGIN_WEB_SEARCH] = enabled
        }
    }

    suspend fun savePluginFileAnalysis(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_PLUGIN_FILE_ANALYSIS] = enabled
        }
    }

    suspend fun savePluginVision(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_PLUGIN_VISION] = enabled
        }
    }

    suspend fun saveProvider(provider: AiProvider) {
        context.dataStore.edit { preferences ->
            val changed = preferences[KEY_PROVIDER] != provider.name
            preferences[KEY_PROVIDER] = provider.name
            // Set default model of provider
            preferences[KEY_MODEL] = provider.defaultModel
            if (changed) {
                preferences[KEY_CUSTOM_BASE_URL] = provider.defaultBaseUrl
            }
        }
    }

    suspend fun selectLocal(model: LocalModelEntity, activate: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_ACTIVE_LOCAL_MODEL_ID] = model.id
            prefs[KEY_KEEP_LOCAL_IN_MEMORY] = model.keepAliveInBackground
            if (activate) {
                prefs[KEY_PROVIDER] = AiProvider.LOCAL_ON_DEVICE.name
                prefs[KEY_MODEL] = model.name
                prefs[KEY_CUSTOM_BASE_URL] = AiProvider.LOCAL_ON_DEVICE.defaultBaseUrl
            }
        }
    }

    suspend fun useAccount(key: String? = null) {
        context.dataStore.edit { p ->
            if (key != null) p[ACCOUNT] = KeyVault.seal(key, "router-login")
            check(p[ACCOUNT] != null)
            p[USE_ACCOUNT] = true
            p[KEY_PROVIDER] = AiProvider.OPEN_ROUTER.name
            p[KEY_CUSTOM_BASE_URL] = AiProvider.OPEN_ROUTER.defaultBaseUrl
            p[KEY_MODEL] = "openrouter/free"
            p.remove(KEY_REENTER)
        }
    }
    suspend fun forgetAccount() {
        context.dataStore.edit { p ->
            p.remove(ACCOUNT)
            p.remove(USE_ACCOUNT)
        }
    }

    suspend fun saveConnection(provider: AiProvider, apiKey: String, url: String, model: String, prompt: String? = null) {
        context.dataStore.edit { prefs ->
            if (provider == AiProvider.OPEN_ROUTER) prefs[USE_ACCOUNT] = false
            val key = storageKey(provider)
            if (apiKey.isBlank()) prefs.remove(key)
            else prefs[key] = KeyVault.seal(apiKey.trim(), scopeFor(provider, url))
            prefs.remove(KEY_REENTER)
            prefs[KEY_PROVIDER] = provider.name
            prefs[KEY_CUSTOM_BASE_URL] = url.trim()
            prefs[KEY_MODEL] = model.trim()
            if (prompt != null) prefs[KEY_SYSTEM_PROMPT] = prompt
        }
    }

    suspend fun saveCustomBaseUrl(url: String) {
        context.dataStore.edit { preferences ->
            preferences[KEY_CUSTOM_BASE_URL] = url.trim()
        }
    }

    suspend fun saveModel(model: String) {
        context.dataStore.edit { preferences ->
            preferences[KEY_MODEL] = model.trim()
        }
    }

    suspend fun saveSystemPrompt(prompt: String) {
        context.dataStore.edit { preferences ->
            preferences[KEY_SYSTEM_PROMPT] = prompt
        }
    }

    suspend fun saveVoiceFeedback(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_VOICE_FEEDBACK] = enabled
        }
    }

    suspend fun saveFloatingOverlay(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_FLOATING_OVERLAY] = enabled
        }
    }

    suspend fun saveThemeMode(themeMode: AppThemeMode) {
        context.dataStore.edit { preferences ->
            preferences[KEY_THEME_MODE] = themeMode.name
        }
    }

    suspend fun saveActiveLocalModelId(modelId: String) {
        context.dataStore.edit { preferences ->
            preferences[KEY_ACTIVE_LOCAL_MODEL_ID] = modelId
        }
    }

    suspend fun saveKeepLocalModelInMemory(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_KEEP_LOCAL_IN_MEMORY] = enabled
        }
    }

    private fun migrateDeprecatedModel(provider: AiProvider, rawModel: String): String {
        val trimmed = rawModel.trim()
        if (trimmed.isBlank()) return provider.defaultModel
        return when (provider) {
            AiProvider.GEMINI -> {
                val stripped = trimmed.removePrefix("models/")
                when (stripped) {
                    "gemini-2.0-flash", "gemini-2.0-flash-lite", "gemini-1.5-flash", "gemini-1.5-pro" -> "gemini-3.8-flash"
                    else -> stripped
                }
            }
            AiProvider.OPEN_AI -> {
                if (trimmed == "GPT-4o") "gpt-6.2-sol" else trimmed
            }
            AiProvider.X_AI -> {
                when (trimmed) {
                    "grok-2-latest", "grok-2-vision-latest", "grok-beta" -> "grok-4.7"
                    else -> trimmed
                }
            }
            AiProvider.ANTHROPIC -> {
                if (trimmed == "claude-3-5-sonnet-20241022") "claude-sonnet-5-5" else trimmed
            }
            AiProvider.DEEPSEEK -> {
                if (trimmed == "deepseek-chat") "deepseek-flash" else trimmed
            }
            else -> trimmed
        }
    }
}
