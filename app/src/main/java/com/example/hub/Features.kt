package com.example.hub

internal data class Feature(val app: String, val page: String, val title: String) {
    val id get() = "$app/$page"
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
    Feature("Buddy", "Terminal", "Терминал Linux")
)
