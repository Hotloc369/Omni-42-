package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.localai.SandboxFileItem
import com.example.ui.viewmodel.OmniViewModel
import kotlinx.coroutines.launch

@Composable
fun SandboxScreen(
    viewModel: OmniViewModel,
    onBack: () -> Unit,
    onSendToChat: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sandboxFiles by viewModel.sandboxFiles.collectAsState()
    val lastOutput by viewModel.sandboxLastOutput.collectAsState()
    val isRunning by viewModel.sandboxIsRunning.collectAsState()

    val sandboxPath = remember { viewModel.getSandboxPath() }
    val scope = rememberCoroutineScope()

    var isJsMode by remember { mutableStateOf(false) }
    var commandInput by remember { mutableStateOf("ls -la") }

    var showNewFileDialog by remember { mutableStateOf(false) }
    var editingFileName by remember { mutableStateOf<String?>(null) }
    var fileNameDraft by remember { mutableStateOf("") }
    var fileContentDraft by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        viewModel.refreshSandboxFiles()
    }

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .testTag("sandbox_top_bar"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("sandbox_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Назад",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Песочница ИИ",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Диагностика, JavaScript и файлы",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { viewModel.refreshSandboxFiles() },
                    modifier = Modifier.testTag("sandbox_refresh_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Обновить файлы песочницы",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Workspace Info Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Рабочая директория (${sandboxFiles.size} файл.)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = sandboxPath,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    fileNameDraft = "script.js"
                                    fileContentDraft = "const sum = [1,2,3,4].reduce((a,b)=>a+b,0);\nconsole.log('Sum =', sum);\nsum;"
                                    editingFileName = null
                                    showNewFileDialog = true
                                },
                                modifier = Modifier.testTag("sandbox_new_file_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Создать файл")
                            }
                            if (sandboxFiles.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { viewModel.clearSandboxFiles() },
                                    modifier = Modifier.testTag("sandbox_clear_btn")
                                ) {
                                    Text("Очистить")
                                }
                            }
                        }
                    }
                }
            }

            // 2. Shell / JS Runner Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isJsMode) Icons.Default.Code else Icons.Default.Terminal,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Исполнитель кода (Sandbox)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !isJsMode,
                                onClick = {
                                    isJsMode = false
                                    if (commandInput.contains("console.log")) {
                                        commandInput = "ls -la"
                                    }
                                },
                                label = { Text("Команды") },
                                leadingIcon = {
                                    Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("sandbox_mode_sh")
                            )
                            FilterChip(
                                selected = isJsMode,
                                onClick = {
                                    isJsMode = true
                                    if (commandInput == "ls -la" || commandInput == "info") {
                                        commandInput = "const nums = [2, 4, 8, 16];\nconsole.log('Итог:', nums.reduce((a, b) => a + b, 0));"
                                    }
                                },
                                label = { Text("JavaScript") },
                                leadingIcon = {
                                    Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("sandbox_mode_js")
                            )
                        }

                        // Quick presets
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    isJsMode = false
                                    commandInput = "ls -la"
                                },
                                label = { Text("ls -la") }
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    isJsMode = false
                                    commandInput = "info"
                                },
                                label = { Text("Система и диск") }
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    isJsMode = true
                                    commandInput = "Math.pow(2, 10) + ' байт в КБ'"
                                },
                                label = { Text("JS расчёт") }
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    isJsMode = true
                                    commandInput = "const data = {app: 'Omni', ok: true};\nconsole.log(JSON.stringify(data));\ndata;"
                                },
                                label = { Text("JS JSON") }
                            )
                        }

                        OutlinedTextField(
                            value = commandInput,
                            onValueChange = { commandInput = it },
                            label = {
                                Text(if (isJsMode) "JavaScript-код" else "ls, ls -la, date или info")
                            },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            minLines = 2,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sandbox_code_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Button(
                                onClick = {
                                    if (isJsMode) viewModel.runSandboxJs(commandInput)
                                    else viewModel.runSandboxShell(commandInput)
                                },
                                enabled = !isRunning && commandInput.isNotBlank(),
                                modifier = Modifier.testTag("sandbox_run_btn")
                            ) {
                                if (isRunning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Выполнить")
                            }
                        }

                        if (lastOutput.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = lastOutput,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = 18.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("sandbox_output_text")
                                )
                            }
                        }
                    }
                }
            }

            // 3. Files in Sandbox
            item {
                Text(
                    text = "Файлы в песочнице",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (sandboxFiles.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Песочница пока пуста. Создайте файл вручную или попросите ИИ написать скрипт, сохранить заметку или обработать данные в песочнице.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(sandboxFiles, key = { it.name }) { fileItem ->
                    SandboxFileRow(
                        item = fileItem,
                        onOpen = {
                            scope.launch {
                                val text = viewModel.readSandboxFileText(fileItem.name)
                                editingFileName = fileItem.name
                                fileNameDraft = fileItem.name
                                fileContentDraft = text
                                showNewFileDialog = true
                            }
                        },
                        onAskAi = {
                            onSendToChat("Прочитай файл песочницы '${fileItem.name}' и проанализируй его содержимое.")
                        },
                        onDelete = {
                            viewModel.deleteSandboxFile(fileItem.name)
                        }
                    )
                }
            }
        }
    }

    if (showNewFileDialog) {
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = {
                Text(
                    text = if (editingFileName == null) "Новый файл в песочнице" else "Редактор: $editingFileName",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = fileNameDraft,
                        onValueChange = { fileNameDraft = it },
                        label = { Text("Имя файла (например note.txt)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = fileContentDraft,
                        onValueChange = { fileContentDraft = it },
                        label = { Text("Содержимое") },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        minLines = 5,
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (fileNameDraft.isNotBlank()) {
                            viewModel.writeSandboxFile(fileNameDraft.trim(), fileContentDraft)
                        }
                        showNewFileDialog = false
                    }
                ) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun SandboxFileRow(
    item: SandboxFileItem,
    onOpen: () -> Unit,
    onAskAi: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Description,
                contentDescription = "Файл",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.sizeBytes} байт • Нажмите для просмотра",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onAskAi) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Отправить файл ИИ",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Удалить файл",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
