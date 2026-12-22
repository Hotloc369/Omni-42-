package com.example.data.model

enum class AppThemeMode(val displayName: String) {
    SYSTEM("Системная"),
    LIGHT("Светлая"),
    DARK("Тёмная")
}

enum class AiCompany(
    val displayName: String,
    val shortLabel: String
) {
    ALL("Все компании", "Все"),
    OPENAI("OpenAI", "OpenAI"),
    GOOGLE("Google (Gemini / Gemma)", "Google"),
    ANTHROPIC("Anthropic (Claude)", "Anthropic"),
    XAI("xAI (Grok)", "xAI"),
    DEEPSEEK("DeepSeek", "DeepSeek"),
    META("Meta (Llama)", "Meta"),
    ALIBABA("Alibaba (Qwen)", "Alibaba"),
    MISTRAL("Mistral AI", "Mistral"),
    MICROSOFT("Microsoft (Phi)", "Microsoft"),
    MOONSHOT("Moonshot AI (Kimi)", "Kimi"),
    ZHIPU("Zhipu AI (GLM)", "GLM"),
    COHERE("Cohere", "Cohere"),
    PERPLEXITY("Perplexity", "Perplexity"),
    NVIDIA("NVIDIA", "NVIDIA"),
    HUGGINGFACE("Hugging Face (SmolLM)", "HF"),
    RUSSIAN("Российские (Vikhr / Saiga / T-Lite)", "RU ИИ"),
    COGNITIVE("Dolphin / Без цензуры", "Dolphin"),
    CUSTOM("Свои / Локальные", "Свои")
}

data class CompanyCatalogModel(
    val company: AiCompany,
    val provider: AiProvider,
    val modelId: String,
    val isLocal: Boolean = false
)

enum class AiProvider(
    val displayName: String,
    val defaultModel: String,
    val defaultBaseUrl: String,
    val popularModels: List<String>,
    val primaryCompany: AiCompany = AiCompany.CUSTOM
) {
    OPEN_AI(
        "OpenAI",
        "gpt-6.2-sol",
        "https://api.openai.com/v1",
        listOf(
            "gpt-6.5",
            "gpt-6.2-sol",
            "gpt-6.2-astra",
            "gpt-6.2-luna",
            "gpt-6",
            "o5-mini",
            "o4",
            "gpt-5.3",
            "gpt-5.2",
            "gpt-5.2-pro",
            "gpt-5.1",
            "gpt-5",
            "gpt-5-mini",
            "gpt-5-nano",
            "gpt-4.5-preview",
            "gpt-4.1",
            "gpt-4.1-mini",
            "o4-mini",
            "o3",
            "o3-pro",
            "o3-mini",
            "gpt-4o"
        ),
        AiCompany.OPENAI
    ),
    ANTHROPIC(
        "Anthropic Claude",
        "claude-sonnet-5-5",
        "https://api.anthropic.com/v1",
        listOf(
            "claude-opus-5-5",
            "claude-sonnet-5-5",
            "claude-haiku-5-5",
            "claude-fable-5-2",
            "claude-opus-4-6",
            "claude-sonnet-4-6",
            "claude-opus-4-5",
            "claude-sonnet-4-5",
            "claude-haiku-4-5-20251001",
            "claude-opus-4-20250514",
            "claude-sonnet-4-20250514",
            "claude-3-7-sonnet-20250219"
        ),
        AiCompany.ANTHROPIC
    ),
    GEMINI(
        "Google Gemini",
        "gemini-4-flash",
        "https://generativelanguage.googleapis.com/v1beta",
        listOf(
            "gemini-4-pro",
            "gemini-4-flash",
            "gemini-4-flash-lite",
            "gemini-4-ultra",
            "gemini-4-hydrogen",
            "gemma-4-27b-it",
            "gemma-4-12b-it",
            "gemma-4-4b-it",
            "gemma-4-1b-it",
            "gemini-3.8-pro",
            "gemini-3.8-flash",
            "gemini-3.8-flash-lite",
            "gemini-3.5-flash",
            "gemini-3.1-pro",
            "gemini-3-flash",
            "gemini-2.5-pro",
            "gemini-2.5-flash",
            "gemma-3-27b-it",
            "gemma-3-12b-it",
            "gemma-3-4b-it"
        ),
        AiCompany.GOOGLE
    ),
    X_AI(
        "xAI / Grok",
        "grok-5",
        "https://api.x.ai/v1",
        listOf(
            "grok-5",
            "grok-5-fast",
            "grok-4.7",
            "grok-4.7-latest",
            "grok-4.7-reasoning",
            "grok-4.6",
            "grok-4.5",
            "grok-4",
            "grok-4-fast",
            "grok-4-heavy",
            "grok-code-fast-1",
            "grok-3"
        ),
        AiCompany.XAI
    ),
    DEEPSEEK(
        "DeepSeek",
        "deepseek-v4-pro",
        "https://api.deepseek.com",
        listOf(
            "deepseek-v4-pro",
            "deepseek-v4",
            "deepseek-r2",
            "deepseek-flash",
            "deepseek-v3.2",
            "deepseek-v3.1",
            "deepseek-chat",
            "deepseek-reasoner",
            "deepseek-r1",
            "deepseek-coder"
        ),
        AiCompany.DEEPSEEK
    ),
    GROQ(
        "Groq (сверхбыстрый)",
        "meta-llama/llama-4-maverick-17b-128e-instruct",
        "https://api.groq.com/openai/v1",
        listOf(
            "meta-llama/llama-4-maverick-17b-128e-instruct",
            "meta-llama/llama-4-scout-17b-16e-instruct",
            "qwen/qwen3.8-27b",
            "qwen/qwen3-32b",
            "openai/gpt-oss-120b",
            "openai/gpt-oss-20b",
            "moonshotai/kimi-k2-instruct",
            "deepseek-r1-distill-llama-70b",
            "llama-3.3-70b-versatile",
            "llama-3.1-8b-instant",
            "llama-3.2-90b-vision-preview",
            "gemma2-9b-it",
            "mixtral-8x7b-32768"
        ),
        AiCompany.META
    ),
    OPEN_ROUTER(
        "OpenRouter",
        "openrouter/free",
        "https://openrouter.ai/api/v1",
        listOf(
            "openrouter/free",
            "openai/gpt-6.5",
            "openai/gpt-6.2-sol",
            "openai/gpt-5.2",
            "openai/o5-mini",
            "anthropic/claude-opus-5.5",
            "anthropic/claude-sonnet-5.5",
            "google/gemini-4-pro",
            "google/gemini-4-flash",
            "google/gemini-4-hydrogen",
            "google/gemini-3.8-flash",
            "x-ai/grok-5",
            "x-ai/grok-4.7",
            "deepseek/deepseek-v4-pro",
            "deepseek/deepseek-r2",
            "deepseek/deepseek-flash",
            "qwen/qwen4-max",
            "qwen/qwen4-235b-a22b",
            "qwen/qwen4-32b",
            "qwen/qwen3-235b-a22b",
            "qwen/qwen3-32b:free",
            "meta-llama/llama-4.5-maverick",
            "meta-llama/llama-4-maverick",
            "meta-llama/llama-4-scout:free",
            "mistralai/mistral-large-3",
            "moonshotai/kimi-k3",
            "z-ai/glm-5",
            "perplexity/sonar-pro"
        ),
        AiCompany.OPENAI
    ),
    MISTRAL(
        "Mistral AI",
        "mistral-large-3",
        "https://api.mistral.ai/v1",
        listOf(
            "mistral-large-3",
            "mistral-large-latest",
            "mistral-medium-latest",
            "mistral-small-latest",
            "magistral-medium-latest",
            "codestral-latest",
            "devstral-small-latest",
            "pixtral-large-latest",
            "ministral-8b-latest",
            "ministral-3b-latest"
        ),
        AiCompany.MISTRAL
    ),
    PERPLEXITY(
        "Perplexity AI",
        "sonar",
        "https://api.perplexity.ai",
        listOf(
            "sonar",
            "sonar-pro",
            "sonar-reasoning",
            "sonar-reasoning-pro",
            "sonar-deep-research"
        ),
        AiCompany.PERPLEXITY
    ),
    TOGETHER(
        "Together AI",
        "meta-llama/Llama-4-Maverick-17B-128E-Instruct-FP8",
        "https://api.together.xyz/v1",
        listOf(
            "meta-llama/Llama-4-Maverick-17B-128E-Instruct-FP8",
            "meta-llama/Llama-4-Scout-17B-16E-Instruct",
            "deepseek-ai/DeepSeek-V4.1-Flash",
            "deepseek-ai/DeepSeek-R1",
            "deepseek-ai/DeepSeek-V3",
            "Qwen/Qwen3-235B-A22B-Instruct-FP8",
            "Qwen/Qwen2.5-Coder-32B-Instruct",
            "meta-llama/Llama-3.3-70B-Instruct-Turbo",
            "mistralai/Mixtral-8x22B-Instruct-v0.1"
        ),
        AiCompany.META
    ),
    COHERE(
        "Cohere",
        "command-a-03-2025",
        "https://api.cohere.com/v2",
        listOf(
            "command-a-03-2025",
            "command-a-reasoning-08-2025",
            "command-r-plus-08-2024",
            "command-r-08-2024",
            "command-r7b-12-2024"
        ),
        AiCompany.COHERE
    ),
    QWEN_ALIBABA(
        "Qwen (Alibaba Cloud)",
        "qwen4-max",
        "https://dashscope-intl.aliyuncs.com/compatible-mode/v1",
        listOf(
            "qwen4-max",
            "qwen4-plus",
            "qwen4-turbo",
            "qwen4-235b-a22b",
            "qwen4-32b",
            "qwen4-coder-32b",
            "qwen3.5-plus",
            "qwen3.5-72b",
            "qwen3-max",
            "qwen3-235b-a22b",
            "qwen3-32b",
            "qwen-max",
            "qwen-plus",
            "qwen-turbo",
            "qwq-32b",
            "qwen2.5-72b-instruct",
            "qwen-vl-max"
        ),
        AiCompany.ALIBABA
    ),
    MOONSHOT(
        "Moonshot AI (Kimi)",
        "kimi-k3",
        "https://api.moonshot.ai/v1",
        listOf(
            "kimi-k3",
            "kimi-k2.5",
            "kimi-k2-0711-preview",
            "kimi-latest",
            "moonshot-v1-128k"
        ),
        AiCompany.MOONSHOT
    ),
    ZHIPU_GLM(
        "Zhipu AI (GLM)",
        "glm-5",
        "https://open.bigmodel.cn/api/paas/v4",
        listOf(
            "glm-5",
            "glm-4.7",
            "glm-4.5",
            "glm-4-plus",
            "glm-4-air",
            "glm-4-flash",
            "glm-z1-air"
        ),
        AiCompany.ZHIPU
    ),
    HUGGING_FACE_INFERENCE(
        "Hugging Face Inference",
        "Qwen/Qwen3-32B",
        "https://router.huggingface.co/v1",
        listOf(
            "Qwen/Qwen3-32B",
            "Qwen/Qwen2.5-72B-Instruct",
            "deepseek-ai/DeepSeek-R1",
            "deepseek-ai/DeepSeek-V3",
            "meta-llama/Llama-3.3-70B-Instruct",
            "google/gemma-3-27b-it",
            "mistralai/Mistral-Small-24B-Instruct-2501"
        ),
        AiCompany.HUGGINGFACE
    ),
    FIREWORKS(
        "Fireworks AI",
        "accounts/fireworks/models/deepseek-v3p1",
        "https://api.fireworks.ai/inference/v1",
        listOf(
            "accounts/fireworks/models/deepseek-v3p1",
            "accounts/fireworks/models/deepseek-r1",
            "accounts/fireworks/models/llama4-maverick-instruct-basic",
            "accounts/fireworks/models/llama-v3p3-70b-instruct",
            "accounts/fireworks/models/qwen3-235b-a22b"
        ),
        AiCompany.DEEPSEEK
    ),
    CEREBRAS(
        "Cerebras (сверхбыстрый)",
        "llama-3.3-70b",
        "https://api.cerebras.ai/v1",
        listOf(
            "llama-3.3-70b",
            "llama-4-scout-17b-16e-instruct",
            "qwen-3-32b",
            "deepseek-r1-distill-llama-70b",
            "llama3.1-8b"
        ),
        AiCompany.META
    ),
    SAMBANOVA(
        "SambaNova Cloud",
        "Meta-Llama-3.3-70B-Instruct",
        "https://api.sambanova.ai/v1",
        listOf(
            "Meta-Llama-3.3-70B-Instruct",
            "DeepSeek-R1",
            "DeepSeek-V3-0324",
            "Qwen3-32B",
            "Llama-4-Maverick-17B-128E-Instruct"
        ),
        AiCompany.META
    ),
    NVIDIA_NIM(
        "NVIDIA NIM",
        "nvidia/llama-3.1-nemotron-70b-instruct",
        "https://integrate.api.nvidia.com/v1",
        listOf(
            "nvidia/llama-3.1-nemotron-70b-instruct",
            "nvidia/llama-3.3-nemotron-super-49b-v1",
            "deepseek-ai/deepseek-r1",
            "qwen/qwen3-235b-a22b",
            "meta/llama-4-maverick-17b-128e-instruct"
        ),
        AiCompany.NVIDIA
    ),
    GITHUB_MODELS(
        "GitHub Models",
        "openai/gpt-4.1",
        "https://models.inference.ai.azure.com",
        listOf(
            "openai/gpt-4.1",
            "openai/gpt-4o",
            "openai/o3-mini",
            "deepseek/DeepSeek-R1",
            "meta/Llama-4-Maverick-17B-128E-Instruct-FP8",
            "xai/grok-3"
        ),
        AiCompany.MICROSOFT
    ),
    OLLAMA(
        "Ollama / Локальный сервер",
        "qwen4",
        "http://10.0.2.2:11434/v1",
        listOf(
            "qwen4",
            "gemma4",
            "llama4",
            "deepseek-r2",
            "qwen3",
            "qwen2.5:7b",
            "deepseek-r1:8b",
            "gemma3",
            "phi4-mini",
            "mistral",
            "llama3.2"
        ),
        AiCompany.CUSTOM
    ),
    LM_STUDIO(
        "LM Studio (ПК / LAN)",
        "local-model",
        "http://127.0.0.1:1234/v1",
        listOf("local-model", "qwen3-8b", "llama-3.2-3b-instruct", "gemma-3-4b-it"),
        AiCompany.CUSTOM
    ),
    LOCAL_ON_DEVICE(
        "Локальный ИИ (GGUF в телефоне)",
        "local-gguf",
        "",
        emptyList(),
        AiCompany.CUSTOM
    ),
    CUSTOM(
        "Свой сервер (OpenAI API)",
        "custom-model",
        "https://api.openai.com/v1",
        listOf("custom-model", "vllm-model", "local-model"),
        AiCompany.CUSTOM
    )
}

fun inferAiCompany(modelId: String, provider: AiProvider? = null): AiCompany {
    val lower = modelId.lowercase()
    return when {
        lower.contains("gpt") || lower.contains("openai/") || lower.startsWith("o1") ||
            lower.startsWith("o3") || lower.startsWith("o4") -> AiCompany.OPENAI
        lower.contains("claude") || lower.contains("anthropic") -> AiCompany.ANTHROPIC
        lower.contains("gemini") || lower.contains("gemma") || lower.contains("google") -> AiCompany.GOOGLE
        lower.contains("grok") || lower.contains("x-ai/") || lower.contains("xai/") -> AiCompany.XAI
        lower.contains("deepseek") -> AiCompany.DEEPSEEK
        lower.contains("nemotron") || lower.contains("nvidia") -> AiCompany.NVIDIA
        lower.contains("llama") || lower.contains("meta") -> {
            if (lower.contains("vikhr") || lower.contains("saiga")) AiCompany.RUSSIAN
            else if (lower.contains("dolphin")) AiCompany.COGNITIVE
            else AiCompany.META
        }
        lower.contains("qwen") || lower.contains("qwq") -> AiCompany.ALIBABA
        lower.contains("mistral") || lower.contains("ministral") || lower.contains("mixtral") ||
            lower.contains("codestral") || lower.contains("devstral") || lower.contains("pixtral") ||
            lower.contains("magistral") -> AiCompany.MISTRAL
        lower.contains("phi") || lower.contains("microsoft") -> AiCompany.MICROSOFT
        lower.contains("kimi") || lower.contains("moonshot") -> AiCompany.MOONSHOT
        lower.contains("glm") || lower.contains("zhipu") || lower.contains("z-ai") -> AiCompany.ZHIPU
        lower.contains("command") || lower.contains("cohere") -> AiCompany.COHERE
        lower.contains("sonar") || lower.contains("perplexity") -> AiCompany.PERPLEXITY
        lower.contains("smollm") || lower.contains("huggingface") -> AiCompany.HUGGINGFACE
        lower.contains("vikhr") || lower.contains("saiga") || lower.contains("t-lite") ||
            lower.contains("t-pro") || lower.contains("gigachat") || lower.contains("yandex") ||
            lower.contains("t-tech") -> AiCompany.RUSSIAN
        lower.contains("dolphin") || lower.contains("cognitive") -> AiCompany.COGNITIVE
        provider != null && provider != AiProvider.OPEN_ROUTER && provider != AiProvider.GROQ &&
            provider != AiProvider.TOGETHER && provider != AiProvider.HUGGING_FACE_INFERENCE &&
            provider != AiProvider.FIREWORKS && provider != AiProvider.CEREBRAS &&
            provider != AiProvider.SAMBANOVA && provider != AiProvider.NVIDIA_NIM &&
            provider != AiProvider.GITHUB_MODELS && provider != AiProvider.OLLAMA &&
            provider != AiProvider.LM_STUDIO -> provider.primaryCompany
        else -> AiCompany.CUSTOM
    }
}

fun buildCompanyCatalogEntries(
    fetchedModels: List<String> = emptyList(),
    currentProvider: AiProvider = AiProvider.OPEN_AI,
    localModelNames: List<String> = emptyList()
): List<CompanyCatalogModel> {
    val entries = mutableListOf<CompanyCatalogModel>()
    val seen = HashSet<String>()

    localModelNames.forEach { localName ->
        val company = inferAiCompany(localName, AiProvider.LOCAL_ON_DEVICE)
        val key = "${company.name}|LOCAL|$localName"
        if (seen.add(key)) {
            entries.add(CompanyCatalogModel(company, AiProvider.LOCAL_ON_DEVICE, localName, isLocal = true))
        }
    }

    AiProvider.values().forEach { provider ->
        if (provider != AiProvider.LOCAL_ON_DEVICE) {
            val models = if (provider == currentProvider) {
                (provider.popularModels + fetchedModels).distinct()
            } else {
                provider.popularModels
            }
            models.forEach { modelId ->
                val company = inferAiCompany(modelId, provider)
                val key = "${company.name}|${provider.name}|$modelId"
                if (seen.add(key)) {
                    entries.add(CompanyCatalogModel(company, provider, modelId, isLocal = false))
                }
            }
        }
    }
    return entries
}

data class AiConfig(
    val provider: AiProvider = AiProvider.OPEN_AI,
    val apiKey: String = "",
    val customBaseUrl: String = "https://api.openai.com/v1",
    val model: String = "gpt-6.2-sol",
    val systemPrompt: String = "Ты — Omni, умный голосовой ассистент для смартфона. Ты умеешь отвечать на любые вопросы, видеть экран при включённой трансляции и управлять телефоном (фонарик, приложения, таймеры, будильники, громкость, клики, скролл и ввод текста в приложениях). Если пользователь даёт одну или много команд сразу, добавь все нужные теги [[ACTION:...]] по порядку и кратко подтверди.",
    val voiceFeedbackEnabled: Boolean = true,
    val floatingOverlayEnabled: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val hasAccount: Boolean = false,
    val usingAccount: Boolean = false,
    val keyNeedsReentry: Boolean = false,
    val shareScreen: Boolean = false,
    val shareMemory: Boolean = false,
    val pluginDeviceControl: Boolean = false,
    val pluginWebSearch: Boolean = true,
    val pluginFileAnalysis: Boolean = true,
    val pluginVision: Boolean = true,
    val activeLocalModelId: String = "",
    val keepLocalModelInMemory: Boolean = true
)
