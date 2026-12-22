package com.example.hub

internal data class Feature(val app: String, val page: String, val title: String) {
    val id get() = "$app/$page"
    val category: String
        get() = when (app to page) {
            "Omni" to "SETTINGS",
            "Omni" to "LOCAL_MODELS",
            "Orbit" to "AiProviders",
            "Orbit" to "LocalAi",
            "Buddy" to "AddConnection",
            "Buddy" to "OnPhone" -> "ИИ"

            "Omni" to "Voice",
            "Omni" to "Access",
            "Orbit" to "Capabilities",
            "Orbit" to "Apps",
            "Orbit" to "Notifications",
            "Buddy" to "AppPermissions" -> "Устройство"

            "Omni" to "COMMANDS",
            "Orbit" to "Routines",
            "Orbit" to "RoutineTemplates",
            "Orbit" to "CustomCommands",
            "Orbit" to "RoutineTriggers",
            "Orbit" to "RoutineRunHistory",
            "Buddy" to "Schedules",
            "Buddy" to "Routines" -> "Автоматизация"

            "Omni" to "SANDBOX",
            "Buddy" to "Main",
            "Buddy" to "Tools",
            "Buddy" to "Skills",
            "Buddy" to "GitHub",
            "Buddy" to "McpServers",
            "Buddy" to "Rules",
            "Buddy" to "Terminal",
            "Buddy" to "Browser",
            "Buddy" to "Background" -> "Агенты и инструменты"

            "Orbit" to "ThemeStudio" -> "Оформление"

            "Orbit" to "Memory",
            "Orbit" to "OrbitVault",
            "Orbit" to "SmartVault",
            "Orbit" to "Reminders",
            "Orbit" to "SavedPlaces",
            "Buddy" to "Files",
            "Buddy" to "OtherDevices",
            "Buddy" to "Backup",
            "Buddy" to "Storage",
            "Buddy" to "Search" -> "Данные"

            else -> "Чат и настройки"
        }
}

internal val features = listOf(
    Feature("Orbit", "Main", "Главная и первый запуск"),
    Feature("Orbit", "Chat", "Чат с Orbit"),
    Feature("Orbit", "AiProviders", "Провайдеры ИИ и вход ChatGPT"),
    Feature("Orbit", "LocalAi", "Локальные модели Orbit Local"),
    Feature("Orbit", "Settings", "Настройки помощника"),
    Feature("Orbit", "ThemeStudio", "Оформление и темы"),
    Feature("Orbit", "Diagnostics", "Диагностика"),
    Feature("Orbit", "Memory", "Память помощника"),
    Feature("Orbit", "OrbitVault", "Хранилище Orbit Vault"),
    Feature("Orbit", "SmartVault", "Умное хранилище"),
    Feature("Orbit", "Apps", "Приложения"),
    Feature("Orbit", "Notifications", "Уведомления"),
    Feature("Orbit", "Capabilities", "Возможности и разрешения"),
    Feature("Orbit", "Deck", "Панель Deck"),
    Feature("Orbit", "Routines", "Сценарии"),
    Feature("Orbit", "Extensions", "Расширения"),
    Feature("Orbit", "RoutineTemplates", "Шаблоны сценариев"),
    Feature("Orbit", "CustomCommands", "Свои команды"),
    Feature("Orbit", "RoutineTriggers", "Запуск по времени и месту"),
    Feature("Orbit", "RoutineRunHistory", "История запусков"),
    Feature("Orbit", "Reminders", "Напоминания"),
    Feature("Orbit", "SavedPlaces", "Сохранённые места"),
    Feature("Buddy", "Main", "Чаты, команды агентов и браузер"),
    Feature("Buddy", "AddConnection", "Подключения и аккаунты"),
    Feature("Buddy", "AppPermissions", "Доступ к приложениям"),
    Feature("Buddy", "OnPhone", "Локальный ИИ на телефоне"),
    Feature("Buddy", "Tools", "Инструменты"),
    Feature("Buddy", "Skills", "Навыки"),
    Feature("Buddy", "GitHub", "GitHub"),
    Feature("Buddy", "Schedules", "Расписание задач"),
    Feature("Buddy", "Routines", "Сценарии"),
    Feature("Buddy", "Files", "Файлы"),
    Feature("Buddy", "OtherDevices", "Другие устройства"),
    Feature("Buddy", "Background", "Работа в фоне"),
    Feature("Buddy", "Backup", "Резервные копии"),
    Feature("Buddy", "Storage", "Управление памятью"),
    Feature("Buddy", "Search", "Поиск"),
    Feature("Buddy", "McpServers", "Серверы MCP"),
    Feature("Buddy", "Rules", "Правила"),
    Feature("Buddy", "Terminal", "Терминал Linux"),
    Feature("Buddy", "Browser", "Встроенный браузер агента")
)
