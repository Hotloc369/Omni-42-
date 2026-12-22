package com.example.localai

internal data class PromptBudget(val text: String, val inputTokens: Int, val outputTokens: Int) {
    companion object {
        suspend fun fit(
            capacity: Int, requested: Int, history: List<Pair<String, String>>,
            format: suspend (List<Pair<String, String>>) -> String,
            measure: suspend (String) -> Int
        ): PromptBudget {
            val reserve = requested.coerceIn(16, capacity / 2)
            var turns = history.dropWhile { it.first != "user" }
            while (true) {
                val text = format(turns)
                val count = measure(text)
                require(count > 0) { "Не удалось подсчитать токены модели" }
                val available = capacity - count - 16
                if (available >= reserve || turns.isEmpty()) {
                    require(available >= 16) { "Запрос занимает $count токенов при окне $capacity. Сократите текст или начните новый чат." }
                    return PromptBudget(text, count, minOf(available, reserve))
                }
                turns = turns.drop(1).dropWhile { it.first != "user" }
            }
        }
    }
}
