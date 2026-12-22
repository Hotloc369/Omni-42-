package com.example.ui.overlay

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModelProvider
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.model.AiProvider
import com.example.device.ApprovalDialog
import com.example.hub.*
import com.example.service.OmniAccessibilityService
import com.example.ui.theme.OmniTheme
import com.example.ui.viewmodel.OmniViewModel
import com.example.adapted.OverlayAutoListen

class PanelModel(app: Application) : OmniViewModel(app, true) {
    var draft by mutableStateOf("")
    var source by mutableStateOf("")
    var auto by mutableStateOf(false)
    var isExternalChat by mutableStateOf(false)
    init { speechManager.onSpeechComplete = { draft = it } }
}

class AssistantOverlayActivity : ComponentActivity() {
    private val vm by lazy { ViewModelProvider(this)[PanelModel::class.java] }
    private fun receive(input: Intent) {
        val hub = Hub(this)
        val shared = input.getStringExtra("shared")
        val tile = input.getBooleanExtra("tile", false)
        if (shared != null) {
            vm.source = shared
            vm.draft = "Кратко объясни этот текст"
        } else if (tile) {
            vm.source = ""
            vm.draft = hub.pinned()?.let { "Сценарий " + it.title }.orEmpty()
        }
        vm.auto = OverlayAutoListen.shouldStartForShow(
            hub.prefs.getBoolean("listen", false) && input.getBooleanExtra("assist", false),
            tile || shared != null, vm.draft.isNotEmpty() || vm.source.isNotEmpty())
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receive(intent)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        vm.deviceCommander.beforeUiAction = { moveTaskToBack(true) }
        if (savedInstanceState == null) receive(intent)
        setContent {
            val cfg by vm.aiConfig.collectAsState()
            OmniTheme(themeMode = cfg.themeMode) {
                ApprovalDialog(vm.deviceCommander.approval)
                Panel(vm, { finish() }) {
                    startActivity(Intent(this, MainActivity::class.java)
                        .putExtra("openConversation", vm.activeChatId.value ?: -1L)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK))
                    finish()
                }
            }
        }
    }
    override fun onDestroy() {
        vm.deviceCommander.beforeUiAction = null
        super.onDestroy()
    }
    override fun onStop() {
        vm.speechManager.stopListening()
        super.onStop()
    }
}

@Composable
private fun Panel(vm: PanelModel, close: () -> Unit, expand: () -> Unit) {
    val ctx = LocalContext.current
    val cfg by vm.aiConfig.collectAsState()
    val busy by vm.isGenerating.collectAsState()
    val messages by vm.messages.collectAsState()
    val partial by vm.streamingAssistantText.collectAsState()
    val listening by vm.speechManager.isListening.collectAsState()
    val error by vm.speechManager.speechError.collectAsState()
    val spoken by vm.speechManager.recognizedText.collectAsState()
    val phase by vm.agentStatusLabel.collectAsState()
    val progress by RunGuard.progress.collectAsState()
    val routines = remember { Hub(ctx).list() }
    val local by vm.localModels.collectAsState()
    var menu by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) vm.speechManager.startListening()
    }
    fun listen() {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            vm.speechManager.startListening() else mic.launch(Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(vm.auto) {
        if (vm.auto) { vm.auto = false; if (!busy) listen() }
    }
    LaunchedEffect(vm) {
        vm.toastEvent.collect { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
    }
    LaunchedEffect(messages.size, partial.isNotEmpty()) {
        if (messages.isNotEmpty()) list.scrollToItem(messages.lastIndex + if (partial.isNotEmpty()) 1 else 0)
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .28f)).imePadding()) {
        Box(Modifier.matchParentSize().clickable { if (!busy) close() })
        Surface(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .fillMaxHeight(.85f), shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable(enabled = !busy) { menu = true }) {
                        Text("Omni  ▾", style = MaterialTheme.typography.titleLarge)
                        Text(if (cfg.provider == AiProvider.LOCAL_ON_DEVICE) "На устройстве · " + cfg.model
                            else cfg.provider.displayName + " · " + cfg.model,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (cfg.hasAccount) DropdownMenuItem(text = { Text("OpenRouter · free") },
                            onClick = { menu = false; vm.activateAccount() })
                        local.forEach { model ->
                            DropdownMenuItem(text = { Text(model.name) }, onClick = {
                                menu = false
                                vm.loadLocalModelInMemory(model)
                            })
                        }
                        DropdownMenuItem(text = { Text("Подключить ИИ") }, onClick = {
                            menu = false
                            ctx.startActivity(Intent(ctx, MainActivity::class.java)
                                .putExtra("connections", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                            close()
                        })
                    }
                    IconButton(enabled = !busy, onClick = {
                        vm.source = ""; vm.draft = ""; vm.isExternalChat = false; vm.createNewChat()
                    }) { Icon(Icons.Default.Add, "Новый чат") }
                    IconButton(onClick = expand, enabled = !busy) { Icon(Icons.Default.OpenInFull, "Открыть в Omni") }
                    IconButton(onClick = { if (busy) vm.stopGeneration(); close() }) { Icon(Icons.Default.Close, "Закрыть") }
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (messages.isEmpty() && vm.source.isBlank()) item {
                        Text("Чем помочь?", style = MaterialTheme.typography.headlineSmall)
                        Text("Задайте вопрос или выберите сценарий. Голосовой ввод можно исправить перед отправкой.")
                    }
                    items(messages, key = { it.id }) { m ->
                        Surface(shape = RoundedCornerShape(14.dp), color = if (m.role == "user")
                            MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface) {
                            SelectionContainer { Text(m.content, Modifier.padding(10.dp)) }
                        }
                    }
                    if (partial.isNotBlank()) item { Text(partial) }
                }
                if (vm.source.isNotBlank()) {
                    OutlinedTextField(value = vm.source, onValueChange = { vm.source = it.take(6000) },
                        label = { Text("Вложение · только чтение") }, modifier = Modifier.fillMaxWidth(),
                        maxLines = 3, trailingIcon = {
                            IconButton(onClick = { vm.source = "" }) { Icon(Icons.Default.Close, "Убрать вложение") }
                        })
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!busy && vm.draft.isNotBlank()) item { com.example.hub.TransferDraft(vm.draft) }
                    item {
                        AssistChip(enabled = !busy, onClick = {
                            val access = OmniAccessibilityService.getInstance()
                            if (access == null) {
                                Toast.makeText(ctx, "Для чтения текста включите спецвозможности Omni", Toast.LENGTH_LONG).show()
                                vm.openAccessibilitySettings()
                            } else {
                                val preview = access.previewBehind()
                                if (preview.isBlank()) Toast.makeText(ctx, "Нет доступного текста. Используйте «Поделиться».", Toast.LENGTH_LONG).show()
                                else { vm.source = preview; vm.draft = "Объясни, что на экране" }
                            }
                        }, label = { Text("Текст экрана") })
                    }
                    if (vm.source.isNotBlank()) {
                        items(listOf("Переведи на русский", "Выдели главное", "Объясни простыми словами")) { label ->
                            AssistChip(onClick = { vm.draft = label }, label = { Text(label) })
                        }
                    } else if (!vm.isExternalChat) {
                        items(routines) { r -> AssistChip(onClick = { vm.draft = "Сценарий " + r.title }, label = { Text(r.title) }) }
                    }
                }
                if (vm.source.isNotBlank() || vm.isExternalChat) Text(
                    "Действия выключены для анализа. " + if (cfg.provider == AiProvider.LOCAL_ON_DEVICE)
                        "Обработка на телефоне." else "Отправка провайдеру по кнопке.",
                    style = MaterialTheme.typography.bodySmall)
                if (busy) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(progress.ifBlank { phase.ifBlank { "Обработка…" } }, Modifier.weight(1f))
                    TextButton(onClick = { vm.stopGeneration(); vm.stopSpeaking() }) { Text("Стоп") }
                }
                if (listening || error != null) Text(if (listening) spoken.ifBlank { "Слушаю…" } else error.orEmpty())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (cfg.hasAccount) DropdownMenuItem(text = { Text("OpenRouter · free") },
                            onClick = { menu = false; vm.activateAccount() })
                        local.forEach { model ->
                            DropdownMenuItem(text = { Text(model.name) }, onClick = {
                                menu = false
                                vm.loadLocalModelInMemory(model)
                            })
                        }
                        DropdownMenuItem(text = { Text("Подключить ИИ") }, onClick = {
                            menu = false
                            ctx.startActivity(Intent(ctx, MainActivity::class.java)
                                .putExtra("connections", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                            close()
                        })
                    }
                    IconButton(enabled = !busy, onClick = {
                        vm.stopSpeaking()
                        if (listening) vm.speechManager.stopListening() else listen()
                    }) { Icon(if (listening) Icons.Default.Stop else Icons.Default.Mic, "Голосовой ввод") }
                    OutlinedTextField(vm.draft, { vm.draft = it }, modifier = Modifier.weight(1f),
                        maxLines = 3, placeholder = { Text("Спросить Omni") }, shape = RoundedCornerShape(18.dp))
                    IconButton(enabled = vm.draft.isNotBlank() && !busy && !listening, onClick = {
                        if (vm.source.isNotBlank()) vm.isExternalChat = true
                        vm.sendUserMessage(vm.draft, external = vm.source, noActions = vm.isExternalChat)
                        vm.draft = ""; vm.source = ""
                    }) { Icon(Icons.Default.Send, "Отправить") }
                }
            }
        }
    }
}
