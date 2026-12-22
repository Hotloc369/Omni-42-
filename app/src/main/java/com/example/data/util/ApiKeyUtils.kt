package com.example.data.util

import com.example.data.model.AiProvider

object ApiKeyUtils {

    /**
     * Cleans up API key by stripping quotes, whitespace, invisible unicode characters,
     * leading 'Bearer ', and newlines.
     */
    fun cleanApiKey(raw: String): String {
        var key = raw.trim()

        // Remove invisible zero-width unicode characters
        key = key.replace("\u200B", "")
            .replace("\u200C", "")
            .replace("\u200D", "")
            .replace("\uFEFF", "")
            .replace("\u00A0", "")
            .replace("\u2060", "")
            .replace("\u180E", "")

        // Remove newlines and carriage returns
        key = key.replace("\n", "").replace("\r", "").replace("\t", "").trim()

        // Strip leading 'Bearer ' or 'bearer '
        if (key.startsWith("Bearer ", ignoreCase = true)) {
            key = key.substring(7).trim()
        }

        // Strip surrounding quotes: single, double, Russian typography quotes
        val quotePairs = listOf(
            Pair("\"", "\""),
            Pair("'", "'"),
            Pair("«", "»"),
            Pair("“", "”"),
            Pair("‘", "’")
        )
        for ((start, end) in quotePairs) {
            if (key.startsWith(start) && key.endsWith(end) && key.length >= 2) {
                key = key.substring(start.length, key.length - end.length).trim()
            }
        }

        // Strip accidental trailing commas or semicolons
        key = key.removeSuffix(",").removeSuffix(";").trim()

        return key
    }

    /**
     * Inspects key structure to detect which AI provider it belongs to.
     */
    fun detectProviderFromKey(key: String): AiProvider? {
        val clean = cleanApiKey(key)
        return when {
            clean.startsWith("AIzaSy") -> AiProvider.GEMINI
            clean.startsWith("gsk_") -> AiProvider.GROQ
            clean.startsWith("sk-ant-") -> AiProvider.ANTHROPIC
            clean.startsWith("sk-or-v1-") -> AiProvider.OPEN_ROUTER
            clean.startsWith("pplx-") -> AiProvider.PERPLEXITY
            clean.startsWith("xai-") -> AiProvider.X_AI
            clean.startsWith("hf_") -> AiProvider.HUGGING_FACE_INFERENCE
            clean.startsWith("csk-") -> AiProvider.CEREBRAS
            clean.startsWith("nvapi-") -> AiProvider.NVIDIA_NIM
            clean.startsWith("fw_") -> AiProvider.FIREWORKS
            clean.startsWith("github_pat_") -> AiProvider.GITHUB_MODELS
            clean.startsWith("sk-proj-") || clean.startsWith("sk-svcacct-") -> AiProvider.OPEN_AI
            else -> null
        }
    }

    /**
     * Validates whether the key matches the selected provider.
     * Returns an explanation string if a mismatch is evident, or null if compatible.
     */
    fun checkProviderMismatch(provider: AiProvider, rawKey: String): String? {
        val key = cleanApiKey(rawKey)
        if (key.isBlank()) return "API-ключ не введён."

        // Gemini key pasted into non-Gemini provider
        if (key.startsWith("AIzaSy") && provider != AiProvider.GEMINI) {
            return "Введённый ключ начинается с «AIzaSy» — это ключ от Google Gemini. Выберите провайдера «Google Gemini»."
        }

        // Non-Gemini key pasted into Gemini
        if (provider == AiProvider.GEMINI && !key.startsWith("AIzaSy")) {
            return "Для Google Gemini ключ должен начинаться с «AIzaSy». Если это ключ от DeepSeek или OpenAI (начинается с «sk-»), выберите соответствующего провайдера."
        }

        // Groq key pasted into non-Groq provider
        if (key.startsWith("gsk_") && provider != AiProvider.GROQ) {
            return "Введённый ключ начинается с «gsk_» — это ключ от Groq. Выберите провайдера «Groq»."
        }

        // Anthropic key pasted into non-Anthropic provider
        if (key.startsWith("sk-ant-") && provider != AiProvider.ANTHROPIC) {
            return "Введённый ключ начинается с «sk-ant-» — это ключ от Anthropic Claude. Выберите провайдера «Anthropic Claude»."
        }

        // OpenRouter key pasted into non-OpenRouter provider
        if (key.startsWith("sk-or-v1-") && provider != AiProvider.OPEN_ROUTER) {
            return "Введённый ключ начинается с «sk-or-v1-» — это ключ от OpenRouter. Выберите провайдера «OpenRouter»."
        }

        // Hugging Face token
        if (key.startsWith("hf_") && provider != AiProvider.HUGGING_FACE_INFERENCE) {
            return "Введённый токен начинается с «hf_» — это ключ Hugging Face Inference. Выберите «Hugging Face Inference»."
        }

        return null
    }
}
