package com.example.hub

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.Screen
import com.example.localai.LocalLlmManager
import com.example.localai.LocalLlmLoadState
import com.example.ui.viewmodel.OmniViewModel

private fun launch(ctx: Context, intent: Intent): Boolean = try {
    ctx.startActivity(intent)
    true
} catch (_: Exception) {
    Toast.makeText(ctx, "Раздел недоступен на этом устройстве", Toast.LENGTH_LONG).show()
    false
}

private fun openFeature(ctx: Context, app: String, page: String): Boolean {
    if (features.none { it.app == app && it.page == page }) return false
    val pkg = if (app == "Orbit") "com.orbit.assistant" else "app.buddy.assistant"
    return launch(ctx, Intent().setClassName(ctx, "$pkg.${page}Activity"))
}

@Composable
fun MoreAccounts() {
    val ctx = LocalContext.current
    Text("У каждого режима свои аккаунты и история. Для первого запуска откройте его главную страницу.",
        style = MaterialTheme.typography.bodySmall)
    Row {
        TextButton(onClick = { openFeature(ctx,"Orbit","AiProviders") }) { Text("Orbit · ChatGPT") }
        TextButton(onClick = { openFeature(ctx,"Buddy","AddConnection") }) { Text("Buddy · Вход") }
    }
}

@Composable
fun TransferDraft(text: String, closed: () -> Unit = {}) {
    if (text.isBlank()) return
    val ctx = LocalContext.current
    var target by remember { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (mode in listOf("Orbit","Buddy")) {
            AssistChip(onClick = { target = mode }, label = { Text("В $mode") })
        }
    }
    if (target.isNotEmpty()) {
        AlertDialog(onDismissRequest = { target = "" }, title = { Text("Передать текст в $target?") },
            text = { Text(if (text.length > 32000) "Сократите текст до 32 000 символов."
                else "Только этот текст, без вложений и истории. В режиме может быть выбран облачный ИИ.\n\n" +
                    text.take(280) + if (text.length > 280) "…" else "") },
            dismissButton = { TextButton(onClick = { target = "" }) { Text("Отмена") } },
            confirmButton = { Button(enabled = text.length <= 32000, onClick = {
                val activity = if (target == "Orbit") "com.orbit.assistant.ShareToOrbitActivity"
                    else "app.buddy.assistant.ShareActivity"
                target = ""
                if (launch(ctx, Intent(Intent.ACTION_SEND).setClassName(ctx, activity)
                    .setType("text/plain").putExtra(Intent.EXTRA_TEXT, text))) closed()
            }) { Text("Передать") } })
    }
}

internal val catalog = listOf(
    Feature("Omni","SETTINGS","Подключение ИИ и настройки"),
    Feature("Omni","LOCAL_MODELS","Каталог и загрузка GGUF"),
    Feature("Omni","COMMANDS","Мои команды и сценарии"),
    Feature("Omni","SANDBOX","Песочница"),
    Feature("Omni","Voice","Выбор помощника Android"),
    Feature("Omni","Access","Специальные возможности")
) + features

@Composable
fun Center(modifier: Modifier, vm: OmniViewModel, navigate: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val store = remember(ctx) { ctx.getSharedPreferences("omni_center", Context.MODE_PRIVATE) }
    var stars by remember { mutableStateOf(store.getStringSet("stars", emptySet()).orEmpty().toSet()) }
    var recent by remember { mutableStateOf(store.getString("recent","").orEmpty().split('|')) }
    var category by rememberSaveable { mutableStateOf("Все") }
    var query by rememberSaveable { mutableStateOf("") }
    val visible = catalog.filter {
        (category == "Все" || it.category == category || (category == "Избранное" && it.id in stars)) &&
            (it.title + " " + it.id).contains(query.trim(), ignoreCase = true)
    }.sortedBy { if (it.id in stars) -1 else recent.indexOf(it.id).let { i -> if (i < 0) 10 else i } }
    val state by LocalLlmManager.loadState.collectAsState()
    val generating by LocalLlmManager.isGenerating.collectAsState()
    val ready = state as? LocalLlmLoadState.Ready
    val colors = MaterialTheme.colorScheme
    val scroll = rememberLazyListState()
    LaunchedEffect(query,category) { scroll.scrollToItem(0) }
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Центр Omni", style = MaterialTheme.typography.headlineSmall)
                Text("ИИ, управление телефоном, агенты и автоматизация",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            TextButton(onClick = { navigate(Screen.CHAT) }) { Text("К чату") }
        }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) }, shape = MaterialTheme.shapes.large,
            placeholder = { Text("Поиск функций Omni…") },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                Icon(Icons.Default.Close, "Очистить")
            } })
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("Все","ИИ","Устройство","Автоматизация","Агенты и инструменты","Данные","Оформление","Чат и настройки","Избранное")) { tab ->
                FilterChip(selected = category == tab, onClick = { category = tab }, label = { Text(tab) })
            }
        }
        LazyColumn(state = scroll, verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 32.dp)) {
            if (ready != null && query.isEmpty()) item(key = "memory") {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text("В памяти Omni · " + ready.model.name, style = MaterialTheme.typography.titleSmall)
                        Text(ready.lowRamWarning ?: "Перед запуском другой модели освободите память.",
                            style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { vm.unloadLocalModel() }, enabled = !generating) {
                            Text(if (generating) "Идёт генерация…" else "Выгрузить из памяти")
                        }
                    }
                }
            }
            if (visible.isEmpty()) item { Text(if (category == "Избранное") "Нажмите звезду рядом с нужным разделом." else "Совпадений нет") }
            items(visible,key = { it.id }) { f ->
                val pinned = f.id in stars
                val tint = colors.primary
                Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLow) {
                    Row(Modifier.fillMaxWidth().clickable {
                        val ok = when {
                            f.app != "Omni" -> openFeature(ctx,f.app,f.page)
                            f.page == "Voice" -> launch(ctx, Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
                            f.page == "Access" -> launch(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            else -> { navigate(Screen.valueOf(f.page)); true }
                        }
                        if (ok) {
                            recent = (listOf(f.id) + recent.filter { it.isNotEmpty() && it != f.id }).take(5)
                            store.edit().putString("recent",recent.joinToString("|")).apply()
                        }
                    }.padding(start = 16.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(f.category + if (f.id in recent) "  ·  Недавно" else "", color = tint, style = MaterialTheme.typography.labelMedium)
                            Text(f.title, style = MaterialTheme.typography.titleMedium)
                        }
                        IconButton(onClick = {
                            stars = if (pinned) stars - f.id else stars + f.id
                            store.edit().putStringSet("stars",stars).apply()
                        }) {
                            Icon(if (pinned) Icons.Default.Star else Icons.Default.StarBorder,
                                if (pinned) "Открепить" else "В избранное", tint = if (pinned) tint else colors.outline)
                        }
                    }
                }
            }
        }
    }
}
