package com.example

import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.local.LocalModelEntity
import com.example.localai.LocalLlmManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class LocalSmokeTest {
    @Test fun twoOfflineRequests() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(app.filesDir, "local_models").listFiles()?.filter {
            it.name.endsWith(".gguf", true) && it.isFile
        }?.minByOrNull { it.length() }
        assumeTrue("Download a GGUF first", file != null)
        val gguf = requireNotNull(file)
        val model = LocalModelEntity("smoke", gguf.name, "DOWNLOADED", gguf.absolutePath,
            fileSizeBytes = gguf.length(), contextSize = 1024, threads = 2,
            maxTokens = 48, keepAliveInBackground = false)
        try {
            for (query in listOf("Сколько будет 2+2?", "Назови один цвет.")) {
                val reply = LocalLlmManager.generateReply(app, query, emptyList(),
                    "Ответь кратко.", model).getOrThrow()
                assertTrue(reply.text.isNotBlank())
                assertTrue(reply.tokensPerSecond > 0)
            }
        } finally {
            LocalLlmManager.unloadModel(app)
        }
    }
}
