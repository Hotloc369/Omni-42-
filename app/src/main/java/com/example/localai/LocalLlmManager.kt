package com.example.localai

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.util.Log
import com.example.data.local.LocalModelEntity
import com.example.service.LocalLlmService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.nehuatl.llamacpp.LlamaContext
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

enum class LocalSpeedProfile(val label: String, val desc: String) {
    LOW_END_FAST("Слабый телефон (Макс. скорость)", "n_ctx 1024 • n_batch 256 • анти-зацикливание • быстрый промпт"),
    TURBO("Турбо (макс. скорость)", "Быстрые ядра CPU + KV-кэш + анти-зацикливание"),
    BALANCED("Баланс", "Оптимальное соотношение скорости и нагрева"),
    QUALITY("Макс. точность", "Расширенный поиск сэмплера и полный контекст")
}

sealed class LocalLlmLoadState {
    object Idle : LocalLlmLoadState()
    data class Loading(val modelName: String) : LocalLlmLoadState()
    data class Ready(
        val model: LocalModelEntity,
        val loadTimeMs: Long,
        val lastTps: Float = model.lastTps,
        val lowRamWarning: String? = null
    ) : LocalLlmLoadState()
    data class Error(val message: String) : LocalLlmLoadState()
}

data class DeviceHardwareInfo(
    val totalRamGb: Double,
    val availableRamGb: Double,
    val cpuCores: Int,
    val bigCoresCount: Int,
    val optimalThreads: Int,
    val hasDotProdSimd: Boolean,
    val hasFp16Simd: Boolean,
    val isWeakPhone: Boolean,
    val recommendedMaxBillions: String
)

data class LocalGenerationResult(
    val text: String,
    val tokensGenerated: Int,
    val tokensPerSecond: Float
)

/** Serializes model loading, generation and disposal on one native worker. */
object LocalLlmManager {

    private const val TAG = "LocalLlmManager"

    private val nativeDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread({
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_MORE_FAVORABLE)
            } catch (_: Throwable) {
            }
            runnable.run()
        }, "OmniDirectLlamaThread").apply {
            isDaemon = true
        }
    }.asCoroutineDispatcher()

    private val monitor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "OmniStop").apply { isDaemon = true }
    }
    private val stopLock = Any()
    private var running: Any? = null
    private var loadedCapacity = 1024
    private var loadedThreads = 2
    private fun signalStop(ticket: Any) {
        synchronized(stopLock) {
            if (ticket === running) runCatching { activeLlamaContext?.stopCompletion() }
        }
    }

    private val mutex = Mutex()
    private val contextIdSeq = AtomicInteger(1)

    @Volatile
    private var activeLlamaContext: LlamaContext? = null

    @Volatile
    private var activeModelEntity: LocalModelEntity? = null

    @Volatile
    private var activeTemplateFamily: ChatTemplateFamily = ChatTemplateFamily.CHATML

    @Volatile
    private var activeTokenSink: ((String) -> Unit)? = null

    @Volatile
    private var currentTokenCounter = AtomicInteger(0)

    private val _loadState = MutableStateFlow<LocalLlmLoadState>(LocalLlmLoadState.Idle)
    val loadState: StateFlow<LocalLlmLoadState> = _loadState.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    fun isValidGgufHeader(context: Context, uri: Uri): Boolean {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val header = ByteArray(4)
                java.io.DataInputStream(input).readFully(header)
                header[0] == 'G'.code.toByte() &&
                    header[1] == 'G'.code.toByte() &&
                    header[2] == 'U'.code.toByte() &&
                    header[3] == 'F'.code.toByte()
            } ?: false
        } catch (e: Exception) {
            Log.w(TAG, "isValidGgufHeader failed", e)
            false
        }
    }

    /**
     * Pure CPU thread optimizer for llama.cpp on ARM Android devices.
     * Avoids mixing slow LITTLE cores (which cause thousands of ggml_barrier spin-waits)
     * and avoids saturating narrow memory buses on older non-DOTPROD octa-core SoCs.
     */
    fun computeOptimalThreads(
        cpuCapacities: List<Long>,
        cpuMaxFreqs: List<Long>,
        hasDotProdSimd: Boolean,
        totalCores: Int
    ): Int {
        val safeTotal = totalCores.coerceAtLeast(2)
        val perfCount = when {
            cpuCapacities.isNotEmpty() -> {
                val maxCap = cpuCapacities.maxOrNull() ?: 0L
                if (maxCap > 0L) cpuCapacities.count { it >= (maxCap * 0.78).toLong() } else (safeTotal / 2)
            }
            cpuMaxFreqs.isNotEmpty() -> {
                val maxFreq = cpuMaxFreqs.maxOrNull() ?: 0L
                if (maxFreq > 0L) cpuMaxFreqs.count { it >= (maxFreq * 0.88).toLong() } else (safeTotal / 2)
            }
            else -> (safeTotal / 2)
        }
        return if (!hasDotProdSimd && perfCount >= 6) {
            safeTotal.coerceIn(2, 3)
        } else {
            perfCount.coerceIn(2, 4)
        }
    }

    private fun readSysfsCapacities(totalCores: Int): List<Long> {
        return (0 until totalCores).mapNotNull { idx ->
            try {
                val f = File("/sys/devices/system/cpu/cpu$idx/cpu_capacity")
                if (f.exists() && f.canRead()) f.readText().trim().toLongOrNull() else null
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun readSysfsMaxFreqs(totalCores: Int): List<Long> {
        return (0 until totalCores).mapNotNull { idx ->
            try {
                val f = File("/sys/devices/system/cpu/cpu$idx/cpufreq/cpuinfo_max_freq")
                if (f.exists() && f.canRead()) f.readText().trim().toLongOrNull() else null
            } catch (_: Exception) {
                null
            }
        }
    }

    fun detectPerformanceCoreCount(): Int {
        val totalCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        val (dotProd, _) = hardwareFeatures
        return computeOptimalThreads(
            cpuCapacities = readSysfsCapacities(totalCores),
            cpuMaxFreqs = readSysfsMaxFreqs(totalCores),
            hasDotProdSimd = dotProd,
            totalCores = totalCores
        )
    }

    private fun readCpuFeatures(): Pair<Boolean, Boolean> {
        return try {
            val cpuInfo = File("/proc/cpuinfo").takeIf { it.exists() }?.readText()?.lowercase().orEmpty()
            val dotprod = cpuInfo.contains("asimddp") || cpuInfo.contains("dotprod")
            val fp16 = cpuInfo.contains("asimdhp") || cpuInfo.contains("fphp")
            dotprod to fp16
        } catch (_: Exception) {
            false to false
        }
    }

    private val hardwareFeatures by lazy { readCpuFeatures() }
    private val preferredThreads by lazy { detectPerformanceCoreCount() }

    fun getDeviceHardwareInfo(context: Context): DeviceHardwareInfo {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalGb = memInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val availGb = memInfo.availMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        val (dotProd, fp16) = hardwareFeatures
        val optimalThreads = preferredThreads
        val isWeakPhone = totalGb <= 4.5 || availGb <= 2.2 || !dotProd || optimalThreads <= 2

        val recommended = when {
            totalGb >= 11.0 && dotProd -> "до 7B–8B (Q4_K_M)"
            totalGb >= 7.0 && dotProd -> "до 3B–4B (Q4_K_M)"
            totalGb >= 5.0 && dotProd -> "до 1.5B–2B (Q4_K_M)"
            totalGb >= 3.5 -> "0.36B–1B (Q4_0 / Q4_K_M)"
            else -> "0.13B–0.6B (SmolLM2-135M / Qwen2.5-0.5B)"
        }
        return DeviceHardwareInfo(
            totalRamGb = totalGb,
            availableRamGb = availGb,
            cpuCores = cores,
            bigCoresCount = optimalThreads,
            optimalThreads = optimalThreads,
            hasDotProdSimd = dotProd,
            hasFp16Simd = fp16,
            isWeakPhone = isWeakPhone,
            recommendedMaxBillions = recommended
        )
    }

    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pm.isIgnoringBatteryOptimizations(context.packageName)
        } else true
    }

    fun getLoadedModel(): LocalModelEntity? = activeModelEntity

    fun isModelLoaded(modelId: String): Boolean {
        return activeLlamaContext != null && activeModelEntity?.id == modelId && _loadState.value is LocalLlmLoadState.Ready
    }

    private fun resolveUri(uriOrPath: String): Uri {
        return if (uriOrPath.startsWith("content://") || uriOrPath.startsWith("file://")) {
            Uri.parse(uriOrPath)
        } else {
            Uri.fromFile(File(uriOrPath))
        }
    }

    suspend fun countTokens(text: String): Int {
        if (text.isBlank()) return 0
        return try {
            withContext(nativeDispatcher) {
                activeLlamaContext?.tokenize(text)?.size ?: -1
            }
        } catch (_: Exception) {
            -1
        }
    }

    suspend fun loadModel(
        context: Context,
        model: LocalModelEntity,
        forceReload: Boolean = false
    ): Result<Unit> = withContext(nativeDispatcher) {
        mutex.withLock {
            val appContext = context.applicationContext
            if (!forceReload && activeLlamaContext != null && activeModelEntity?.id == model.id &&
                activeModelEntity?.uriOrPath == model.uriOrPath &&
                activeModelEntity?.contextSize == model.contextSize &&
                activeModelEntity?.threads == model.threads &&
                activeModelEntity?.useMlock == model.useMlock &&
                activeModelEntity?.speedProfile == model.speedProfile
            ) {
                if (model.keepAliveInBackground) {
                    LocalLlmService.start(appContext, model.name)
                }
                return@withContext Result.success(Unit)
            }

            releaseInternal()
            LocalLlmService.stop(appContext)

            _loadState.value = LocalLlmLoadState.Loading(model.name)
            val startMs = System.currentTimeMillis()

            try {
                val uri = resolveUri(model.uriOrPath)

                if (uri.scheme == "file") {
                    val file = File(uri.path ?: model.uriOrPath)
                    if (!file.exists() || file.length() <= 0L) {
                        val msg = "Файл модели не найден: ${model.name}. Возможно, он был удалён."
                        _loadState.value = LocalLlmLoadState.Error(msg)
                        return@withContext Result.failure(Exception(msg))
                    }
                }

                if (!isValidGgufHeader(appContext, uri)) {
                    val msg = "Выбранный файл не является корректной моделью формата GGUF."
                    _loadState.value = LocalLlmLoadState.Error(msg)
                    return@withContext Result.failure(Exception(msg))
                }


                val profile = try {
                    LocalSpeedProfile.valueOf(model.speedProfile)
                } catch (_: Exception) {
                    LocalSpeedProfile.LOW_END_FAST
                }

                val hw = getDeviceHardwareInfo(appContext)
                val isFastMobileMode = profile == LocalSpeedProfile.LOW_END_FAST || profile == LocalSpeedProfile.TURBO

                val safeThreads = when (profile) {
                    LocalSpeedProfile.LOW_END_FAST -> hw.optimalThreads
                    LocalSpeedProfile.TURBO -> if (hw.isWeakPhone) hw.optimalThreads else model.threads.coerceIn(2, hw.optimalThreads.coerceAtLeast(2))
                    LocalSpeedProfile.BALANCED -> model.threads.coerceIn(1, hw.optimalThreads.coerceAtLeast(2))
                    LocalSpeedProfile.QUALITY -> model.threads.coerceIn(1, hw.cpuCores.coerceAtMost(6))
                }
                val safeBatch = when (profile) {
                    LocalSpeedProfile.LOW_END_FAST -> 256
                    LocalSpeedProfile.TURBO -> 256
                    LocalSpeedProfile.BALANCED -> 256
                    LocalSpeedProfile.QUALITY -> 512
                }
                val safeCtx = when {
                    profile == LocalSpeedProfile.LOW_END_FAST || hw.isWeakPhone -> model.contextSize.coerceIn(512, 1024)
                    profile == LocalSpeedProfile.TURBO -> model.contextSize.coerceIn(512, 1536)
                    else -> model.contextSize.coerceIn(512, 16384)
                }

                val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val memInfo = ActivityManager.MemoryInfo()
                am?.getMemoryInfo(memInfo)
                val availBytes = memInfo.availMem
                val lowRamWarning = if (model.fileSizeBytes > 0L && availBytes > 0L &&
                    model.fileSizeBytes > (availBytes * 0.85).toLong()
                ) {
                    val needGb = String.format(Locale.US, "%.1f", model.fileSizeBytes / (1024.0 * 1024.0 * 1024.0))
                    val freeGb = String.format(Locale.US, "%.1f", availBytes / (1024.0 * 1024.0 * 1024.0))
                    "Нехватка ОЗУ: свободно $freeGb ГБ, модель $needGb ГБ. Возможен своп — для скорости выберите модель 0.13B–0.6B."
                } else null

                val safeMlock = if (isFastMobileMode || hw.isWeakPhone || lowRamWarning != null) false else model.useMlock

                if (memInfo.totalMem > 0L && model.fileSizeBytes > memInfo.totalMem) {
                    error("Файл больше всей оперативной памяти устройства. Выберите меньшую квантизацию или модель.")
                }
                val pfd = appContext.contentResolver.openFileDescriptor(uri, "r")
                    ?: error("Нет доступа к файлу модели. Выберите файл заново.")
                val fd = pfd.detachFd()
                val params = mapOf<String, Any>(
                    "model" to uri.toString(),
                    "model_fd" to fd,
                    "use_mmap" to true,
                    "use_mlock" to safeMlock,
                    "n_ctx" to safeCtx,
                    "embedding" to false,
                    "n_batch" to safeBatch,
                    "n_threads" to safeThreads,
                    "n_gpu_layers" to 0,
                    "vocab_only" to false
                )

                val ctx = LlamaContext(contextIdSeq.incrementAndGet(), params)
                ctx.setTokenCallback { token ->
                    if (token.isNotEmpty()) {
                        currentTokenCounter.incrementAndGet()
                        activeTokenSink?.invoke(token)
                    }
                }

                loadedCapacity = safeCtx
                loadedThreads = safeThreads
                activeLlamaContext = ctx
                activeModelEntity = model
                activeTemplateFamily = OmniChatTemplateEngine.detectFamily(model.name, ctx.modelDetails)
                val elapsed = System.currentTimeMillis() - startMs

                Log.i(
                    TAG,
                    "Direct LlamaContext loaded: ${model.name}, family=$activeTemplateFamily, n_ctx=$safeCtx, n_batch=$safeBatch, n_threads=$safeThreads in ${elapsed}ms"
                )

                _loadState.value = LocalLlmLoadState.Ready(
                    model = model,
                    loadTimeMs = elapsed,
                    lastTps = model.lastTps,
                    lowRamWarning = lowRamWarning
                )

                if (model.keepAliveInBackground) {
                    LocalLlmService.start(appContext, model.name)
                }

                Result.success(Unit)
            } catch (e: OutOfMemoryError) {
                releaseInternal()
                val msg = "Недостаточно оперативной памяти (RAM) для ${model.name}. Выберите модель меньшего размера (0.13B–0.6B) или квантизации Q4_0 / Q4_K_M."
                _loadState.value = LocalLlmLoadState.Error(msg)
                Result.failure(Exception(msg))
            } catch (e: Throwable) {
                Log.e(TAG, "Error loading GGUF model", e)
                releaseInternal()
                val msg = e.localizedMessage ?: "Ошибка загрузки локальной модели"
                _loadState.value = LocalLlmLoadState.Error(msg)
                Result.failure(Exception(msg))
            }
        }
    }

    suspend fun unloadModel(context: Context) = withContext(nativeDispatcher) {
        mutex.withLock {
            releaseInternal()
            _loadState.value = LocalLlmLoadState.Idle
            LocalLlmService.stop(context.applicationContext)
        }
    }

    private fun releaseInternal() {
        val ctx = activeLlamaContext
        if (ctx != null) {
            try {
                ctx.release()
            } catch (e: Exception) {
                Log.w(TAG, "release failed", e)
            }
        }
        activeLlamaContext = null
        activeModelEntity = null
        activeTemplateFamily = ChatTemplateFamily.CHATML
        activeTokenSink = null
    }

    suspend fun generateReply(
        context: Context,
        userMessage: String,
        history: List<Pair<String, String>>,
        systemPrompt: String,
        modelOverride: LocalModelEntity? = null,
        onPartialText: (String) -> Unit = {}
    ): Result<LocalGenerationResult> = withContext(nativeDispatcher) {
        val targetModel = modelOverride ?: activeModelEntity
            ?: return@withContext Result.failure(Exception("Локальная модель не выбрана. Добавьте и запустите модель в разделе «Локальные ИИ (GGUF)»."))

        if (activeLlamaContext == null || activeModelEntity?.id != targetModel.id ||
            activeModelEntity?.uriOrPath != targetModel.uriOrPath ||
            activeModelEntity?.contextSize != targetModel.contextSize ||
            activeModelEntity?.threads != targetModel.threads ||
            activeModelEntity?.speedProfile != targetModel.speedProfile) {
            val loadRes = loadModel(context, targetModel)
            if (loadRes.isFailure) {
                return@withContext Result.failure(loadRes.exceptionOrNull() ?: Exception("Не удалось загрузить локальную модель"))
            }
        }

        val ctx = activeLlamaContext
            ?: return@withContext Result.failure(Exception("Контекст локальной модели не активен"))
        val loadedModel = targetModel
        val jobContext = kotlin.coroutines.coroutineContext
        val ticket = Any()
        jobContext.ensureActive()
        val family = activeTemplateFamily

        _isGenerating.value = true
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = try {
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Omni:LocalLlmGeneration")?.apply {
                acquire(3 * 60 * 1000L)
            }
        } catch (_: Exception) {
            null
        }

        try {
            val profile = try {
                LocalSpeedProfile.valueOf(loadedModel.speedProfile)
            } catch (_: Exception) {
                LocalSpeedProfile.LOW_END_FAST
            }
            val hw = getDeviceHardwareInfo(context.applicationContext)
            val isFastMode = profile == LocalSpeedProfile.LOW_END_FAST ||
                profile == LocalSpeedProfile.TURBO ||
                hw.isWeakPhone

            val cleanHistory = history
                .filter { (_, text) -> text.isNotBlank() }
                .takeLast(if (profile == LocalSpeedProfile.LOW_END_FAST || hw.isWeakPhone) 4 else if (isFastMode) 6 else 12)

            suspend fun render(cleanHistory: List<Pair<String, String>>): String = if (loadedModel.chatTemplateOverride.isNotBlank()) {
                val messagesForTemplate = buildList {
                    if (systemPrompt.isNotBlank()) add(mapOf("role" to "system", "content" to systemPrompt))
                    cleanHistory.forEach { (role, content) ->
                        add(mapOf("role" to if (role == "assistant") "assistant" else "user", "content" to content))
                    }
                    add(mapOf("role" to "user", "content" to userMessage))
                }
                try {
                    val templated = ctx.getFormattedChat(messagesForTemplate, loadedModel.chatTemplateOverride)
                    if (templated.isNotBlank()) templated
                    else OmniChatTemplateEngine.formatPrompt(family, systemPrompt, cleanHistory, userMessage)
                } catch (_: Exception) {
                    OmniChatTemplateEngine.formatPrompt(family, systemPrompt, cleanHistory, userMessage)
                }
            } else {
                // Always format deterministically with exact family special tokens unless native template matches
                val messagesForTemplate = buildList {
                    if (systemPrompt.isNotBlank()) add(mapOf("role" to "system", "content" to systemPrompt))
                    cleanHistory.forEach { (role, content) ->
                        add(mapOf("role" to if (role == "assistant") "assistant" else "user", "content" to content))
                    }
                    add(mapOf("role" to "user", "content" to userMessage))
                }
                val nativeTemplated = try {
                    ctx.getFormattedChat(messagesForTemplate, "")
                } catch (_: Exception) {
                    ""
                }
                if (OmniChatTemplateEngine.shouldOverrideNativeTemplate(family, nativeTemplated)) {
                    OmniChatTemplateEngine.formatPrompt(family, systemPrompt, cleanHistory, userMessage)
                } else {
                    nativeTemplated
                }
            }

            val requested = when {
                profile == LocalSpeedProfile.LOW_END_FAST -> loadedModel.maxTokens.coerceIn(32, 192)
                isFastMode -> loadedModel.maxTokens.coerceIn(32, 384)
                else -> loadedModel.maxTokens.coerceIn(32, 2048)
            }
            val budget = PromptBudget.fit(loadedCapacity, requested, cleanHistory, ::render) {
                jobContext.ensureActive()
                ctx.tokenize(it).size
            }
            val runtimeThreads = loadedThreads
            val formattedPrompt = budget.text
            val lastProgress = java.util.concurrent.atomic.AtomicLong(android.os.SystemClock.elapsedRealtime())
            val timedOut = AtomicBoolean(false)
            val buffer = StringBuilder()
            currentTokenCounter.set(0)
            var lastUiPushMs = 0L
            val loopAborted = AtomicBoolean(false)
            val abortedTrimmedText = AtomicReference<String?>(null)

            activeTokenSink = sink@{ token ->
                if (!loopAborted.get()) {
                    lastProgress.set(android.os.SystemClock.elapsedRealtime())
                    buffer.append(token)
                    val shouldCheckLoop = currentTokenCounter.get() >= 4 &&
                        (token.contains('\n') || token.contains('<') || token.contains(':') || currentTokenCounter.get() % 6 == 0)

                    if (shouldCheckLoop) {
                        val trimmedOnLoop = OmniChatTemplateEngine.detectLoopAndTrim(buffer.toString())
                        if (trimmedOnLoop != null && loopAborted.compareAndSet(false, true)) {
                            abortedTrimmedText.set(trimmedOnLoop)
                            val cleanedPartial = OmniChatTemplateEngine.cleanGeneratedReply(trimmedOnLoop)
                            onPartialText(cleanedPartial)
                            monitor.execute { signalStop(ticket) }
                            return@sink
                        }
                    }

                    val now = System.currentTimeMillis()
                    if (lastUiPushMs == 0L || now - lastUiPushMs >= 90L) {
                        lastUiPushMs = now
                        onPartialText(OmniChatTemplateEngine.cleanGeneratedReply(buffer.toString(), checkLoops = false))
                    }
                }
            }

            val maxPredict = budget.outputTokens
            val fastTopK = when {
                isFastMode -> 24
                else -> loadedModel.topK
            }
            val safeTemp = if (isFastMode) loadedModel.temperature.coerceIn(0.1f, 0.55f) else loadedModel.temperature

            val genStartNs = System.nanoTime()
            val completionParams = mapOf<String, Any>(
                "prompt" to formattedPrompt,
                "temperature" to safeTemp.toDouble(),
                "top_k" to fastTopK,
                "top_p" to loadedModel.topP.toDouble(),
                "min_p" to 0.06,
                "n_predict" to maxPredict,
                "n_threads" to runtimeThreads,
                "penalty_last_n" to 64,
                "penalty_repeat" to 1.18,
                "penalty_freq" to 0.15,
                "penalty_present" to 0.10,
                "emit_partial_completion" to true,
                "stop" to OmniChatTemplateEngine.stopTokensForFamily(family)
            )

            jobContext.ensureActive()
            synchronized(stopLock) { running = ticket }
            lastProgress.set(android.os.SystemClock.elapsedRealtime())
            val watchdog = monitor.scheduleWithFixedDelay({
                val stalled = android.os.SystemClock.elapsedRealtime() - lastProgress.get() > 90000L
                if (stalled) timedOut.set(true)
                if (!jobContext.isActive || stalled || loopAborted.get()) signalStop(ticket)
            }, 300L, 500L, java.util.concurrent.TimeUnit.MILLISECONDS)
            val resultMap: Map<String, Any>? = try {
                ctx.completion(completionParams)
            } catch (e: Exception) {
                if (loopAborted.get() || timedOut.get()) {
                    null
                } else {
                    throw e
                }
            } finally {
                synchronized(stopLock) { running = null }
                watchdog.cancel(false)
            }
            jobContext.ensureActive()
            check(!timedOut.get()) { "90 с без новых токенов. Попробуйте меньшую модель или сократите запрос." }
            val elapsedSec = ((System.nanoTime() - genStartNs).coerceAtLeast(1L)) / 1_000_000_000.0
            val err = resultMap?.get("error") as? String
            if (!err.isNullOrBlank() && !loopAborted.get()) {
                return@withContext Result.failure(Exception("Ошибка генерации: $err"))
            }

            val finalRaw = when {
                loopAborted.get() && abortedTrimmedText.get() != null -> abortedTrimmedText.get()!!
                else -> (resultMap?.get("text") as? String)?.takeIf { it.isNotBlank() } ?: buffer.toString()
            }
            val cleanedText = cleanStopTokens(finalRaw)
            check(cleanedText.isNotBlank()) { "Модель вернула пустой ответ. Проверьте шаблон чата и выберите Instruct GGUF." }
            onPartialText(cleanedText)
            val tokenCount = currentTokenCounter.get().coerceAtLeast(1)
            val tps = (tokenCount / elapsedSec).toFloat()

            activeModelEntity = loadedModel.copy(lastTps = tps)
            val currentReady = _loadState.value
            if (currentReady is LocalLlmLoadState.Ready) {
                _loadState.value = currentReady.copy(model = activeModelEntity!!, lastTps = tps)
            }

            Result.success(
                LocalGenerationResult(
                    text = cleanedText,
                    tokensGenerated = tokenCount,
                    tokensPerSecond = tps
                )
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.e(TAG, "generateReply failed", e)
            Result.failure(Exception("Ошибка локальной генерации: ${e.localizedMessage ?: "неизвестно"}"))
        } finally {
            activeTokenSink = null
            _isGenerating.value = false
            try {
                if (wakeLock?.isHeld == true) wakeLock.release()
            } catch (_: Exception) {}
        }
    }

    suspend fun stopGeneration() {
        val ticket = synchronized(stopLock) { running } ?: return
        withContext(Dispatchers.IO) { signalStop(ticket) }
    }

    suspend fun runQuickBenchmark(context: Context): Result<Float> {
        val result = generateReply(
            context = context,
            userMessage = "Напиши числа от 1 до 15 в одну строку.",
            history = emptyList(),
            systemPrompt = "Отвечай кратко."
        )
        return result.map { it.tokensPerSecond }
    }

    fun cleanStopTokens(raw: String): String {
        return OmniChatTemplateEngine.cleanGeneratedReply(raw)
    }
}
