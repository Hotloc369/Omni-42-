package com.example

import com.example.localai.*
import com.example.device.*
import com.example.data.model.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class OmniTest {
    @Test fun smallContext() = runBlocking {
        val turns = listOf("user" to "a", "assistant" to "b", "user" to "c", "assistant" to "d")
        val result = PromptBudget.fit(512, 128, turns, { h -> "z".repeat(100 + 100 * h.size) }, { it.length })
        assertEquals(300, result.inputTokens)
        assertEquals(128, result.outputTokens)
    }

    @Test fun longPromptKeepsUserText() = runBlocking {
        val result = PromptBudget.fit(512, 128, emptyList(), { "current" }, { 450 })
        assertEquals("current", result.text)
        assertEquals(46, result.outputTokens)
    }

    @Test fun rejectOverflow() = runBlocking {
        val result = runCatching { PromptBudget.fit(512, 128, emptyList(), { "prompt" }, { 512 }) }
        assertTrue(result.isFailure)
    }

    @Test fun linkHandling() {
        assertEquals("user/name-1.5", ModelLinks.repo("https://huggingface.co/user/name-1.5/tree/main"))
        assertEquals("https://huggingface.co/a/b/resolve/main/test.gguf",
            ModelLinks.normalize("https://huggingface.co/a/b/blob/main/test.gguf"))
        assertNull(ModelLinks.repo("https://example.org/b"))
        assertTrue(ModelLinks.standalone("chat.Q4_K_M.GGUF"))
        assertFalse(ModelLinks.standalone("model-00001-of-00004.gguf"))
        assertFalse(ModelLinks.standalone("mmproj-bf16.gguf"))
        assertFalse(ModelLinks.standalone("model.llamafile"))
    }

    @Test fun repeats() {
        val line = "Очень длинная строка"
        assertNull(OmniChatTemplateEngine.detectLoopAndTrim("$line\nДругое\n$line"))
        assertEquals(line, OmniChatTemplateEngine.detectLoopAndTrim("$line\n$line\n$line"))
        assertEquals("Ответ", OmniChatTemplateEngine.cleanGeneratedReply("Ответ<|im_end|>"))
    }

    @Test fun preserveCommands() {
        assertEquals(2, DeviceCommander.splitClauses("назад и назад").size)
    }

    @Test fun safeDefaults() {
        val cfg = AiConfig()
        assertFalse(cfg.shareScreen || cfg.shareMemory || cfg.pluginDeviceControl)
        assertNull(OmniSandboxEngine.resolveSafeFile(File("sandbox"), "../config"))
    }

    @Test fun declineStopsQueue() = runBlocking {
        val gate = ActionApproval()
        val request = async(start = CoroutineStart.UNDISPATCHED) {
            runCatching { gate.check(listOf(DeviceAction(type = ActionType.OPEN_APP))) }
        }
        gate.pending.value!!.answer.complete(false)
        assertTrue(request.await().exceptionOrNull() is ActionDeclined)
        assertNull(gate.pending.value)
    }
}
