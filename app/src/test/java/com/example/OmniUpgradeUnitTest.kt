package com.example

import com.example.data.local.ChatEntity
import com.example.data.local.MessageEntity
import com.example.data.model.ActionType
import com.example.data.model.AiCompany
import com.example.data.model.AiConfig
import com.example.data.model.AiProvider
import com.example.data.model.buildCompanyCatalogEntries
import com.example.data.remote.AiService
import com.example.device.DeviceCommander
import com.example.localai.ChatTemplateFamily
import com.example.localai.ContextMemoryEngine
import com.example.localai.LocalLlmManager
import com.example.localai.MemorySearchEngine
import com.example.localai.OmniChatTemplateEngine
import com.example.localai.OmniSandboxEngine
import com.example.localai.SandboxFileItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OmniUpgradeUnitTest {

    @Test
    fun `splitClauses splits 11 tasks in one prompt`() {
        val prompt = """
            1. Включи фонарик
            2. Установи громкость 60%
            3. Открой настройки
            4. Прокрути вниз
            5. Прокрути вверх
            6. Проверь батарею
            7. Поставь таймер на 5 минут
            8. Поставь будильник на 8:00
            9. Открой Telegram
            10. Нажми Поиск
            11. Напиши Привет!
        """.trimIndent()

        val clauses = DeviceCommander.splitClauses(prompt)
        assertEquals(11, clauses.size)
        assertEquals("Включи фонарик", clauses[0])
        assertEquals("Открой Telegram", clauses[8])
        assertEquals("Напиши Привет!", clauses[10])
    }

    @Test
    fun `splitClauses splits natural Russian conjunctions`() {
        val prompt = "Включи фонарик, открой настройки и убавь громкость, затем поставь таймер на 3 минуты, потом проверь батарею и открой камеру"
        val clauses = DeviceCommander.splitClauses(prompt)
        assertEquals(6, clauses.size)
    }

    @Test
    fun `extractAllActionsFromAiReply parses 12 sequential action tags`() {
        val aiService = AiService()
        val reply = """
            Выполняю все задачи по порядку!
            [[ACTION:FLASHLIGHT_ON]]
            [[ACTION:VOLUME:60]]
            [[ACTION:OPEN_SETTINGS]]
            [[ACTION:UI_SCROLL:DOWN]]
            [[ACTION:UI_SCROLL:UP]]
            [[ACTION:BATTERY]]
            [[ACTION:TIMER:5]]
            [[ACTION:ALARM:08:00]]
            [[ACTION:OPEN_APP:Telegram]]
            [[ACTION:UI_TAP:Поиск]]
            [[ACTION:UI_TYPE:Привет!]]
            [[ACTION:UI_NAV:BACK]]
        """.trimIndent()

        val (actions, clean) = aiService.extractAllActionsFromAiReply(reply)
        assertEquals(12, actions.size)
        assertEquals(ActionType.FLASHLIGHT, actions[0].type)
        assertEquals(ActionType.VOLUME, actions[1].type)
        assertEquals(ActionType.SETTINGS, actions[2].type)
        assertEquals(ActionType.UI_SCROLL, actions[3].type)
        assertEquals(ActionType.UI_SCROLL, actions[4].type)
        assertEquals(ActionType.BATTERY, actions[5].type)
        assertEquals(ActionType.TIMER, actions[6].type)
        assertEquals(ActionType.ALARM, actions[7].type)
        assertEquals(ActionType.OPEN_APP, actions[8].type)
        assertEquals(ActionType.UI_TAP, actions[9].type)
        assertEquals(ActionType.UI_TYPE, actions[10].type)
        assertEquals(ActionType.UI_NAV, actions[11].type)
        assertEquals("Выполняю все задачи по порядку!", clean)
    }

    @Test
    fun `buildCompanyCatalogEntries includes major creator companies`() {
        val entries = buildCompanyCatalogEntries(localModelNames = listOf("Qwen3-4B-Instruct-Q4_K_M"))
        val companies = entries.map { it.company }.toSet()
        assertTrue(companies.contains(AiCompany.OPENAI))
        assertTrue(companies.contains(AiCompany.GOOGLE))
        assertTrue(companies.contains(AiCompany.ANTHROPIC))
        assertTrue(companies.contains(AiCompany.XAI))
        assertTrue(companies.contains(AiCompany.DEEPSEEK))
        assertTrue(companies.contains(AiCompany.ALIBABA))
        assertTrue(companies.contains(AiCompany.META))
    }

    @Test
    fun `contextMemoryEngine compresses oversized history without amnesia`() = runBlocking {
        val chat = ChatEntity(id = 1L, title = "Long Chat")
        val longMessages = (1..40).map { idx ->
            val role = if (idx % 2 == 1) "user" else "assistant"
            val text = if (idx == 1) {
                "Меня зовут Алексей, запомни что ключ проекта 7492 и я люблю Kotlin и Compose."
            } else {
                "Сообщение $idx с подробным техническим обсуждением архитектуры мобильного ассистента и локальных нейросетей на смартфоне Android."
            }
            MessageEntity(
                id = idx.toLong(),
                chatId = 1L,
                role = role,
                content = text
            )
        }

        val packed = ContextMemoryEngine.packContext(
            chat = chat,
            allMessages = longMessages,
            currentUserMessage = "Напомни, как меня зовут и какой ключ проекта?",
            baseSystemPrompt = "Ты — Omni.",
            contextLimitTokens = 1200,
            reserveOutputTokens = 256
        )

        assertTrue(packed.compressedMessagesCount > 0)
        assertTrue(packed.updatedSummarizedUpToMsgId > 0L)
        assertTrue(!packed.updatedMemorySummary.isNullOrBlank())
        assertTrue(packed.historyPairs.isNotEmpty())
        assertTrue(packed.historyPairs.size < longMessages.size)
        assertTrue(packed.enrichedSystemPrompt.contains("ПАМЯТЬ ДИАЛОГА"))
        assertTrue(packed.enrichedSystemPrompt.contains("7492"))
    }

    @Test
    fun `memorySearchEngine retrieves relevant cross-chat and sandbox snippets`() {
        val messages = listOf(
            MessageEntity(id = 1L, chatId = 10L, role = "user", content = "Напомни про сервер nginx на порту 8443"),
            MessageEntity(id = 2L, chatId = 2L, role = "user", content = "Конфигурация nginx работает на порту 8443 с сертификатом Let's Encrypt"),
            MessageEntity(id = 3L, chatId = 3L, role = "assistant", content = "Рецепт блинов на молоке: 2 яйца и мука")
        )
        val sandboxFiles = listOf(
            SandboxFileItem(name = "nginx_check.sh", sizeBytes = 42, lastModified = 1000L)
        )

        val result = MemorySearchEngine.searchRelevantMemories(
            query = "какой порт nginx и что в скрипте?",
            allChatMessages = messages,
            currentChatId = 10L,
            sandboxFiles = sandboxFiles,
            sandboxSnippetProvider = { fname -> if (fname == "nginx_check.sh") "curl -I https://localhost:8443" else "" }
        )

        assertTrue(result.contains("8443"))
        assertTrue(result.contains("nginx_check.sh"))
        assertTrue(!result.contains("блинов"))
    }

    @Test
    fun `sandbox resolveSafeFile blocks traversal and allows relative paths`() {
        val root = File(System.getProperty("java.io.tmpdir"), "omni_sandbox_test")
        root.mkdirs()

        assertNull(OmniSandboxEngine.resolveSafeFile(root, "../secret.txt"))
        assertNull(OmniSandboxEngine.resolveSafeFile(root, "scripts/../../etc/passwd"))
        val safe = OmniSandboxEngine.resolveSafeFile(root, "scripts/test.js")
        assertNotNull(safe)
        assertTrue(safe!!.path.startsWith(root.canonicalFile.path))
    }

    @Test
    fun `extractAgentActionsFromAiReply parses sandbox and AGENT_NEXT continuation`() {
        val aiService = AiService()
        val reply = """
            Записываю и запускаю скрипт для проверки.
            [[ACTION:SANDBOX_WRITE:calc.js|console.log(21 * 2)]]
            [[ACTION:SANDBOX_JS:21 * 2]]
            [[ACTION:SANDBOX_SH:ls -la]]
            [[ACTION:WAIT:500]]
            [[AGENT_NEXT]]
        """.trimIndent()

        val parsed = aiService.extractAgentActionsFromAiReply(reply)
        assertTrue(parsed.needsAgentContinuation)
        assertEquals(4, parsed.actions.size)
        assertEquals(ActionType.SANDBOX_FILE, parsed.actions[0].type)
        assertEquals(ActionType.SANDBOX_JS, parsed.actions[1].type)
        assertEquals(ActionType.SANDBOX_SH, parsed.actions[2].type)
        assertEquals(ActionType.AGENT_WAIT, parsed.actions[3].type)
        assertEquals("Записываю и запускаю скрипт для проверки.", parsed.cleanText)
    }

    @Test
    fun `computeOptimalThreads avoids slow LITTLE cores and caps uniform weak octa-core SoC`() {
        // Budget SoC: 6 LITTLE cores @ 1800 MHz + 2 big cores @ 2000 MHz (ratio 0.90) -> use capacity when present
        val bigLittleCaps = listOf(280L, 280L, 280L, 280L, 280L, 280L, 1024L, 1024L)
        assertEquals(
            2,
            LocalLlmManager.computeOptimalThreads(
                cpuCapacities = bigLittleCaps,
                cpuMaxFreqs = listOf(1800000L, 1800000L, 1800000L, 1800000L, 1800000L, 1800000L, 2000000L, 2000000L),
                hasDotProdSimd = true,
                totalCores = 8
            )
        )

        // Uniform weak octa-core without dotprod (e.g. Cortex-A53/A55): caps at 3 threads to avoid bus stalls
        assertEquals(
            3,
            LocalLlmManager.computeOptimalThreads(
                cpuCapacities = emptyList(),
                cpuMaxFreqs = List(8) { 1800000L },
                hasDotProdSimd = false,
                totalCores = 8
            )
        )
    }

    @Test
    fun `cleanStopTokens strips empty think blocks and stop markers`() {
        val cleaned = LocalLlmManager.cleanStopTokens("<think>\n</think>\nПривет! Чем помочь?<|im_end|>")
        assertEquals("Привет! Чем помочь?", cleaned)
    }

    @Test
    fun `ultraCompact local prompt omits heavy action tags unless query needs device tools`() {
        val aiService = AiService()
        val cfg = AiConfig(provider = AiProvider.LOCAL_ON_DEVICE, pluginDeviceControl = true)

        val casualPrompt = aiService.buildDeviceControlPrompt(
            config = cfg,
            compactForLocal = true,
            ultraCompact = true,
            userMessageHint = "Привет! Расскажи короткий факт о космосе."
        )
        assertTrue(casualPrompt.contains("внутри Android-приложения Omni"))
        assertFalse(casualPrompt.contains("[[ACTION:"))
        assertTrue(casualPrompt.length < 400)

        val toolPrompt = aiService.buildDeviceControlPrompt(
            config = cfg,
            compactForLocal = true,
            ultraCompact = true,
            userMessageHint = "Включи фонарик и поставь таймер"
        )
        assertTrue(toolPrompt.contains("[[ACTION:FLASHLIGHT_ON/OFF]]"))
    }

    @Test
    fun `custom system prompt keeps Omni app identity and context limits`() {
        val prompt = AiService().buildDeviceControlPrompt(
            config = AiConfig(systemPrompt = "Отвечай одним предложением.")
        )

        assertTrue(prompt.contains("внутри Android-приложения Omni"))
        assertTrue(prompt.contains("Отвечай одним предложением."))
        assertTrue(prompt.contains("если они не переданы"))
    }

    @Test
    fun `omniChatTemplateEngine detects model families and overrides broken ChatML fallback`() {
        assertEquals(
            ChatTemplateFamily.LLAMA3,
            OmniChatTemplateEngine.detectFamily("llama3.2_1b_Q4_K_M", null)
        )
        assertEquals(
            ChatTemplateFamily.GEMMA,
            OmniChatTemplateEngine.detectFamily("google_gemma-4-1b-it-Q4_K_M", null)
        )
        assertEquals(
            ChatTemplateFamily.PHI3,
            OmniChatTemplateEngine.detectFamily("Phi-4-mini-instruct-Q4_K_M", null)
        )
        assertEquals(
            ChatTemplateFamily.CHATML,
            OmniChatTemplateEngine.detectFamily("Qwen3-0.6B-Q4_K_M", null)
        )

        // librnllama fallback emits <|im_start|> for unsupported Llama-3 Jinja templates -> must override
        val brokenFallback = "<|im_start|>system\nТы Omni<|im_end|>\n<|im_start|>user\n50<|im_end|>\n<|im_start|>assistant\n"
        assertTrue(OmniChatTemplateEngine.shouldOverrideNativeTemplate(ChatTemplateFamily.LLAMA3, brokenFallback))
        assertTrue(OmniChatTemplateEngine.shouldOverrideNativeTemplate(ChatTemplateFamily.GEMMA, brokenFallback))
        assertFalse(OmniChatTemplateEngine.shouldOverrideNativeTemplate(ChatTemplateFamily.CHATML, brokenFallback))

        val formattedLlama3 = OmniChatTemplateEngine.formatPrompt(
            family = ChatTemplateFamily.LLAMA3,
            systemPrompt = "Отвечай кратко.",
            history = listOf("user" to "привет", "assistant" to "Привет!"),
            userMessage = "50"
        )
        assertTrue(formattedLlama3.startsWith("<|begin_of_text|><|start_header_id|>system<|end_header_id|>"))
        assertTrue(formattedLlama3.endsWith("<|start_header_id|>assistant<|end_header_id|>\n\n"))
    }

    @Test
    fun `omniChatTemplateEngine loop breaker stops turn leaks and repeated lines`() {
        val leaked = "Теперь у нас есть больше информации.\n<|im_start|>assistant\nОкончательный ответ: 50.\n</|im_start|>assistant\nОкончательный ответ: 50."
        val trimmedLeak = OmniChatTemplateEngine.detectLoopAndTrim(leaked)
        assertEquals("Теперь у нас есть больше информации.", trimmedLeak)

        val repeatedLines = "Готово, значение 50.\nОкончательный ответ: 50.\nОкончательный ответ: 50."
        val trimmedRepeat = OmniChatTemplateEngine.detectLoopAndTrim(repeatedLines)
        assertEquals("Готово, значение 50.\nОкончательный ответ: 50.", trimmedRepeat)

        val clean = OmniChatTemplateEngine.cleanGeneratedReply("Окончательный ответ: 50.<|eot_id|>")
        assertEquals("Окончательный ответ: 50.", clean)
    }
}
