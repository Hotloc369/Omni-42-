package com.example.localai

import com.example.data.local.ChatEntity
import com.example.data.local.MessageEntity
import com.example.data.model.DeviceActionSerializer
import kotlin.math.ceil

data class PackedContextResult(
    val enrichedSystemPrompt: String,
    val historyPairs: List<Pair<String, String>>,
    val updatedMemorySummary: String?,
    val updatedSummarizedUpToMsgId: Long,
    val compressedMessagesCount: Int,
    val activeRecentCount: Int,
    val estimatedTokensUsed: Int,
    val contextLimitTokens: Int
)

/**
 * Anti-Amnesia Hierarchical Context Compression Engine.
 *
 * Keeps conversations coherent even when exceeding the model's n_ctx multiple times (2x-10x+):
 * 1. Measures exact GGUF token usage (or multilingual Cyrillic/Latin token estimate for Cloud/API).
 * 2. Packs as many recent verbatim turns as fit safely within the context window budget.
 * 3. Incrementally distills evicted older turns into a structured persistent episodic memory
 *    (user constraints/facts, names, numbers, decisions, executed actions, dialogue thread)
 *    without blocking generation or losing reasoning quality.
 */
object ContextMemoryEngine {

    private val importantFactMarkers = listOf(
        "меня зовут", "я ", "мой ", "моя ", "моё ", "мои ", "запомни", "не забудь",
        "всегда", "никогда", "используй", "нужно", "хочу", "решил", "договорились",
        "пароль", "код", "адрес", "проект", "бюджет", "срок", "дата", "правило",
        "my name", "remember", "always", "never", "prefer", "project", "rule"
    )

    fun estimateTokens(text: String): Int {
        if (text.isBlank()) return 0
        // Russian Cyrillic averages ~2.3-2.8 chars/token across Qwen/Llama/Gemma BPE tokenizers
        return ceil(text.length / 2.5).toInt().coerceAtLeast(1)
    }

    suspend fun packContext(
        chat: ChatEntity?,
        allMessages: List<MessageEntity>,
        currentUserMessage: String,
        baseSystemPrompt: String,
        contextLimitTokens: Int,
        reserveOutputTokens: Int,
        screenContextSnippet: String = "",
        exactTokenCounter: (suspend (String) -> Int)? = null
    ): PackedContextResult {
        suspend fun measure(text: String): Int {
            if (text.isBlank()) return 0
            val exact = exactTokenCounter?.invoke(text) ?: -1
            return if (exact > 0) exact else estimateTokens(text)
        }

        val safeCtx = contextLimitTokens.coerceAtLeast(512)
        val safeReserve = reserveOutputTokens.coerceIn(32, (safeCtx * 0.35f).toInt())

        val existingSummary = chat?.memorySummary.orEmpty()
        val existingUpToId = chat?.summarizedUpToMsgId ?: 0L

        val sysTokens = measure(baseSystemPrompt)
        val screenTokens = measure(screenContextSnippet)
        val userTokens = measure(currentUserMessage) + 16
        val overheadTokens = sysTokens + screenTokens + userTokens + safeReserve + 96

        val maxMemoryTokens = (safeCtx * 0.22f).toInt().coerceIn(220, 650)
        val totalWindowForHistoryAndMemory = (safeCtx - overheadTokens).coerceAtLeast(0)

        // Exclude the just-inserted trailing user message if it's already in allMessages
        val candidateHistory = if (allMessages.isNotEmpty() &&
            allMessages.last().role == "user" &&
            allMessages.last().content.trim() == currentUserMessage.trim()
        ) {
            allMessages.dropLast(1)
        } else {
            allMessages
        }.filter { it.content.isNotBlank() || it.hasAction }

        // Pack newest messages backwards within budget (leaving room for memory summary if needed)
        val memoryReserveIfNeeded = if (candidateHistory.size > 4 || existingSummary.isNotBlank()) {
            maxMemoryTokens.coerceAtMost(totalWindowForHistoryAndMemory / 2)
        } else 0
        val rawHistoryBudget = (totalWindowForHistoryAndMemory - memoryReserveIfNeeded).coerceAtLeast(0)

        val selectedReversed = mutableListOf<MessageEntity>()
        var usedHistoryTokens = 0

        for (i in candidateHistory.indices.reversed()) {
            val msg = candidateHistory[i]
            val formattedContent = formatMessageForHistory(msg)
            val msgTok = measure(formattedContent) + 6

            // If single old message is huge, truncate only if we have zero messages yet
            if (rawHistoryBudget > 0 && selectedReversed.isEmpty() && msgTok > rawHistoryBudget) {
                val allowedChars = (rawHistoryBudget * 2.2f).toInt().coerceAtLeast(180)
                selectedReversed.add(msg.copy(content = formattedContent.takeLast(allowedChars)))
                usedHistoryTokens += rawHistoryBudget
                break
            }

            if (usedHistoryTokens + msgTok > rawHistoryBudget) {
                break
            }
            selectedReversed.add(msg)
            usedHistoryTokens += msgTok
        }

        val activeRecent = selectedReversed.reversed()
        val firstKeptIndex = candidateHistory.size - activeRecent.size
        val evictedMessages = if (firstKeptIndex > 0) candidateHistory.subList(0, firstKeptIndex) else emptyList()

        // Find evicted messages that haven't been compacted into persistent memory yet
        val newlyEvicted = evictedMessages.filter { it.id > existingUpToId }
        val maxNewlyEvictedId = newlyEvicted.maxOfOrNull { it.id } ?: existingUpToId

        val finalSummary = if (newlyEvicted.isNotEmpty()) {
            mergeIntoStructuredMemory(
                previousSummary = existingSummary,
                newEvicted = newlyEvicted,
                maxChars = (maxMemoryTokens * 2.4f).toInt().coerceIn(500, 1800)
            )
        } else {
            existingSummary
        }

        val enrichedSystem = buildString {
            append(baseSystemPrompt.trim())
            if (finalSummary.isNotBlank()) {
                append("\n\n[ДОЛГОВРЕМЕННАЯ СЖАТАЯ ПАМЯТЬ ДИАЛОГА — НЕ ТЕРЯЙ ЭТИ ФАКТЫ]:\n")
                append(finalSummary.take((maxMemoryTokens * 2.4f).toInt().coerceAtMost(safeCtx)))
            }
            if (screenContextSnippet.isNotBlank()) {
                append("\n\n")
                append(screenContextSnippet.trim())
            }
        }

        val historyPairs = activeRecent.map { msg ->
            msg.role to formatMessageForHistory(msg)
        }

        val compressedCount = evictedMessages.size
        val totalUsed = overheadTokens + usedHistoryTokens + measure(finalSummary)

        return PackedContextResult(
            enrichedSystemPrompt = enrichedSystem,
            historyPairs = historyPairs,
            updatedMemorySummary = if (newlyEvicted.isNotEmpty()) finalSummary else null,
            updatedSummarizedUpToMsgId = maxNewlyEvictedId,
            compressedMessagesCount = compressedCount,
            activeRecentCount = activeRecent.size,
            estimatedTokensUsed = totalUsed.coerceAtMost(safeCtx),
            contextLimitTokens = safeCtx
        )
    }

    private fun formatMessageForHistory(msg: MessageEntity): String {
        val actions = if (msg.actionsJson.isNotBlank()) {
            DeviceActionSerializer.fromJson(msg.actionsJson)
        } else emptyList()

        return buildString {
            if (actions.isNotEmpty()) {
                append("[Выполнено: ")
                append(actions.joinToString("; ") { "${it.title}=${it.statusText}" })
                append("] ")
            } else if (msg.hasAction && msg.actionTitle.isNotBlank()) {
                append("[Выполнено: ${msg.actionTitle}=${msg.actionStatusText}] ")
            }
            append(msg.content.trim())
        }.trim()
    }

    /**
     * Distills evicted messages into a structured, non-degrading memory block:
     * - Persistent Facts / User Rules / Names / Numbers
     * - Executed Device Tasks
     * - Chronological Dialogue Anchors
     */
    private fun mergeIntoStructuredMemory(
        previousSummary: String,
        newEvicted: List<MessageEntity>,
        maxChars: Int
    ): String {
        val explicitFacts = LinkedHashSet<String>()
        val secondaryFacts = LinkedHashSet<String>()
        val recentTopics = ArrayList<String>()

        // Preserve earlier persistent facts & condensed topics
        if (previousSummary.isNotBlank()) {
            previousSummary.lines().forEach { rawLine ->
                val line = rawLine.trim()
                when {
                    line.startsWith("• Правило:") -> explicitFacts.add(line)
                    line.startsWith("• Факт:") -> secondaryFacts.add(line)
                    line.startsWith("• Тема:") -> recentTopics.add(line)
                }
            }
        }

        var i = 0
        while (i < newEvicted.size) {
            val msg = newEvicted[i]
            val clean = msg.content.replace(Regex("\\s+"), " ").trim()
            if (msg.role == "user" && clean.isNotBlank()) {
                val lower = clean.lowercase()
                val hasStrongMarker = importantFactMarkers.any { lower.contains(it) }
                val hasCodeOrDomain = Regex("""\d{4,}|[A-Za-z_]{3,}\.[A-Za-z]{2,}""").containsMatchIn(clean)

                if (hasStrongMarker) {
                    explicitFacts.add("• Правило: ${clean.take(160)}")
                } else if (hasCodeOrDomain) {
                    secondaryFacts.add("• Факт: ${clean.take(140)}")
                }

                // Pair with immediate assistant reply if present
                val nextMsg = newEvicted.getOrNull(i + 1)
                if (nextMsg != null && nextMsg.role == "assistant") {
                    val aiClean = formatMessageForHistory(nextMsg).replace(Regex("\\s+"), " ").trim()
                    val qPart = clean.take(90)
                    val aPart = aiClean.take(110)
                    if (qPart.isNotBlank() && aPart.isNotBlank()) {
                        recentTopics.add("• Тема: «$qPart» → «$aPart»")
                    }
                    i += 2
                    continue
                } else {
                    recentTopics.add("• Тема: Запрос «${clean.take(110)}»")
                }
            } else if (msg.role == "assistant" && (msg.hasAction || msg.actionsJson.isNotBlank())) {
                val actText = formatMessageForHistory(msg).take(120)
                if (actText.isNotBlank()) {
                    recentTopics.add("• Тема: $actText")
                }
            }
            i++
        }

        // Preserve explicit rules/identity facts first, then recent secondary facts, then condensed topics
        val keptFacts = (explicitFacts.toList().takeLast(8) + secondaryFacts.toList().takeLast(4))
            .distinct()
            .take(12)
        val keptTopics = recentTopics.takeLast(8)

        val sb = StringBuilder()
        if (keptFacts.isNotEmpty()) {
            sb.append("Ключевые факты и условия:\n")
            keptFacts.forEach { sb.append(it).append('\n') }
        }
        if (keptTopics.isNotEmpty()) {
            sb.append("Краткая история раннего диалога:\n")
            keptTopics.forEach { sb.append(it).append('\n') }
        }

        var result = sb.toString().trim()
        if (result.length > maxChars) {
            // Trim oldest topics first while preserving persistent facts!
            val mutableTopics = keptTopics.toMutableList()
            while (result.length > maxChars && mutableTopics.size > 2) {
                mutableTopics.removeAt(0)
                val trimmed = StringBuilder()
                if (keptFacts.isNotEmpty()) {
                    trimmed.append("Ключевые факты и условия:\n")
                    keptFacts.forEach { trimmed.append(it).append('\n') }
                }
                if (mutableTopics.isNotEmpty()) {
                    trimmed.append("Краткая история раннего диалога:\n")
                    mutableTopics.forEach { trimmed.append(it).append('\n') }
                }
                result = trimmed.toString().trim()
            }
            if (result.length > maxChars) {
                result = result.takeLast(maxChars)
            }
        }
        return result
    }
}
