package com.example.localai

import com.example.data.local.MessageEntity

/**
 * Fast Cross-Chat & Sandbox RAG Memory Search Engine.
 * Finds relevant past facts, decisions, and sandbox file snippets across ALL chats
 * without requiring external embedding APIs or bloating context tokens.
 */
object MemorySearchEngine {

    private val stopWords = setOf(
        "и", "в", "во", "на", "по", "с", "со", "к", "ко", "от", "до", "из", "у", "о", "об",
        "за", "для", "что", "как", "где", "когда", "это", "то", "не", "да", "но", "или", "же",
        "бы", "ли", "мне", "меня", "тебя", "ты", "вы", "мы", "он", "она", "они", "мой", "моя",
        "привет", "пожалуйста", "сделай", "скажи", "напиши", "помоги", "можешь",
        "the", "and", "for", "with", "that", "this", "what", "how", "are", "you", "can"
    )

    fun tokenizeQuery(text: String): Set<String> {
        return Regex("""[\p{L}\p{N}_-]{3,}""")
            .findAll(text.lowercase())
            .map { it.value }
            .filter { it !in stopWords }
            .toSet()
    }

    fun searchRelevantMemories(
        query: String,
        allChatMessages: List<MessageEntity>,
        currentChatId: Long,
        sandboxFiles: List<SandboxFileItem> = emptyList(),
        sandboxSnippetProvider: ((String) -> String)? = null,
        maxSnippets: Int = 4,
        maxTotalChars: Int = 1100
    ): String {
        val terms = tokenizeQuery(query)
        if (terms.isEmpty()) return ""

        data class ScoredHit(val score: Double, val label: String)
        val hits = mutableListOf<ScoredHit>()

        // 1. Score messages from OTHER chats (cross-chat long-term recall)
        for (msg in allChatMessages) {
            if (msg.chatId == currentChatId) continue
            val content = msg.content.trim()
            if (content.length < 12) continue

            val lower = content.lowercase()
            var matchScore = 0.0
            for (term in terms) {
                val stem = if (term.length >= 5) term.dropLast(1) else term
                if (lower.contains(stem)) {
                    matchScore += if (term.any { it.isDigit() }) 2.5 else 1.2
                }
            }
            if (matchScore >= 1.5) {
                val roleTag = if (msg.role == "user") "Вы ранее" else "Omni ранее"
                val snippet = content.replace(Regex("\\s+"), " ").take(220)
                hits.add(ScoredHit(matchScore, "• [$roleTag]: $snippet"))
            }
        }

        // 2. Score sandbox workspace files if relevant
        for (file in sandboxFiles) {
            val lowerName = file.name.lowercase()
            var score = 0.0
            for (term in terms) {
                if (lowerName.contains(term)) score += 2.2
            }
            if (score > 0.0 && sandboxSnippetProvider != null) {
                val preview = sandboxSnippetProvider(file.name).replace(Regex("\\s+"), " ").take(180)
                hits.add(ScoredHit(score, "• [Файл песочницы ${file.name}]: $preview"))
            }
        }

        if (hits.isEmpty()) return ""

        val top = hits.sortedByDescending { it.score }
            .distinctBy { it.label }
            .take(maxSnippets)

        val sb = StringBuilder()
        sb.append("[RAG-ПАМЯТЬ ИЗ ПРОШЛЫХ ЧАТОВ И ПЕСОЧНИЦЫ]:\n")
        for (hit in top) {
            if (sb.length + hit.label.length + 2 > maxTotalChars) break
            sb.append(hit.label).append('\n')
        }
        return sb.toString().trim()
    }
}
