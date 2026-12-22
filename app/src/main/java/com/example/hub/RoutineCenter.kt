package com.example.hub

import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.ui.viewmodel.OmniViewModel

@Composable
private fun Choice(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = change)
    }
}

@Composable
fun PanelPreferences(vm: OmniViewModel) {
    val ctx = LocalContext.current
    val hub = remember { Hub(ctx) }
    val cfg by vm.aiConfig.collectAsState()
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    var listen by remember { mutableStateOf(hub.prefs.getBoolean("listen", false)) }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Панель Omni", style = MaterialTheme.typography.titleMedium)
            Choice("Плавающая кнопка", cfg.floatingOverlayEnabled, vm::toggleFloatingOverlay)
            Choice("Управление с подтверждением", cfg.pluginDeviceControl) {
                vm.togglePluginDeviceControl(it)
                if (it && Build.VERSION.SDK_INT >= 33) notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
            Choice("Микрофон при вызове системного помощника", listen) {
                listen = it
                hub.prefs.edit().putBoolean("listen", it).apply()
            }
            Text("Нажатие на шар открывает мини-чат. Во время выполнения цепочки оно останавливает её.",
                style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = {
                runCatching {
                    val role = if (Build.VERSION.SDK_INT >= 29) ctx.getSystemService(android.app.role.RoleManager::class.java) else null
                    if (Build.VERSION.SDK_INT >= 29 && role != null &&
                        role.isRoleAvailable(android.app.role.RoleManager.ROLE_ASSISTANT) &&
                        !role.isRoleHeld(android.app.role.RoleManager.ROLE_ASSISTANT))
                        choose.launch(role.createRequestRoleIntent(android.app.role.RoleManager.ROLE_ASSISTANT))
                    else ctx.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
                }
                    .onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) } }
            }) { Text("Выбрать помощника Android") }
            TextButton(onClick = { ctx.startActivity(Intent(ctx, com.example.ui.overlay.AssistantOverlayActivity::class.java)) }) {
                Text("Открыть мини-чат")
            }
        }
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
fun RoutineCenter(vm: OmniViewModel) {
    val ctx = LocalContext.current
    val hub = remember { Hub(ctx) }
    val cfg by vm.aiConfig.collectAsState()
    val busy by vm.isGenerating.collectAsState()
    var items by remember { mutableStateOf(hub.list()) }
    var pinned by remember { mutableStateOf(hub.pinned()?.id) }
    var editing by remember { mutableStateOf<Routine?>(null) }
    var deleting by remember { mutableStateOf<Routine?>(null) }
    val active by RunGuard.progress.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Сценарии", style = MaterialTheme.typography.headlineSmall)
        Text("Скажите «Сценарий Учёба» или нажмите «Запуск». Закреплённый сценарий доступен через плитку Omni в шторке.",
            style = MaterialTheme.typography.bodySmall)
        Choice("Управление с подтверждением", cfg.pluginDeviceControl, vm::togglePluginDeviceControl)
        if (busy) TextButton(onClick = vm::stopGeneration) { Text("Стоп · " + active.ifBlank { "Остановить" }) }
        items.forEach { r ->
            Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(r.title, style = MaterialTheme.typography.titleMedium)
                    if (r.below != 0) Text("Если заряд ниже " + r.below + "%", style = MaterialTheme.typography.labelMedium)
                    Text(r.commands, style = MaterialTheme.typography.bodyMedium)
                    if (r.below != 0) {
                        Text("Иначе", style = MaterialTheme.typography.labelMedium)
                        Text(r.otherwise, style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { editing = r }) { Text("Изменить") }
                        TextButton(onClick = {
                            pinned = r.id
                            hub.prefs.edit().putString("pinned", r.id).apply()
                            Toast.makeText(ctx, "Сценарий назначен плитке Omni", Toast.LENGTH_SHORT).show()
                        }) { Text(if (pinned == r.id) "В шторке ✓" else "В шторку") }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { deleting = r }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                        Button(enabled = cfg.pluginDeviceControl && !busy, onClick = {
                            vm.sendUserMessage("Сценарий " + r.title)
                        }) { Text("Запуск") }
                    }
                }
            }
        }
        OutlinedButton(onClick = { editing = Routine("", "") }, modifier = Modifier.fillMaxWidth()) {
            Text("Создать сценарий")
        }
    }
    deleting?.let { r ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Удалить «" + r.title + "»?") },
            confirmButton = { TextButton(onClick = {
                items = items.filterNot { it.id == r.id }; hub.save(items); deleting = null
            }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Отмена") } })
    }
    editing?.let { r ->
        var title by remember(r) { mutableStateOf(r.title) }
        var yes by remember(r) { mutableStateOf(r.commands) }
        var no by remember(r) { mutableStateOf(r.otherwise) }
        var threshold by remember(r) { mutableStateOf(r.below) }
        val changed = r.copy(title = title.trim(), commands = yes.trim(), below = threshold, otherwise = no.trim())
        val duplicate = items.any { it.id != r.id && it.title.equals(changed.title, true) }
        AlertDialog(onDismissRequest = { editing = null }, title = { Text("Сценарий") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(title, { title = it.take(40) }, label = { Text("Название") }, singleLine = true)
                    Choice("Условие по заряду", threshold > 0) { threshold = if (it) 25 else 0 }
                    if (threshold > 0) {
                        Text("Заряд ниже $threshold%")
                        Slider(threshold.toFloat(), { threshold = it.toInt() }, valueRange = 1f..100f)
                    }
                    Text("По одной команде на строку, до пяти. Например, «Громкость 30%» и «Таймер на 5 минут».")
                    OutlinedTextField(yes, { yes = it.take(1000) }, label = { Text("Команды") }, minLines = 2)
                    if (threshold > 0) OutlinedTextField(no, { no = it.take(1000) },
                        label = { Text("Иначе") }, minLines = 2)
                    if (duplicate) Text("Название уже занято", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(enabled = changed.valid() && !duplicate, onClick = {
                    items = if (items.any { it.id == r.id }) items.map { if (it.id == r.id) changed else it } else items + changed
                    hub.save(items)
                    editing = null
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Отмена") } })
    }
}
