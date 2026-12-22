package com.example.localai

internal object ModelLinks {
    private val split = Regex("""-\d{5}-of-\d{5}\.gguf$""", RegexOption.IGNORE_CASE)
    fun standalone(name: String) = name.endsWith(".gguf", true) &&
        !name.contains("mmproj", true) && !split.containsMatchIn(name)

    fun normalize(input: String): String {
        val url = input.trim()
        return if (url.startsWith("https://huggingface.co/"))
            url.replaceFirst("/blob/", "/resolve/") else url
    }

    fun repo(input: String): String? {
        val id = input.trim().removePrefix("https://huggingface.co/").substringBefore('?')
            .substringBefore("/tree/").trimEnd('/')
        return id.takeIf { Regex("""[A-Za-z0-9_-][A-Za-z0-9_.-]*/[A-Za-z0-9_-][A-Za-z0-9_.-]*""").matches(it) }
    }

    fun error(code: Int) = when (code) {
        401, 403 -> "Доступ ограничен ($code). Откройте сайт, проверьте условия доступа и импортируйте скачанный GGUF."
        404 -> "Адрес не найден (404). Проверьте название или найдите другую сборку."
        429 -> "Слишком много запросов (429). Повторите позже."
        else -> "Ошибка сервера ($code). Повторите позже."
    }
}
