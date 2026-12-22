package com.example.localai

/**
 * Custom Omni Chat Template, Stop-Sequence & Real-Time Loop-Breaker Engine.
 *
 * Fixes three major failure modes seen with mobile GGUF wrappers on Android:
 * 1. Wrapper fallback to ChatML (`<|im_start|>`) for Llama 3 / Gemma / Phi / Mistral GGUFs whose
 *    Jinja templates fail C++ compilation — causing infinite `<|im_start|>assistant` token loops.
 * 2. Missing EOT/turn-injection stop sequences allowing models to hallucinate fake multi-turn
 *    blocks forever until `n_predict` runs out.
 * 3. Repetitive loop stalls on small Q4 quantized models (detected live in stream & aborted).
 */
enum class ChatTemplateFamily {
    LLAMA3,
    GEMMA,
    PHI3,
    MISTRAL,
    CHATML
}

object OmniChatTemplateEngine {

    private val forbiddenTurnLeaks = listOf(
        "<|im_start|>",
        "</|im_start|>",
        "<|start_header_id|>",
        "<start_of_turn>",
        "<|user|>",
        "<|system|>",
        "\nUser:",
        "\nuser:",
        "\nAssistant:",
        "\nassistant:",
        "\nПользователь:",
        "\nМодель:"
    )

    fun detectFamily(
        modelName: String,
        modelDetails: Map<String, Any>? = null
    ): ChatTemplateFamily {
        val lowerName = modelName.lowercase()
        val meta = modelDetails?.get("metadata") as? Map<*, *>
        val arch = (meta?.get("general.architecture") ?: modelDetails?.get("desc"))
            ?.toString()?.lowercase().orEmpty()
        val rawTemplate = meta?.get("tokenizer.chat_template")?.toString()?.lowercase().orEmpty()

        // Inspect embedded GGUF template/architecture metadata first when unambiguous
        if (rawTemplate.contains("<|start_header_id|>") || rawTemplate.contains("<|eot_id|>")) {
            return ChatTemplateFamily.LLAMA3
        }
        if (rawTemplate.contains("<start_of_turn>") || rawTemplate.contains("<end_of_turn>")) {
            return ChatTemplateFamily.GEMMA
        }
        if (rawTemplate.contains("<|user|>") && rawTemplate.contains("<|assistant|>")) {
            return ChatTemplateFamily.PHI3
        }
        if (rawTemplate.contains("[inst]") && rawTemplate.contains("[/inst]")) {
            return ChatTemplateFamily.MISTRAL
        }
        if (rawTemplate.contains("<|im_start|>") && rawTemplate.contains("<|im_end|>")) {
            return ChatTemplateFamily.CHATML
        }

        // Fall back to explicit model name / architecture heuristics
        return when {
            lowerName.contains("llama-3") ||
                lowerName.contains("llama3") ||
                lowerName.contains("llama-3.") ||
                lowerName.contains("saiga_llama3") ||
                lowerName.contains("vikhr-llama-3") ||
                lowerName.contains("distill-llama") -> ChatTemplateFamily.LLAMA3

            lowerName.contains("gemma") || arch.contains("gemma") -> ChatTemplateFamily.GEMMA

            lowerName.contains("phi-3") ||
                lowerName.contains("phi3") ||
                lowerName.contains("phi-4") ||
                lowerName.contains("phi4") ||
                arch.contains("phi3") -> ChatTemplateFamily.PHI3

            lowerName.contains("mistral") || lowerName.contains("ministral") -> ChatTemplateFamily.MISTRAL

            else -> ChatTemplateFamily.CHATML
        }
    }

    /**
     * Checks if native `getFormattedChat()` returned an invalid or mismatched ChatML fallback
     * (e.g. `<|im_start|>` for a Llama 3.2 / Gemma / Phi / Mistral model).
     */
    fun shouldOverrideNativeTemplate(
        family: ChatTemplateFamily,
        nativeFormatted: String
    ): Boolean {
        if (nativeFormatted.isBlank()) return true
        return when (family) {
            ChatTemplateFamily.LLAMA3 -> !nativeFormatted.contains("<|start_header_id|>")
            ChatTemplateFamily.GEMMA -> !nativeFormatted.contains("<start_of_turn>")
            ChatTemplateFamily.PHI3 -> !nativeFormatted.contains("<|assistant|>")
            ChatTemplateFamily.MISTRAL -> !nativeFormatted.contains("[INST]")
            ChatTemplateFamily.CHATML -> false // Unknown families can have a valid native template.
        }
    }

    /**
     * Deterministic prompt formatter preserving a stable KV-cache prefix across turns.
     */
    fun formatPrompt(
        family: ChatTemplateFamily,
        systemPrompt: String,
        history: List<Pair<String, String>>,
        userMessage: String
    ): String {
        val sys = systemPrompt.trim()
        val turns = buildList {
            history.forEach { (role, content) ->
                val clean = content.trim()
                if (clean.isNotBlank()) {
                    add((if (role == "assistant") "assistant" else "user") to clean)
                }
            }
            add("user" to userMessage.trim())
        }

        return when (family) {
            ChatTemplateFamily.LLAMA3 -> buildString {
                append("<|begin_of_text|>")
                if (sys.isNotBlank()) {
                    append("<|start_header_id|>system<|end_header_id|>\n\n")
                    append(sys)
                    append("<|eot_id|>")
                }
                for ((role, content) in turns) {
                    append("<|start_header_id|>").append(role).append("<|end_header_id|>\n\n")
                    append(content)
                    append("<|eot_id|>")
                }
                append("<|start_header_id|>assistant<|end_header_id|>\n\n")
            }

            ChatTemplateFamily.GEMMA -> buildString {
                var systemMerged = false
                for ((idx, pair) in turns.withIndex()) {
                    val (role, content) = pair
                    val gemmaRole = if (role == "assistant") "model" else "user"
                    append("<start_of_turn>").append(gemmaRole).append('\n')
                    if (gemmaRole == "user" && !systemMerged && sys.isNotBlank()) {
                        append(sys).append("\n\n")
                        systemMerged = true
                    } else if (idx == 0 && gemmaRole != "user" && sys.isNotBlank()) {
                        append(sys).append("\n\n")
                        systemMerged = true
                    }
                    append(content)
                    append("<end_of_turn>\n")
                }
                append("<start_of_turn>model\n")
            }

            ChatTemplateFamily.PHI3 -> buildString {
                if (sys.isNotBlank()) {
                    append("<|system|>\n").append(sys).append("<|end|>\n")
                }
                for ((role, content) in turns) {
                    val tag = if (role == "assistant") "<|assistant|>" else "<|user|>"
                    append(tag).append('\n').append(content).append("<|end|>\n")
                }
                append("<|assistant|>\n")
            }

            ChatTemplateFamily.MISTRAL -> buildString {
                append("<s>")
                var systemMerged = false
                var pendingUser: String? = null
                for ((role, content) in turns) {
                    if (role == "user") {
                        val merged = if (!systemMerged && sys.isNotBlank()) {
                            systemMerged = true
                            "$sys\n\n$content"
                        } else content
                        pendingUser = merged
                        append("[INST] ").append(merged).append(" [/INST]")
                    } else {
                        if (pendingUser != null) {
                            append(content).append("</s>")
                            pendingUser = null
                        }
                    }
                }
            }

            ChatTemplateFamily.CHATML -> buildString {
                if (sys.isNotBlank()) {
                    append("<|im_start|>system\n").append(sys).append("<|im_end|>\n")
                }
                for ((role, content) in turns) {
                    append("<|im_start|>").append(role).append('\n')
                    append(content).append("<|im_end|>\n")
                }
                append("<|im_start|>assistant\n")
            }
        }
    }

    fun stopTokensForFamily(family: ChatTemplateFamily): List<String> {
        val base = linkedSetOf(
            "<|im_end|>",
            "<|im_start|>",
            "</|im_start|>",
            "<|eot_id|>",
            "<|end_of_text|>",
            "<|start_header_id|>",
            "<end_of_turn>",
            "<start_of_turn>",
            "</s>",
            "<|end|>",
            "<|endoftext|>",
            "<|user|>",
            "<|system|>",
            "\nUser:",
            "\nuser:",
            "\nAssistant:",
            "\nassistant:",
            "\nПользователь:",
            "\nМодель:"
        )
        when (family) {
            ChatTemplateFamily.LLAMA3 -> {
                base.add("<|eom_id|>")
            }
            ChatTemplateFamily.GEMMA -> {
                base.add("<eos>")
            }
            else -> {}
        }
        return base.toList()
    }

    /**
     * Real-time streaming loop & turn-leak detector.
     * Returns non-null trimmed clean text when generation should stop immediately,
     * or null if generation looks healthy so far.
     */
    fun detectLoopAndTrim(generated: String): String? {
        if (generated.length < 10) return null

        // 1. Cut immediately if the model leaks a new conversation turn marker
        var earliestLeak = Int.MAX_VALUE
        for (marker in forbiddenTurnLeaks) {
            val idx = generated.indexOf(marker)
            if (idx >= 0 && idx < earliestLeak) {
                earliestLeak = idx
            }
        }
        if (earliestLeak != Int.MAX_VALUE) {
            return generated.substring(0, earliestLeak).trim()
        }

        // Only consecutive repeats. Two matching lines in a list or code are valid.
        val lines = generated.takeLast(900).trimEnd().split('\n').takeLast(3)
        if (lines.size == 3 && lines.last().trim().length >= 12 &&
            lines.all { it.trim() == lines.last().trim() }) {
            return generated.trimEnd().substringBeforeLast('\n').substringBeforeLast('\n').trim()
        }

        if (lines.size == 3 && lines.last().trim().length >= 12 &&
            lines[1].trim() == lines[2].trim()) {
            return generated.trimEnd().substringBeforeLast('\n').trim()
        }

        // 3. Detect back-to-back trailing phrase loops without newlines (len 18..56 repeated 3x)
        if (generated.length >= 72) {
            val tail = generated.takeLast(180)
            for (len in 18..minOf(56, tail.length / 3)) {
                val chunk = tail.takeLast(len)
                if (chunk.isBlank()) continue
                val triple = chunk + chunk + chunk
                val idx = generated.indexOf(triple)
                if (idx >= 0) {
                    return generated.substring(0, idx + len).trim()
                }
            }
        }

        return null
    }

    fun cleanGeneratedReply(raw: String, checkLoops: Boolean = true): String {
        var text = if (checkLoops) detectLoopAndTrim(raw) ?: raw else raw
        val removeTokens = listOf(
            "<|im_end|>",
            "<|im_start|>assistant",
            "<|im_start|>user",
            "<|im_start|>system",
            "<|im_start|>",
            "</|im_start|>assistant",
            "</|im_start|>",
            "<|eot_id|>",
            "<|end_of_text|>",
            "<|start_header_id|>assistant<|end_header_id|>",
            "<|start_header_id|>",
            "<|end_header_id|>",
            "<end_of_turn>",
            "<start_of_turn>model",
            "<start_of_turn>user",
            "<start_of_turn>",
            "</s>",
            "<|end|>",
            "<|endoftext|>",
            "<|assistant|>",
            "<|user|>",
            "<|system|>"
        )
        for (t in removeTokens) {
            text = text.replace(t, "")
        }
        text = text.replace(Regex("""<think>\s*</think>"""), "")
        return text.trim()
    }
}
