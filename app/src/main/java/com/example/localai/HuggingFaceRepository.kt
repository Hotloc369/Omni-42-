package com.example.localai

import android.content.Context
import com.example.data.model.AiCompany
import com.example.data.model.inferAiCompany
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

enum class ModelLibrarySource(val label: String) {
    ALL("Все сайты"),
    HUGGING_FACE("Hugging Face"),
    OLLAMA_REGISTRY("Ollama Library"),
    MODELSCOPE("ModelScope"),
    GITHUB_RELEASES("GitHub GGUF")
}

enum class HfCatalogCategory(val label: String) {
    ALL("Все"),
    ULTRA_LIGHT("Лёгкие (<2B)"),
    BALANCED("2B–4B"),
    FLAGSHIP("7B–14B"),
    RUSSIAN("Русские"),
    REASONING("Рассуждения"),
    CODING("Код"),
    TRENDING_API("Топ с сайтов")
}

data class HfModelSummary(
    val repoId: String,
    val author: String,
    val downloads: Long,
    val likes: Int,
    val tagHint: String = "",
    val categories: Set<HfCatalogCategory> = setOf(HfCatalogCategory.ALL),
    val source: ModelLibrarySource = ModelLibrarySource.HUGGING_FACE,
    val company: AiCompany = inferAiCompany(repoId)
)

data class HfGgufFile(
    val repoId: String,
    val fileName: String,
    val sizeBytes: Long,
    val quantization: String,
    val downloadUrl: String,
    val source: ModelLibrarySource = ModelLibrarySource.HUGGING_FACE
)

data class ModelDownloadProgress(
    val key: String,
    val fileName: String,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val speedMbps: Float
) {
    val percent: Int
        get() = if (totalBytes > 0L) ((bytesDownloaded * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0
}

class HuggingFaceRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .build()

    /**
     * Multi-library curated catalog spanning Hugging Face, Ollama Library, ModelScope, and GitHub GGUF releases,
     * indexed by creator AiCompany.
     */
    private val catalogClient = client.newBuilder().callTimeout(12, TimeUnit.SECONDS).build()

    val popularMobileRepos: List<HfModelSummary> = listOf(
        // ================= ALIBABA (QWEN) =================
        HfModelSummary(
            repoId = "Qwen/Qwen4-1.7B-GGUF",
            author = "Alibaba Qwen",
            downloads = 0L,
            likes = 0,
            tagHint = "1.7B • Новейшая Qwen 4, максимальная скорость и ум (4+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.RUSSIAN, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "Qwen/Qwen4-4B-GGUF",
            author = "Alibaba Qwen",
            downloads = 0L,
            likes = 0,
            tagHint = "4B • Флагманская мобильная Qwen 4 (6–8 ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED, HfCatalogCategory.RUSSIAN, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "Qwen/Qwen3.5-4B-GGUF",
            author = "Alibaba Qwen",
            downloads = 0L,
            likes = 0,
            tagHint = "4B • Qwen 3.5 Instruct + Thinking (6–8 ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED, HfCatalogCategory.RUSSIAN, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "Qwen/Qwen3-0.6B-GGUF",
            author = "Alibaba Qwen",
            downloads = 0L,
            likes = 0,
            tagHint = "0.6B • Лёгкая Qwen3, летает на любом телефоне (3+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.RUSSIAN, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "Qwen/Qwen3-1.7B-GGUF",
            author = "Alibaba Qwen",
            downloads = 0L,
            likes = 0,
            tagHint = "1.7B • Qwen3 с режимом thinking, отличный русский (4+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.RUSSIAN, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "Qwen/Qwen2.5-0.5B-Instruct-GGUF",
            author = "Alibaba Qwen",
            downloads = 0L,
            likes = 0,
            tagHint = "0.5B • Мини-модель для слабых устройств (2+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "Qwen/Qwen2.5-1.5B-Instruct-GGUF",
            author = "Alibaba Qwen",
            downloads = 0L,
            likes = 0,
            tagHint = "1.5B • Отличный русский язык и команды (4–6 ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.RUSSIAN),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF",
            author = "Alibaba Qwen",
            downloads = 0L,
            likes = 0,
            tagHint = "1.5B • Программирование и скрипты офлайн (4–6 ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.CODING),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "Qwen/Qwen3-4B-GGUF",
            author = "Alibaba Qwen",
            downloads = 0L,
            likes = 0,
            tagHint = "4B • Мощная Qwen3 с рассуждением, топ русский (6–8 ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED, HfCatalogCategory.RUSSIAN, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "Qwen/Qwen2.5-3B-Instruct-GGUF",
            author = "Alibaba Qwen",
            downloads = 0L,
            likes = 0,
            tagHint = "3B • Лучший баланс качества, команд и скорости (6–8 ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED, HfCatalogCategory.RUSSIAN),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "Qwen/Qwen2.5-Coder-3B-Instruct-GGUF",
            author = "Alibaba Qwen",
            downloads = 0L,
            likes = 0,
            tagHint = "3B • Программирование на Python/Kotlin/JS (6–8 ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED, HfCatalogCategory.CODING),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "Qwen/Qwen3-8B-GGUF",
            author = "Alibaba Qwen",
            downloads = 0L,
            likes = 0,
            tagHint = "8B • Флагманская Qwen3 для мощных смартфонов (12+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.FLAGSHIP, HfCatalogCategory.RUSSIAN, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "Qwen/Qwen2.5-7B-Instruct-GGUF",
            author = "Alibaba Qwen",
            downloads = 0L,
            likes = 0,
            tagHint = "7B • Высочайшее качество диалога и русского (12+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.FLAGSHIP, HfCatalogCategory.RUSSIAN),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "Qwen/Qwen2.5-Coder-7B-Instruct-GGUF",
            author = "Alibaba Qwen",
            downloads = 0L,
            likes = 0,
            tagHint = "7B • Мощный кодер Qwen2.5-Coder (12+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.FLAGSHIP, HfCatalogCategory.CODING),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.ALIBABA
        ),

        // ================= META (LLAMA) =================
        HfModelSummary(
            repoId = "bartowski/Llama-3.2-1B-Instruct-GGUF",
            author = "Meta (via bartowski)",
            downloads = 0L,
            likes = 0,
            tagHint = "1B • Meta Llama 3.2, мгновенный отклик (4+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.META
        ),
        HfModelSummary(
            repoId = "bartowski/Llama-3.2-3B-Instruct-GGUF",
            author = "Meta (via bartowski)",
            downloads = 0L,
            likes = 0,
            tagHint = "3B • Meta Llama 3.2 для мобильных устройств (6–8 ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.META
        ),
        HfModelSummary(
            repoId = "bartowski/Meta-Llama-3.1-8B-Instruct-GGUF",
            author = "Meta (via bartowski)",
            downloads = 0L,
            likes = 0,
            tagHint = "8B • Классика Meta Llama 3.1 (12+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.FLAGSHIP),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.META
        ),

        // ================= GOOGLE (GEMMA) =================
        HfModelSummary(
            repoId = "bartowski/google_gemma-4-1b-it-GGUF",
            author = "Google (via bartowski)",
            downloads = 0L,
            likes = 0,
            tagHint = "1B • Новейшая Google Gemma 4 для смартфонов (4+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.RUSSIAN),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.GOOGLE
        ),
        HfModelSummary(
            repoId = "bartowski/google_gemma-4-4b-it-GGUF",
            author = "Google (via bartowski)",
            downloads = 0L,
            likes = 0,
            tagHint = "4B • Google Gemma 4 4B с отличным русским (8+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED, HfCatalogCategory.RUSSIAN),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.GOOGLE
        ),
        HfModelSummary(
            repoId = "bartowski/google_gemma-3-1b-it-GGUF",
            author = "Google (via bartowski)",
            downloads = 0L,
            likes = 0,
            tagHint = "1B • Google Gemma 3 для смартфонов (4+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.RUSSIAN),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.GOOGLE
        ),
        HfModelSummary(
            repoId = "bartowski/google_gemma-3-4b-it-GGUF",
            author = "Google (via bartowski)",
            downloads = 0L,
            likes = 0,
            tagHint = "4B • Новая Google Gemma 3 4B (8+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED, HfCatalogCategory.RUSSIAN),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.GOOGLE
        ),
        HfModelSummary(
            repoId = "bartowski/gemma-2-2b-it-GGUF",
            author = "Google (via bartowski)",
            downloads = 0L,
            likes = 0,
            tagHint = "2B • Лёгкая Google Gemma 2 (6+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.GOOGLE
        ),
        HfModelSummary(
            repoId = "bartowski/gemma-2-9b-it-GGUF",
            author = "Google (via bartowski)",
            downloads = 0L,
            likes = 0,
            tagHint = "9B • Google Gemma 2 9B (12–16 ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.FLAGSHIP),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.GOOGLE
        ),
        HfModelSummary(
            repoId = "unsloth/gemma-3-12b-it-GGUF",
            author = "Google (via unsloth)",
            downloads = 0L,
            likes = 0,
            tagHint = "12B • Google Gemma 3 12B (16+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.FLAGSHIP, HfCatalogCategory.RUSSIAN),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.GOOGLE
        ),

        // ================= DEEPSEEK =================
        HfModelSummary(
            repoId = "bartowski/DeepSeek-R1-Distill-Qwen-1.5B-GGUF",
            author = "DeepSeek (via bartowski)",
            downloads = 0L,
            likes = 0,
            tagHint = "1.5B • Рассуждающая DeepSeek-R1 для телефона (4–6 ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.DEEPSEEK
        ),
        HfModelSummary(
            repoId = "bartowski/DeepSeek-R1-Distill-Qwen-7B-GGUF",
            author = "DeepSeek (via bartowski)",
            downloads = 0L,
            likes = 0,
            tagHint = "7B • Глубокое рассуждение DeepSeek-R1 (12+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.FLAGSHIP, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.DEEPSEEK
        ),
        HfModelSummary(
            repoId = "bartowski/DeepSeek-R1-Distill-Llama-8B-GGUF",
            author = "DeepSeek (via bartowski)",
            downloads = 0L,
            likes = 0,
            tagHint = "8B • DeepSeek-R1 на базе Llama 3.1 (12+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.FLAGSHIP, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.DEEPSEEK
        ),

        // ================= MICROSOFT (PHI) =================
        HfModelSummary(
            repoId = "bartowski/Phi-4-mini-instruct-GGUF",
            author = "Microsoft (via bartowski)",
            downloads = 0L,
            likes = 0,
            tagHint = "3.8B • Microsoft Phi-4 Mini: математика и логика (8+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED, HfCatalogCategory.REASONING, HfCatalogCategory.CODING),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.MICROSOFT
        ),
        HfModelSummary(
            repoId = "bartowski/Phi-3.5-mini-instruct-GGUF",
            author = "Microsoft (via bartowski)",
            downloads = 0L,
            likes = 0,
            tagHint = "3.8B • Логика и код от Microsoft (8+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED, HfCatalogCategory.CODING),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.MICROSOFT
        ),

        // ================= MISTRAL AI =================
        HfModelSummary(
            repoId = "bartowski/Ministral-3B-Instruct-GGUF",
            author = "Mistral AI",
            downloads = 0L,
            likes = 0,
            tagHint = "3B • Быстрая мобильная модель от Mistral AI (6–8 ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.MISTRAL
        ),
        HfModelSummary(
            repoId = "bartowski/Mistral-7B-Instruct-v0.3-GGUF",
            author = "Mistral AI",
            downloads = 0L,
            likes = 0,
            tagHint = "7B • Mistral 7B v0.3 (12+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.FLAGSHIP),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.MISTRAL
        ),
        HfModelSummary(
            repoId = "bartowski/Mistral-Nemo-Instruct-2407-GGUF",
            author = "Mistral AI",
            downloads = 0L,
            likes = 0,
            tagHint = "12B • Mistral Nemo для длинного контекста (16+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.FLAGSHIP),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.MISTRAL
        ),

        // ================= HUGGING FACE =================
        HfModelSummary(
            repoId = "HuggingFaceTB/SmolLM2-135M-Instruct-GGUF",
            author = "Hugging Face",
            downloads = 0L,
            likes = 0,
            tagHint = "135M • Сверхбыстрая нано-модель (~100 МБ) для любых телефонов",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.HUGGINGFACE
        ),
        HfModelSummary(
            repoId = "HuggingFaceTB/SmolLM2-360M-Instruct-GGUF",
            author = "Hugging Face",
            downloads = 0L,
            likes = 0,
            tagHint = "360M • Экстремально быстрая микро-модель (2+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.HUGGINGFACE
        ),
        HfModelSummary(
            repoId = "HuggingFaceTB/SmolLM2-1.7B-Instruct-GGUF",
            author = "Hugging Face",
            downloads = 0L,
            likes = 0,
            tagHint = "1.7B • Компактная и быстрая от HuggingFace (4+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.HUGGINGFACE
        ),

        // ================= RUSSIAN MODELS =================
        HfModelSummary(
            repoId = "NikolayKozloff/Vikhr-Llama-3.2-1B-instruct-GGUF",
            author = "Vikhr / RU",
            downloads = 0L,
            likes = 0,
            tagHint = "1B • Русскоязычный Вихрь на базе Llama 3.2 (4+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.RUSSIAN),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.RUSSIAN
        ),
        HfModelSummary(
            repoId = "IlyaGusev/saiga_llama3_8b_gguf",
            author = "Saiga / RU",
            downloads = 0L,
            likes = 0,
            tagHint = "8B • Русскоязычная Saiga Llama 3 (12+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.FLAGSHIP, HfCatalogCategory.RUSSIAN),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.RUSSIAN
        ),
        HfModelSummary(
            repoId = "Vikhrmodels/Vikhr-Nemo-12B-Instruct-R-21-09-24-GGUF",
            author = "Vikhrmodels",
            downloads = 0L,
            likes = 0,
            tagHint = "12B • Топовая русскоязычная модель Вихрь (16+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.FLAGSHIP, HfCatalogCategory.RUSSIAN),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.RUSSIAN
        ),
        HfModelSummary(
            repoId = "t-tech/T-lite-instruct-0.1-GGUF",
            author = "T-Tech / RU",
            downloads = 0L,
            likes = 0,
            tagHint = "7B • Русскоязычная T-lite Instruct (12+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.FLAGSHIP, HfCatalogCategory.RUSSIAN),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.RUSSIAN
        ),

        // ================= COGNITIVE / DOLPHIN =================
        HfModelSummary(
            repoId = "bartowski/Dolphin3.0-Llama3.2-3B-GGUF",
            author = "Cognitive Computations",
            downloads = 0L,
            likes = 0,
            tagHint = "3B • Dolphin 3.0 без лишней цензуры (6–8 ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.COGNITIVE
        ),
        HfModelSummary(
            repoId = "bartowski/Dolphin3.0-Llama3.1-8B-GGUF",
            author = "Cognitive Computations",
            downloads = 0L,
            likes = 0,
            tagHint = "8B • Dolphin 3.0 8B без ограничений (12+ ГБ ОЗУ)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.FLAGSHIP),
            source = ModelLibrarySource.HUGGING_FACE,
            company = AiCompany.COGNITIVE
        ),

        // ================= OLLAMA LIBRARY REGISTRY =================
        HfModelSummary(
            repoId = "ollama:qwen4",
            author = "Alibaba (Ollama)",
            downloads = 0L,
            likes = 0,
            tagHint = "Ollama • Qwen 4 (1.7B, 4B, 8B) напрямую из registry.ollama.ai",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.BALANCED, HfCatalogCategory.RUSSIAN, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.OLLAMA_REGISTRY,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "ollama:gemma4",
            author = "Google (Ollama)",
            downloads = 0L,
            likes = 0,
            tagHint = "Ollama • Google Gemma 4 (1B, 4B, 12B) прямой GGUF",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.BALANCED, HfCatalogCategory.RUSSIAN),
            source = ModelLibrarySource.OLLAMA_REGISTRY,
            company = AiCompany.GOOGLE
        ),
        HfModelSummary(
            repoId = "ollama:qwen3",
            author = "Alibaba (Ollama)",
            downloads = 0L,
            likes = 0,
            tagHint = "Ollama • Qwen3 (0.6B, 1.7B, 4B, 8B) напрямую из registry.ollama.ai",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.BALANCED, HfCatalogCategory.RUSSIAN, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.OLLAMA_REGISTRY,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "ollama:qwen2.5",
            author = "Alibaba (Ollama)",
            downloads = 0L,
            likes = 0,
            tagHint = "Ollama • Qwen 2.5 (0.5B, 1.5B, 3B, 7B) прямой GGUF-слой",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.BALANCED, HfCatalogCategory.RUSSIAN),
            source = ModelLibrarySource.OLLAMA_REGISTRY,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "ollama:llama3.2",
            author = "Meta (Ollama)",
            downloads = 0L,
            likes = 0,
            tagHint = "Ollama • Meta Llama 3.2 (1B, 3B) прямой GGUF",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.BALANCED),
            source = ModelLibrarySource.OLLAMA_REGISTRY,
            company = AiCompany.META
        ),
        HfModelSummary(
            repoId = "ollama:gemma3",
            author = "Google (Ollama)",
            downloads = 0L,
            likes = 0,
            tagHint = "Ollama • Google Gemma 3 (1B, 4B, 12B) прямой GGUF",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.BALANCED, HfCatalogCategory.RUSSIAN),
            source = ModelLibrarySource.OLLAMA_REGISTRY,
            company = AiCompany.GOOGLE
        ),
        HfModelSummary(
            repoId = "ollama:deepseek-r2",
            author = "DeepSeek (Ollama)",
            downloads = 0L,
            likes = 0,
            tagHint = "Ollama • DeepSeek R2 (1.5B, 7B, 8B) прямой GGUF",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.FLAGSHIP, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.OLLAMA_REGISTRY,
            company = AiCompany.DEEPSEEK
        ),
        HfModelSummary(
            repoId = "ollama:deepseek-r1",
            author = "DeepSeek (Ollama)",
            downloads = 0L,
            likes = 0,
            tagHint = "Ollama • DeepSeek R1 (1.5B, 7B, 8B) прямой GGUF",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.FLAGSHIP, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.OLLAMA_REGISTRY,
            company = AiCompany.DEEPSEEK
        ),
        HfModelSummary(
            repoId = "ollama:phi4-mini",
            author = "Microsoft (Ollama)",
            downloads = 0L,
            likes = 0,
            tagHint = "Ollama • Microsoft Phi-4 Mini (3.8B)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.OLLAMA_REGISTRY,
            company = AiCompany.MICROSOFT
        ),
        HfModelSummary(
            repoId = "ollama:mistral",
            author = "Mistral AI (Ollama)",
            downloads = 0L,
            likes = 0,
            tagHint = "Ollama • Mistral 7B Instruct",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.FLAGSHIP),
            source = ModelLibrarySource.OLLAMA_REGISTRY,
            company = AiCompany.MISTRAL
        ),
        HfModelSummary(
            repoId = "ollama:smollm2",
            author = "Hugging Face (Ollama)",
            downloads = 0L,
            likes = 0,
            tagHint = "Ollama • SmolLM2 (135M, 360M, 1.7B)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT),
            source = ModelLibrarySource.OLLAMA_REGISTRY,
            company = AiCompany.HUGGINGFACE
        ),
        HfModelSummary(
            repoId = "ollama:dolphin3",
            author = "Cognitive (Ollama)",
            downloads = 0L,
            likes = 0,
            tagHint = "Ollama • Dolphin 3 (8B)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.FLAGSHIP),
            source = ModelLibrarySource.OLLAMA_REGISTRY,
            company = AiCompany.COGNITIVE
        ),

        // ================= MODELSCOPE HUB =================
        HfModelSummary(
            repoId = "ms:Qwen/Qwen3-1.7B-GGUF",
            author = "ModelScope • Alibaba",
            downloads = 0L,
            likes = 0,
            tagHint = "ModelScope • Qwen3 1.7B GGUF (быстрая CDN-загрузка)",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.RUSSIAN, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.MODELSCOPE,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "ms:Qwen/Qwen3-4B-GGUF",
            author = "ModelScope • Alibaba",
            downloads = 0L,
            likes = 0,
            tagHint = "ModelScope • Qwen3 4B GGUF",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED, HfCatalogCategory.RUSSIAN, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.MODELSCOPE,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "ms:Qwen/Qwen2.5-3B-Instruct-GGUF",
            author = "ModelScope • Alibaba",
            downloads = 0L,
            likes = 0,
            tagHint = "ModelScope • Qwen2.5 3B Instruct GGUF",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED, HfCatalogCategory.RUSSIAN),
            source = ModelLibrarySource.MODELSCOPE,
            company = AiCompany.ALIBABA
        ),
        HfModelSummary(
            repoId = "ms:deepseek-ai/DeepSeek-R1-Distill-Qwen-1.5B-GGUF",
            author = "ModelScope • DeepSeek",
            downloads = 0L,
            likes = 0,
            tagHint = "ModelScope • DeepSeek-R1 1.5B GGUF",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT, HfCatalogCategory.REASONING),
            source = ModelLibrarySource.MODELSCOPE,
            company = AiCompany.DEEPSEEK
        ),

        // ================= GITHUB OPEN-WEIGHT RELEASES =================
        HfModelSummary(
            repoId = "gh:Mozilla-Ocho/llamafile",
            author = "GitHub • Mozilla / llama.cpp",
            downloads = 0L,
            likes = 0,
            tagHint = "GitHub Releases • Готовые релизы GGUF от Mozilla & сообщества",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.BALANCED),
            source = ModelLibrarySource.GITHUB_RELEASES,
            company = AiCompany.META
        ),
        HfModelSummary(
            repoId = "gh:ggerganov/llama.cpp",
            author = "GitHub • ggml-org",
            downloads = 0L,
            likes = 0,
            tagHint = "GitHub Releases • Официальные тестовые и квантизованные релизы",
            categories = setOf(HfCatalogCategory.ALL, HfCatalogCategory.ULTRA_LIGHT),
            source = ModelLibrarySource.GITHUB_RELEASES,
            company = AiCompany.CUSTOM
        )
    )

    suspend fun fetchTrendingModels(
        source: ModelLibrarySource = ModelLibrarySource.ALL,
        limit: Int = 50
    ): Result<List<HfModelSummary>> = searchModels(query = "", source = source, limit = limit)

    suspend fun fetchTrendingGgufModels(limit: Int = 60): Result<List<HfModelSummary>> =
        searchGgufModels(query = "", limit = limit)

    suspend fun searchModels(
        query: String,
        source: ModelLibrarySource = ModelLibrarySource.ALL,
        limit: Int = 40
    ): Result<List<HfModelSummary>> = withContext(Dispatchers.IO) {
        when (source) {
            ModelLibrarySource.HUGGING_FACE -> searchGgufModels(query, limit)
            ModelLibrarySource.OLLAMA_REGISTRY -> searchOllamaModels(query)
            ModelLibrarySource.MODELSCOPE -> searchModelScopeModels(query, limit)
            ModelLibrarySource.GITHUB_RELEASES -> searchGitHubGgufRepos(query, limit)
            ModelLibrarySource.ALL -> {
                val clean = query.trim().lowercase()
                if (clean.isBlank()) {
                    val hf = searchGgufModels("", 25).getOrDefault(emptyList())
                    val ollama = popularMobileRepos.filter { it.source == ModelLibrarySource.OLLAMA_REGISTRY }
                    val ms = popularMobileRepos.filter { it.source == ModelLibrarySource.MODELSCOPE }
                    val gh = popularMobileRepos.filter { it.source == ModelLibrarySource.GITHUB_RELEASES }
                    Result.success((hf + ollama + ms + gh).distinctBy { it.repoId })
                } else {
                    val hf = async { searchGgufModels(query, limit).getOrDefault(emptyList()) }
                    val ollama = searchOllamaModels(query).getOrDefault(emptyList())
                    val ms = async { searchModelScopeModels(query, 12).getOrDefault(emptyList()) }
                    val gh = searchGitHubGgufRepos(query, 10).getOrDefault(emptyList())
                    val combined = (hf.await() + ollama + ms.await() + gh).distinctBy { it.repoId }
                    if (combined.isEmpty()) {
                        val localFiltered = popularMobileRepos.filter {
                            it.repoId.lowercase().contains(clean) || it.tagHint.lowercase().contains(clean)
                        }
                        Result.success(localFiltered)
                    } else {
                        Result.success(combined)
                    }
                }
            }
        }
    }

    suspend fun searchGgufModels(query: String, limit: Int = 40): Result<List<HfModelSummary>> = withContext(Dispatchers.IO) {
        try {
            val cleanQuery = query.trim()
            val url = if (cleanQuery.isBlank()) {
                "https://huggingface.co/api/models?filter=gguf&sort=downloads&direction=-1&limit=$limit"
            } else {
                val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
                "https://huggingface.co/api/models?search=$encoded&filter=gguf&sort=downloads&direction=-1&limit=$limit"
            }
            val request = Request.Builder().url(url).get().build()
            val response = catalogClient.newCall(request).execute()
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                return@withContext Result.failure(Exception("Hugging Face вернул код ${response.code}"))
            }

            val array = JSONArray(body)
            val list = mutableListOf<HfModelSummary>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.optString("id").ifBlank { obj.optString("modelId") }.trim()
                if (id.isNotBlank()) {
                    list.add(
                        HfModelSummary(
                            repoId = id,
                            author = obj.optString("author").ifBlank { id.substringBefore("/", "") },
                            downloads = obj.optLong("downloads", 0L),
                            likes = obj.optInt("likes", 0),
                            source = ModelLibrarySource.HUGGING_FACE,
                            company = inferAiCompany(id)
                        )
                    )
                }
            }
            Result.success(list.distinctBy { it.repoId })
        } catch (e: Exception) {
            Result.failure(Exception("Ошибка поиска на Hugging Face: ${e.localizedMessage ?: "нет сети"}"))
        }
    }

    private suspend fun searchOllamaModels(query: String): Result<List<HfModelSummary>> = withContext(Dispatchers.IO) {
        val q = query.trim().lowercase()
        val curated = popularMobileRepos.filter { it.source == ModelLibrarySource.OLLAMA_REGISTRY }
        if (q.isBlank()) return@withContext Result.success(curated)

        val matched = curated.filter {
            it.repoId.lowercase().contains(q) || it.tagHint.lowercase().contains(q) || it.company.displayName.lowercase().contains(q)
        }.toMutableList()

        // Allow direct lookup of ANY Ollama library model name entered by user (e.g. "mistral-small", "qwen2.5-coder", "granite3.2")
        val sanitizedName = q.removePrefix("ollama:").substringBefore(":").replace(" ", "-")
        val directId = "ollama:$sanitizedName"
        if (sanitizedName.length >= 2 && matched.none { it.repoId.equals(directId, ignoreCase = true) }) {
            matched.add(
                0,
                HfModelSummary(
                    repoId = directId,
                    author = "Ollama Registry",
                    downloads = 0L,
                    likes = 0,
                    tagHint = "Прямой запрос к registry.ollama.ai/v2/library/$sanitizedName",
                    source = ModelLibrarySource.OLLAMA_REGISTRY,
                    company = inferAiCompany(sanitizedName)
                )
            )
        }
        Result.success(matched)
    }

    private suspend fun searchModelScopeModels(query: String, limit: Int): Result<List<HfModelSummary>> = withContext(Dispatchers.IO) {
        try {
            val clean = query.trim().ifBlank { "GGUF" }
            val qWithGguf = if (clean.contains("gguf", ignoreCase = true)) clean else "$clean GGUF"
            val encoded = URLEncoder.encode(qWithGguf, "UTF-8")
            val url = "https://modelscope.cn/api/v1/models?PageSize=${limit.coerceIn(5, 30)}&PageNumber=1&SearchKey=$encoded"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .get()
                .build()
            val resp = catalogClient.newCall(req).execute()
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val fallback = popularMobileRepos.filter {
                    it.source == ModelLibrarySource.MODELSCOPE &&
                        (query.isBlank() || it.repoId.contains(query, ignoreCase = true))
                }
                return@withContext Result.success(fallback)
            }
            val root = JSONObject(body)
            val data = root.optJSONObject("Data")
            val models = data?.optJSONArray("Models") ?: JSONArray()
            val list = mutableListOf<HfModelSummary>()
            for (i in 0 until models.length()) {
                val item = models.getJSONObject(i)
                val path = item.optString("Path").trim()
                val name = item.optString("Name").trim()
                if (path.isNotBlank() && name.isNotBlank()) {
                    val repoId = "ms:$path/$name"
                    list.add(
                        HfModelSummary(
                            repoId = repoId,
                            author = "ModelScope • $path",
                            downloads = item.optLong("Downloads", 0L),
                            likes = item.optInt("Stars", 0),
                            tagHint = item.optString("ChineseName").ifBlank { "ModelScope GGUF" },
                            source = ModelLibrarySource.MODELSCOPE,
                            company = inferAiCompany("$path/$name")
                        )
                    )
                }
            }
            if (list.isEmpty()) {
                val fallback = popularMobileRepos.filter { it.source == ModelLibrarySource.MODELSCOPE }
                Result.success(fallback)
            } else {
                Result.success(list)
            }
        } catch (_: Exception) {
            Result.success(popularMobileRepos.filter { it.source == ModelLibrarySource.MODELSCOPE })
        }
    }

    private suspend fun searchGitHubGgufRepos(query: String, limit: Int): Result<List<HfModelSummary>> = withContext(Dispatchers.IO) {
        try {
            val clean = query.trim()
            val q = if (clean.isBlank()) "gguf+llama.cpp" else "${URLEncoder.encode(clean, "UTF-8")}+gguf"
            val url = "https://api.github.com/search/repositories?q=$q&sort=stars&order=desc&per_page=${limit.coerceIn(5, 25)}"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "OmniAndroidAssistant")
                .get()
                .build()
            val resp = catalogClient.newCall(req).execute()
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return@withContext Result.success(popularMobileRepos.filter { it.source == ModelLibrarySource.GITHUB_RELEASES })
            }
            val items = JSONObject(body).optJSONArray("items") ?: JSONArray()
            val list = mutableListOf<HfModelSummary>()
            for (i in 0 until items.length()) {
                val item = items.getJSONObject(i)
                val fullName = item.optString("full_name").trim()
                if (fullName.isNotBlank()) {
                    list.add(
                        HfModelSummary(
                            repoId = "gh:$fullName",
                            author = "GitHub • ${item.optJSONObject("owner")?.optString("login").orEmpty()}",
                            downloads = 0L,
                            likes = item.optInt("stargazers_count", 0),
                            tagHint = item.optString("description").take(90),
                            source = ModelLibrarySource.GITHUB_RELEASES,
                            company = inferAiCompany(fullName)
                        )
                    )
                }
            }
            Result.success(list.ifEmpty { popularMobileRepos.filter { it.source == ModelLibrarySource.GITHUB_RELEASES } })
        } catch (_: Exception) {
            Result.success(popularMobileRepos.filter { it.source == ModelLibrarySource.GITHUB_RELEASES })
        }
    }

    suspend fun fetchRepoGgufFiles(repoId: String): Result<List<HfGgufFile>> = withContext(Dispatchers.IO) {
        val trimmed = repoId.trim()
        return@withContext when {
            trimmed.startsWith("ollama:") -> fetchOllamaGgufFiles(trimmed.removePrefix("ollama:"))
            trimmed.startsWith("ms:") -> fetchModelScopeGgufFiles(trimmed.removePrefix("ms:"))
            trimmed.startsWith("gh:") -> fetchGitHubReleaseGgufFiles(trimmed.removePrefix("gh:"))
            else -> fetchHuggingFaceGgufFiles(trimmed)
        }
    }

    private fun fetchHuggingFaceGgufFiles(repoId: String): Result<List<HfGgufFile>> {
        try {
            val cleanRepo = repoId.trim().removePrefix("https://huggingface.co/").trim('/')
            val url = "https://huggingface.co/api/models/$cleanRepo?blobs=true"
            val request = Request.Builder().url(url).get().build()
            val response = catalogClient.newCall(request).execute()
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                return Result.failure(Exception(ModelLinks.error(response.code)))
            }

            val root = JSONObject(body)
            val siblings = root.optJSONArray("siblings") ?: JSONArray()
            val files = mutableListOf<HfGgufFile>()
            for (i in 0 until siblings.length()) {
                val item = siblings.getJSONObject(i)
                val rfilename = item.optString("rfilename").trim()
                if (rfilename.endsWith(".gguf", ignoreCase = true) &&
                    !rfilename.contains("mmproj", ignoreCase = true)
                ) {
                    val size = item.optLong("size", -1L).let { s ->
                        if (s > 0) s else item.optJSONObject("lfs")?.optLong("size", 0L) ?: 0L
                    }
                    val quant = detectQuantization(rfilename)
                    val encodedPath = rfilename.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
                    val dlUrl = "https://huggingface.co/$cleanRepo/resolve/main/$encodedPath?download=true"
                    files.add(
                        HfGgufFile(
                            repoId = cleanRepo,
                            fileName = rfilename.substringAfterLast('/'),
                            sizeBytes = size,
                            quantization = quant,
                            downloadUrl = dlUrl,
                            source = ModelLibrarySource.HUGGING_FACE
                        )
                    )
                }
            }
            val sorted = files.sortedWith(compareBy<HfGgufFile> { quantPriority(it.quantization) }.thenBy { it.sizeBytes })
            return Result.success(sorted)
        } catch (e: Exception) {
            return Result.failure(Exception("Ошибка загрузки списка GGUF: ${e.localizedMessage ?: "ошибка сети"}"))
        }
    }

    private fun fetchOllamaGgufFiles(modelName: String): Result<List<HfGgufFile>> {
        val candidateTags = when (modelName.lowercase()) {
            "qwen4" -> listOf("0.6b", "1.7b", "4b", "8b", "latest")
            "gemma4" -> listOf("1b", "4b", "12b", "latest")
            "deepseek-r2" -> listOf("1.5b", "7b", "8b", "latest")
            "qwen3" -> listOf("0.6b", "1.7b", "4b", "8b")
            "qwen2.5" -> listOf("0.5b", "1.5b", "3b", "7b")
            "llama3.2" -> listOf("1b", "3b")
            "gemma3" -> listOf("1b", "4b", "12b")
            "deepseek-r1" -> listOf("1.5b", "7b", "8b")
            "smollm2" -> listOf("360m", "1.7b")
            else -> listOf("latest")
        }
        val files = mutableListOf<HfGgufFile>()
        for (tag in candidateTags) {
            try {
                val manifestUrl = "https://registry.ollama.ai/v2/library/$modelName/manifests/$tag"
                val req = Request.Builder()
                    .url(manifestUrl)
                    .header("Accept", "application/vnd.docker.distribution.manifest.v2+json")
                    .get()
                    .build()
                val resp = catalogClient.newCall(req).execute()
                if (!resp.isSuccessful) { resp.close(); continue }
                val body = resp.body?.string().orEmpty()
                val layers = JSONObject(body).optJSONArray("layers") ?: continue
                for (i in 0 until layers.length()) {
                    val layer = layers.getJSONObject(i)
                    if (layer.optString("mediaType") == "application/vnd.ollama.image.model") {
                        val digest = layer.optString("digest")
                        val size = layer.optLong("size", 0L)
                        if (digest.isNotBlank()) {
                            files.add(
                                HfGgufFile(
                                    repoId = "ollama:$modelName",
                                    fileName = "${modelName}_${tag}.gguf",
                                    sizeBytes = size,
                                    quantization = "GGUF",
                                    downloadUrl = "https://registry.ollama.ai/v2/library/$modelName/blobs/$digest",
                                    source = ModelLibrarySource.OLLAMA_REGISTRY
                                )
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                // Skip unreachable tag
            }
        }
        return if (files.isNotEmpty()) {
            Result.success(files.sortedBy { it.sizeBytes })
        } else {
            Result.failure(Exception("Не удалось получить GGUF-слои Ollama для $modelName"))
        }
    }

    private fun fetchModelScopeGgufFiles(repoPath: String): Result<List<HfGgufFile>> {
        return try {
            val url = "https://modelscope.cn/api/v1/models/$repoPath/repo/files?Revision=master&Recursive=true"
            val req = Request.Builder().url(url).get().build()
            val resp = catalogClient.newCall(req).execute()
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return Result.failure(Exception("ModelScope вернул код ${resp.code}"))
            }
            val data = JSONObject(body).optJSONObject("Data")
            val filesArr = data?.optJSONArray("Files") ?: JSONArray()
            val list = mutableListOf<HfGgufFile>()
            for (i in 0 until filesArr.length()) {
                val f = filesArr.getJSONObject(i)
                val path = f.optString("Path").ifBlank { f.optString("Name") }.trim()
                if (path.endsWith(".gguf", ignoreCase = true) && !path.contains("mmproj", ignoreCase = true)) {
                    val size = f.optLong("Size", 0L)
                    val encodedPath = path.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
                    list.add(
                        HfGgufFile(
                            repoId = "ms:$repoPath",
                            fileName = path.substringAfterLast('/'),
                            sizeBytes = size,
                            quantization = detectQuantization(path),
                            downloadUrl = "https://modelscope.cn/models/$repoPath/resolve/master/$encodedPath",
                            source = ModelLibrarySource.MODELSCOPE
                        )
                    )
                }
            }
            Result.success(list.sortedWith(compareBy<HfGgufFile> { quantPriority(it.quantization) }.thenBy { it.sizeBytes }))
        } catch (e: Exception) {
            Result.failure(Exception("Ошибка ModelScope: ${e.localizedMessage ?: "нет сети"}"))
        }
    }

    private fun fetchGitHubReleaseGgufFiles(fullName: String): Result<List<HfGgufFile>> {
        return try {
            val url = "https://api.github.com/repos/$fullName/releases?per_page=10"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "OmniAndroidAssistant")
                .get()
                .build()
            val resp = catalogClient.newCall(req).execute()
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return Result.failure(Exception("GitHub вернул код ${resp.code}"))
            }
            val releases = JSONArray(body)
            val list = mutableListOf<HfGgufFile>()
            for (i in 0 until releases.length()) {
                val rel = releases.getJSONObject(i)
                val assets = rel.optJSONArray("assets") ?: continue
                for (j in 0 until assets.length()) {
                    val asset = assets.getJSONObject(j)
                    val name = asset.optString("name").trim()
                    if (ModelLinks.standalone(name)) {
                        list.add(
                            HfGgufFile(
                                repoId = "gh:$fullName",
                                fileName = name,
                                sizeBytes = asset.optLong("size", 0L),
                                quantization = detectQuantization(name),
                                downloadUrl = asset.optString("browser_download_url"),
                                source = ModelLibrarySource.GITHUB_RELEASES
                            )
                        )
                    }
                }
            }
            Result.success(list.sortedBy { it.sizeBytes })
        } catch (e: Exception) {
            Result.failure(Exception("Ошибка GitHub Releases: ${e.localizedMessage ?: "нет сети"}"))
        }
    }

    suspend fun downloadGgufToInternal(
        context: Context,
        downloadUrl: String,
        fileName: String,
        expectedBytes: Long = 0L,
        onProgress: (ModelDownloadProgress) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "local_models").apply { mkdirs() }
        val baseName = fileName.substringAfterLast('/').replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val prefix = java.security.MessageDigest.getInstance("SHA-256")
            .digest(downloadUrl.toByteArray()).take(10).joinToString("") { "%02x".format(it) }
        val target = File(dir, prefix + "_" + baseName.takeLast(155))
        var temp: File? = null
        try {
            require(ModelLinks.standalone(baseName)) { "Выберите цельный GGUF, без mmproj и отдельных частей." }
            val request = Request.Builder().url(downloadUrl).header("Accept-Encoding", "identity").build()
            require(request.url.isHttps) { "Для загрузки нужна ссылка HTTPS." }
            val part = File.createTempFile(prefix, ".part", dir)
            temp = part
            client.newCall(request).execute().use { response ->
                check(response.code == 200) { ModelLinks.error(response.code) }
                val body = response.body ?: error("Пустой ответ")
                val total = body.contentLength().takeIf { it > 0 } ?: expectedBytes
                if (total > 0) check(dir.usableSpace - 67108864L >= total) { "Недостаточно места для модели." }
                val buf = ByteArray(256 * 1024)
                var bytes = 0L
                var lastBytes = 0L
                var last = android.os.SystemClock.elapsedRealtime()
                val input = java.io.DataInputStream(body.byteStream())
                input.readFully(buf, 0, 4)
                check(String(buf, 0, 4, Charsets.US_ASCII) == "GGUF") { "Вместо GGUF пришла страница сайта или другой формат." }
                FileOutputStream(part).use { out ->
                    out.write(buf, 0, 4)
                    bytes = 4L
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = input.read(buf)
                        if (count < 0) break
                        out.write(buf, 0, count)
                        bytes += count
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - last >= 350L) {
                            val speed = (bytes - lastBytes) / 1048576f * 1000 / (now - last)
                            onProgress(ModelDownloadProgress(downloadUrl, fileName, bytes, total, speed))
                            last = now
                            lastBytes = bytes
                        }
                    }
                }
                check(bytes > 24 && (total <= 0 || bytes == total) &&
                    (expectedBytes <= 0 || expectedBytes == bytes)) {
                    "Размер файла не совпадает с каталогом. Обновите список файлов."
                }
            }
            coroutineContext.ensureActive()
            check(part.renameTo(target)) { "Не удалось сохранить модель." }
            Result.success(target)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception("Ошибка скачивания: " + e.localizedMessage))
        } finally {
            temp?.delete()
        }
    }

    fun detectQuantization(fileName: String): String {
        val regex = Regex("""(?i)(Q[2-8]_[A-Z0-9_]+|IQ[1-4]_[A-Z0-9_]+|F16|BF16)""")
        return regex.find(fileName)?.value?.uppercase() ?: "GGUF"
    }

    private fun quantPriority(quant: String): Int {
        return when {
            quant == "Q4_K_M" -> 0
            quant == "Q4_K_S" -> 1
            quant == "Q4_0" -> 2
            quant == "Q5_K_M" -> 3
            quant == "Q6_K" -> 4
            quant == "Q8_0" -> 5
            else -> 6
        }
    }
}
