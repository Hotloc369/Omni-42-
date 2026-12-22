package com.example.localai

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONTokener
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class SandboxFileItem(
    val name: String,
    val sizeBytes: Long,
    val lastModified: Long
)

data class SandboxExecResult(
    val success: Boolean,
    val output: String,
    val exitCode: Int = 0
)

/**
 * Isolated on-device workspace & execution sandbox for Omni.
 * - Scoped strictly to app-private filesDir/omni_sandbox (no external downloads, no DCL).
 * - Supports safe file CRUD, built-in diagnostics, and isolated WebView JS execution.
 */
object OmniSandboxEngine {

    private const val SANDBOX_DIR_NAME = "omni_sandbox"
    private const val MAX_OUTPUT_CHARS = 12_000

    fun getSandboxDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, SANDBOX_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    /**
     * Prevents path traversal outside omni_sandbox/.
     */
    fun resolveSafeFile(sandboxDir: File, rawRelativeName: String): File? {
        val cleaned = rawRelativeName.trim().removePrefix("/").replace("\\", "/")
        if (cleaned == "." || cleaned.isBlank() || cleaned.contains("..")) return null
        val candidate = File(sandboxDir, cleaned)
        val canonicalBase = sandboxDir.canonicalFile
        val canonicalTarget = candidate.canonicalFile
        return if (canonicalTarget.path == canonicalBase.path ||
            canonicalTarget.path.startsWith(canonicalBase.path + File.separator)
        ) {
            canonicalTarget
        } else {
            null
        }
    }

    fun listFiles(context: Context): List<SandboxFileItem> {
        val root = getSandboxDir(context)
        val out = mutableListOf<SandboxFileItem>()
        root.walkTopDown()
            .filter { it.isFile }
            .sortedByDescending { it.lastModified() }
            .take(100)
            .forEach { file ->
                val rel = file.relativeTo(root).path
                out.add(
                    SandboxFileItem(
                        name = rel,
                        sizeBytes = file.length(),
                        lastModified = file.lastModified()
                    )
                )
            }
        return out
    }

    fun readFile(context: Context, relativeName: String): SandboxExecResult {
        val root = getSandboxDir(context)
        val file = resolveSafeFile(root, relativeName)
            ?: return SandboxExecResult(false, "Недопустимое имя файла: $relativeName", -1)
        if (!file.exists() || !file.isFile) {
            return SandboxExecResult(false, "Файл не найден в песочнице: $relativeName", -1)
        }
        return try {
            val content = file.bufferedReader().use { reader ->
                val chars = CharArray(MAX_OUTPUT_CHARS)
                String(chars, 0, reader.read(chars).coerceAtLeast(0))
            }
            SandboxExecResult(true, content, 0)
        } catch (e: Exception) {
            SandboxExecResult(false, "Ошибка чтения: ${e.localizedMessage}", -1)
        }
    }

    fun writeFile(context: Context, relativeName: String, content: String): SandboxExecResult {
        val root = getSandboxDir(context)
        val file = resolveSafeFile(root, relativeName)
            ?: return SandboxExecResult(false, "Недопустимый путь файла: $relativeName", -1)
        return try {
            file.parentFile?.mkdirs()
            file.writeText(content)
            SandboxExecResult(true, "Записано ${content.length} симв. в ${file.relativeTo(root).path}", 0)
        } catch (e: Exception) {
            SandboxExecResult(false, "Ошибка записи: ${e.localizedMessage}", -1)
        }
    }

    fun deleteFile(context: Context, relativeName: String): Boolean {
        val root = getSandboxDir(context)
        val file = resolveSafeFile(root, relativeName) ?: return false
        return file.exists() && file.delete()
    }

    suspend fun runShellCommand(context: Context, command: String): SandboxExecResult = withContext(Dispatchers.IO) {
        val output = when (command.trim()) {
            "ls", "ls -la" -> listFiles(context).joinToString("\n") { it.name + "  " + it.sizeBytes + " Б" }.ifEmpty { "Папка пуста" }
            "date" -> java.util.Date().toString()
            "info", "uname -a && date && df -h ." -> "Android " + android.os.Build.VERSION.RELEASE +
                "\n" + java.util.Date() + "\nСвободно: " + (getSandboxDir(context).usableSpace / 1048576) + " МБ"
            else -> return@withContext SandboxExecResult(false, "Доступны только ls, ls -la, date и info", -1)
        }
        SandboxExecResult(true, output.take(MAX_OUTPUT_CHARS))
    }

    suspend fun runJavaScript(context: Context, script: String): SandboxExecResult {
        val clean = script.trim()
        if (clean.isBlank()) return SandboxExecResult(false, "Пустой JS-скрипт", -1)

        return withContext(Dispatchers.Main) {
            val logs = mutableListOf<String>()
            val webView = WebView(context.applicationContext).apply {
                settings.javaScriptEnabled = true
                settings.blockNetworkLoads = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.domStorageEnabled = false
                settings.cacheMode = WebSettings.LOAD_NO_CACHE
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(cm: ConsoleMessage?): Boolean {
                        if (cm != null && !cm.message().isNullOrBlank()) {
                            if (logs.size < 100) logs.add(cm.message().take(1024))
                        }
                        return true
                    }
                }
            }

            try {
                val escapedScript = org.json.JSONObject.quote(clean)
                val wrapper = """
                    (function() {
                        try {
                            var __res = eval($escapedScript);
                            if (__res === undefined) return "";
                            if (typeof __res === "object") return JSON.stringify(__res, null, 2);
                            return String(__res);
                        } catch (e) {
                            return "__JS_ERROR__:" + (e && e.message ? e.message : String(e));
                        }
                    })();
                """.trimIndent()

                val evalOut = withTimeoutOrNull(5_000L) {
                    suspendCancellableCoroutine<String?> { cont ->
                        Handler(Looper.getMainLooper()).post {
                            webView.evaluateJavascript(wrapper) { value ->
                                if (cont.isActive) cont.resume(value)
                            }
                        }
                    }
                }

                if (evalOut == null) {
                    return@withContext SandboxExecResult(false, "Таймаут JS (5 сек).", -1)
                }

                val decoded = try {
                    val parsed = JSONTokener(evalOut).nextValue()
                    if (parsed == org.json.JSONObject.NULL) "" else parsed.toString()
                } catch (_: Exception) {
                    evalOut
                }

                if (decoded.startsWith("__JS_ERROR__:")) {
                    val errText = decoded.removePrefix("__JS_ERROR__:")
                    val combined = (logs + "Error: $errText").joinToString("\n").take(MAX_OUTPUT_CHARS)
                    SandboxExecResult(false, combined, 1)
                } else {
                    val combined = buildString {
                        if (logs.isNotEmpty()) {
                            append(logs.joinToString("\n"))
                        }
                        if (decoded.isNotBlank() && decoded != "null") {
                            if (isNotEmpty()) append("\n")
                            append("=> ").append(decoded)
                        }
                    }.ifBlank { "(успешно, без вывода)" }.take(MAX_OUTPUT_CHARS)
                    SandboxExecResult(true, combined, 0)
                }
            } catch (e: Exception) {
                SandboxExecResult(false, "Ошибка JS-песочницы: ${e.localizedMessage}", -1)
            } finally {
                webView.destroy()
            }
        }
    }
}
