package com.example.ui.screens

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.local.MessageEntity
import com.example.data.model.ActionStatus
import com.example.data.model.ActionType
import com.example.data.model.AiCompany
import com.example.data.model.AiProvider
import com.example.data.model.DeviceAction
import com.example.data.model.DeviceActionSerializer
import com.example.data.model.buildCompanyCatalogEntries
import com.example.ui.components.ActionExecutionCard
import com.example.ui.components.LivingSphere
import com.example.ui.theme.OmniSuccessGreen
import com.example.ui.viewmodel.OmniViewModel
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: OmniViewModel,
    onOpenDrawer: () -> Unit,
    onOpenVoiceAssistant: () -> Unit,
    onOpenLocalModels: () -> Unit = {},
    onOpenSandbox: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()

    val messages by viewModel.messages.collectAsState()
    val aiConfig by viewModel.aiConfig.collectAsState()
    val isGenerating by viewModel.isGenerating.collectAsState()
    val streamingAssistantText by viewModel.streamingAssistantText.collectAsState()
    val localModels by viewModel.localModels.collectAsState()
    val localLlmLoadState by viewModel.localLlmLoadState.collectAsState()
    val isListening by viewModel.speechManager.isListening.collectAsState()
    val recognizedSpeech by viewModel.speechManager.recognizedText.collectAsState()
    val audioRms by viewModel.speechManager.audioRms.collectAsState()
    val fetchedModels by viewModel.fetchedModels.collectAsState()
    val isFetchingModels by viewModel.isFetchingModels.collectAsState()
    val fetchModelsError by viewModel.fetchModelsError.collectAsState()
    val isScreenSharing by viewModel.isScreenSharing.collectAsState()
    val isAccessibilityEnabled by viewModel.isAccessibilityEnabled.collectAsState()
    val contextStatusLabel by viewModel.contextStatusLabel.collectAsState()
    val agentStatusLabel by viewModel.agentStatusLabel.collectAsState()

    var inputText by remember { mutableStateOf("") }
    var showModelDropdown by remember { mutableStateOf(false) }
    var showAllModelsSheet by remember { mutableStateOf(false) }
    var showCustomModelDialog by remember { mutableStateOf(false) }
    var customModelInput by remember { mutableStateOf("") }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showPluginsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(fetchModelsError) {
        if (!fetchModelsError.isNullOrBlank()) {
            Toast.makeText(context, fetchModelsError, Toast.LENGTH_SHORT).show()
        }
    }

    // Attached media state
    var pendingAttachmentUri by remember { mutableStateOf("") }
    var pendingAttachmentType by remember { mutableStateOf("") } // "image" or "document"
    var pendingAttachmentName by remember { mutableStateOf("") }

    // Zero-permission Photo Picker launcher
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingAttachmentUri = uri.toString()
            pendingAttachmentType = "image"
            pendingAttachmentName = "Фото из галереи"
        }
    }

    // Camera launcher with safe try-catch
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        try {
            if (bitmap != null) {
                val savedUri = saveBitmapToCache(context, bitmap)
                if (savedUri.isNotBlank()) {
                    pendingAttachmentUri = savedUri
                    pendingAttachmentType = "image"
                    pendingAttachmentName = "Снимок камеры"
                } else {
                    Toast.makeText(context, "Не удалось сохранить снимок", Toast.LENGTH_SHORT).show()
                }
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Ошибка обработки снимка камеры: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            try {
                cameraLauncher.launch(null)
            } catch (e: Exception) {
                Toast.makeText(context, "Не удалось открыть камеру: ${e.localizedMessage ?: "ошибка запуска"}", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "Предоставьте доступ к камере в настройках", Toast.LENGTH_SHORT).show()
        }
    }

    // Document / File picker launcher
    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingAttachmentUri = uri.toString()
            pendingAttachmentType = "document"
            pendingAttachmentName = uri.lastPathSegment?.substringAfterLast('/') ?: "Документ"
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.speechManager.startListening()
        } else {
            Toast.makeText(context, "Требуется разрешение на запись звука", Toast.LENGTH_SHORT).show()
        }
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.startScreenSharing(result.resultCode, result.data!!)
            Toast.makeText(context, "Трансляция экрана запущена! ИИ видит ваш экран.", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Трансляция экрана отменена", Toast.LENGTH_SHORT).show()
        }
    }

    fun requestScreenSharing() {
        if (!aiConfig.shareScreen || !aiConfig.pluginVision) {
            showPluginsDialog = true
            Toast.makeText(context, "Включите передачу экрана и Vision в плагинах", Toast.LENGTH_LONG).show()
            return
        }
        try {
            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            screenCaptureLauncher.launch(mgr.createScreenCaptureIntent())
        } catch (e: Exception) {
            Toast.makeText(context, "Не удалось запустить трансляцию: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    // Update input if speech is recognized
    LaunchedEffect(recognizedSpeech) {
        if (recognizedSpeech.isNotBlank() && isListening) {
            inputText = recognizedSpeech
        }
    }

    // Scroll to bottom when new messages arrive
    LaunchedEffect(messages.size, isGenerating) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Scaffold(
        topBar = {
            // Top Bar: Hamburger Menu | "Omni <model> ⌵" | New Chat Pencil
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("chat_top_bar"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier.testTag("chat_menu_button")
                ) {
                    Box(
                        modifier = Modifier.size(24.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(18.dp)
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(MaterialTheme.colorScheme.onSurface)
                            )
                            Box(
                                modifier = Modifier
                                    .width(13.dp)
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(MaterialTheme.colorScheme.onSurface)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Model Switcher dropdown
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { showModelDropdown = true }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("model_selector_dropdown"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Omni",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = aiConfig.model,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp
                            ),
                            maxLines = 1,
                            modifier = Modifier.widthIn(max = 170.dp)
                        )
                        if (localLlmLoadState is com.example.localai.LocalLlmLoadState.Ready &&
                            aiConfig.provider == com.example.data.model.AiProvider.LOCAL_ON_DEVICE
                        ) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(OmniSuccessGreen.copy(alpha = 0.16f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "RAM",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                    color = OmniSuccessGreen
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Выбрать модель",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showModelDropdown,
                        onDismissRequest = { showModelDropdown = false }
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Все провайдеры и модели...",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Public,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showModelDropdown = false
                                showAllModelsSheet = true
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        val models = (aiConfig.provider.popularModels + fetchedModels)
                            .distinct()
                            .take(12)
                            .ifEmpty {
                                listOf(
                                    "gpt-6.2-sol",
                                    "gemini-3.8-flash",
                                    "grok-4.7",
                                    "claude-sonnet-5-5",
                                    "deepseek-flash"
                                )
                            }
                        models.forEach { modelName ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = modelName,
                                        fontWeight = if (modelName == aiConfig.model) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                trailingIcon = if (modelName == aiConfig.model) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Выбрано",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    viewModel.setModel(modelName)
                                    showModelDropdown = false
                                }
                            )
                        }
                        if (localModels.isNotEmpty()) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            localModels.forEach { localModel ->
                                val isActiveLocal = aiConfig.provider == com.example.data.model.AiProvider.LOCAL_ON_DEVICE &&
                                    aiConfig.activeLocalModelId == localModel.id
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Локальная: ${localModel.name}",
                                            fontWeight = if (isActiveLocal) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Memory,
                                            contentDescription = null,
                                            tint = if (isActiveLocal) OmniSuccessGreen else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        viewModel.loadLocalModelInMemory(localModel, activateProvider = true)
                                        showModelDropdown = false
                                    }
                                )
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            text = { Text("Локальные ИИ (GGUF)...") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Memory,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showModelDropdown = false
                                onOpenLocalModels()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(if (isFetchingModels) "Загрузка моделей..." else "Обновить модели по API")
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            enabled = !isFetchingModels && aiConfig.provider != com.example.data.model.AiProvider.LOCAL_ON_DEVICE,
                            onClick = {
                                viewModel.fetchAvailableModels(
                                    aiConfig.provider,
                                    aiConfig.apiKey,
                                    aiConfig.customBaseUrl
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Ввести модель вручную...") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                customModelInput = aiConfig.model
                                showModelDropdown = false
                                showCustomModelDialog = true
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Screen sharing toggle button
                IconButton(
                    onClick = {
                        if (isScreenSharing) {
                            viewModel.stopScreenSharing()
                            Toast.makeText(context, "Трансляция экрана остановлена", Toast.LENGTH_SHORT).show()
                        } else {
                            requestScreenSharing()
                        }
                    },
                    modifier = Modifier.testTag("chat_screen_share_btn")
                ) {
                    Icon(
                        imageVector = if (isScreenSharing) Icons.Default.StopScreenShare else Icons.Default.ScreenShare,
                        contentDescription = if (isScreenSharing) "Остановить трансляцию экрана" else "Транслировать экран ИИ",
                        tint = if (isScreenSharing) OmniSuccessGreen else MaterialTheme.colorScheme.onSurface
                    )
                }

                // New Chat pencil button
                IconButton(
                    onClick = { viewModel.createNewChat() },
                    modifier = Modifier.testTag("chat_new_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Новый диалог",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        bottomBar = {
            // Bottom Bar: Attachment preview (if any) + Input bar + Voice living sphere
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .imePadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("chat_input_container")
            ) {
                // Pending Attachment Preview Banner
                AnimatedVisibility(
                    visible = pendingAttachmentUri.isNotBlank(),
                    enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (pendingAttachmentType == "image") {
                            AsyncImage(
                                model = pendingAttachmentUri,
                                contentDescription = "Прикрепленное фото",
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Description,
                                    contentDescription = "Файл",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pendingAttachmentName,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (pendingAttachmentType == "image") "Изображение для анализа ИИ" else "Документ для анализа ИИ",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = {
                                pendingAttachmentUri = ""
                                pendingAttachmentType = ""
                                pendingAttachmentName = ""
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Удалить вложение",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Input Bar with [+] [TextField] [Send/Mic] [Living Sphere Orb]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(32.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // [+] Attach Button (ChatGPT style: Camera, Photos, Files, Screen Share, Plugins)
                    IconButton(
                        onClick = { showAttachSheet = true },
                        modifier = Modifier.testTag("chat_attach_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Добавить вложение или плагины",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Text Field
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                text = if (pendingAttachmentUri.isNotBlank()) "Задайте вопрос к файлу..." else "Спросите или дайте команду",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_text_input")
                    )

                    // If text or attachment is present -> Send button; else -> Voice Mic button
                    val hasContentToSend = inputText.isNotBlank() || pendingAttachmentUri.isNotBlank()
                    if (hasContentToSend) {
                        IconButton(
                            onClick = {
                                val text = inputText
                                val attachUri = pendingAttachmentUri
                                val attachType = pendingAttachmentType

                                inputText = ""
                                pendingAttachmentUri = ""
                                pendingAttachmentType = ""
                                pendingAttachmentName = ""

                                viewModel.sendUserMessage(text, attachUri, attachType)
                            },
                            modifier = Modifier.testTag("chat_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Отправить",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        // Mic Icon Button
                        IconButton(
                            onClick = {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                    if (isListening) {
                                        viewModel.speechManager.stopListening()
                                    } else {
                                        viewModel.speechManager.startListening()
                                    }
                                } else {
                                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.testTag("chat_mic_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Голосовой ввод",
                                tint = if (isListening) OmniSuccessGreen else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(2.dp))

                    // Living Sphere compact voice orb button (Tapping opens voice assistant overlay)
                    LivingSphere(
                        isListening = isListening,
                        audioRms = audioRms,
                        size = 40.dp,
                        onClick = onOpenVoiceAssistant
                    )
                }
            }
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 8.dp,
                start = 16.dp,
                end = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (isScreenSharing || contextStatusLabel.isNotBlank()) {
                item(key = "live_status_strip") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isScreenSharing) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(OmniSuccessGreen.copy(alpha = 0.15f))
                                        .clickable { viewModel.stopScreenSharing() }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ScreenShare,
                                        contentDescription = null,
                                        tint = OmniSuccessGreen,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Экран виден ИИ • Нажмите чтобы остановить",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = OmniSuccessGreen
                                    )
                                }
                            }
                        }
                        if (contextStatusLabel.isNotBlank()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = contextStatusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { message ->
                MessageBubble(
                    message = message,
                    onSpeak = { text -> viewModel.speakText(text) },
                    onCopy = { text ->
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("Omni Response", text)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
                    },
                    onRetry = {
                        viewModel.sendUserMessage(message.content, message.attachmentUri, message.attachmentType)
                    }
                )
            }

            if (isGenerating) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (streamingAssistantText.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = streamingAssistantText,
                                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 22.sp),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = when {
                                    agentStatusLabel.isNotBlank() -> agentStatusLabel
                                    aiConfig.provider == com.example.data.model.AiProvider.LOCAL_ON_DEVICE ->
                                        "Локальный ИИ отвечает..."
                                    else -> "Omni думает..."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { viewModel.stopGeneration() },
                                modifier = Modifier.testTag("chat_stop_generation_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Stop,
                                    contentDescription = "Остановить генерацию",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // ChatGPT-Style Action Bottom Sheet for (+) Button
    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            sheetState = rememberModalBottomSheetState()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Добавить в чат",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(16.dp))

                com.example.hub.TransferDraft(inputText) { showAttachSheet = false }
                // Option 1: 📷 Камера (Сделать снимок)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            showAttachSheet = false
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                try {
                                    cameraLauncher.launch(null)
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Не удалось открыть камеру: ${e.localizedMessage ?: "ошибка запуска"}", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = "Камера",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = "Камера",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Сделать снимок и проанализировать через ИИ",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Option 2: 🖼 Фото и медиа (Галерея)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            showAttachSheet = false
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = "Галерея",
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = "Добавить фото",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Выбрать изображение из памяти устройства",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Option 3: 📄 Загрузить документ / файл
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            showAttachSheet = false
                            documentPickerLauncher.launch("*/*")
                        }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = "Файл",
                            tint = Color(0xFFA855F7),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = "Загрузить файл",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "PDF, текстовые документы, код",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Option 4: 🧩 Плагины и инструменты ИИ
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            showAttachSheet = false
                            showPluginsDialog = true
                        }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Extension,
                            contentDescription = "Плагины",
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Плагины ИИ",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF10B981).copy(alpha = 0.18f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "ChatGPT style",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                    color = Color(0xFF10B981)
                                )
                            }
                        }
                        Text(
                            text = "Управление устройством, поиск в сети, зрение",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Option 5: Live Screen Sharing (MediaProjection)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            showAttachSheet = false
                            if (isScreenSharing) {
                                viewModel.stopScreenSharing()
                            } else {
                                requestScreenSharing()
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isScreenSharing) Icons.Default.StopScreenShare else Icons.Default.ScreenShare,
                            contentDescription = "Трансляция экрана",
                            tint = if (isScreenSharing) OmniSuccessGreen else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = if (isScreenSharing) "Остановить трансляцию экрана" else "Трансляция экрана (ИИ видит экран)",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isScreenSharing) OmniSuccessGreen else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Позволяет ИИ видеть происходящее на экране в реальном времени",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Option 6: Accessibility Phone & App UI Control
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            showAttachSheet = false
                            viewModel.openAccessibilitySettings()
                        }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.TouchApp,
                            contentDescription = "Управление приложениями",
                            tint = if (isAccessibilityEnabled) OmniSuccessGreen else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = if (isAccessibilityEnabled) "Управление экраном и ввод текста: Вкл" else "Включить управление приложениями и ввод текста",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isAccessibilityEnabled) OmniSuccessGreen else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Нажатия кнопок, прокрутка и набор текста внутри любых приложений",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Option 7: Isolated AI Sandbox
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            showAttachSheet = false
                            onOpenSandbox()
                        }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Terminal,
                            contentDescription = "Песочница ИИ",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = "Песочница ИИ (файлы и код)",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Команды, JavaScript и файлов устройства",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }

    // ChatGPT-Style Plugins Configuration Bottom Sheet
    if (showPluginsDialog) {
        ModalBottomSheet(
            onDismissRequest = { showPluginsDialog = false },
            sheetState = rememberModalBottomSheetState()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Extension,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Плагины и Инструменты Omni",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Включайте и отключайте возможности искусственного интеллекта по аналогии с плагинами ChatGPT:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))

                // Plugin 1: Управление устройством
                PluginItemRow(
                    title = "Управление устройством (Device Actions)",
                    description = "Фонарик, запуск YouTube, будильники, таймеры, регулятор громкости",
                    checked = aiConfig.pluginDeviceControl,
                    onCheckedChange = { viewModel.togglePluginDeviceControl(it) }
                )

                PluginItemRow(
                    title = "Передавать экран модели",
                    description = "Текст из спецвозможностей и при трансляции с Vision — снимки экрана. В облачном режиме данные уходят провайдеру.",
                    checked = aiConfig.shareScreen,
                    onCheckedChange = { viewModel.toggleScreenContext(it) }
                )
                PluginItemRow(
                    title = "Память между чатами",
                    description = "Добавлять подходящие фрагменты других чатов и файлов к запросам, включая облачные.",
                    checked = aiConfig.shareMemory,
                    onCheckedChange = { viewModel.toggleMemoryContext(it) }
                )
                // Plugin 2: Поиск в интернете
                PluginItemRow(
                    title = "Поиск в Интернете (Web Search)",
                    description = "Предоставление актуальной информации и поиск в Google",
                    checked = aiConfig.pluginWebSearch,
                    onCheckedChange = { viewModel.togglePluginWebSearch(it) }
                )

                // Plugin 3: Анализ документов и файлов
                PluginItemRow(
                    title = "Анализ файлов и кода",
                    description = "Обработка загруженных файлов, разбор кода, документов и таблиц",
                    checked = aiConfig.pluginFileAnalysis,
                    onCheckedChange = { viewModel.togglePluginFileAnalysis(it) }
                )

                // Plugin 4: Компьютерное зрение
                PluginItemRow(
                    title = "Компьютерное зрение (Vision AI)",
                    description = "Распознавание объектов на фото с камеры или галереи",
                    checked = aiConfig.pluginVision,
                    onCheckedChange = { viewModel.togglePluginVision(it) }
                )

                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }

    if (showAllModelsSheet) {
        var groupByCompany by remember { mutableStateOf(true) }
        var sheetCompany by remember { mutableStateOf(AiCompany.ALL) }
        var sheetProvider by remember(aiConfig.provider) { mutableStateOf<AiProvider?>(null) }
        var searchQuery by remember { mutableStateOf("") }

        ModalBottomSheet(
            onDismissRequest = { showAllModelsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (groupByCompany) "ИИ по компаниям" else "ИИ по провайдерам (${AiProvider.values().size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            val target = sheetProvider ?: aiConfig.provider
                            val providerToFetch = if (target == AiProvider.LOCAL_ON_DEVICE) AiProvider.OPEN_ROUTER else target
                            sheetProvider = providerToFetch
                            viewModel.fetchAvailableModels(
                                providerToFetch,
                                if (providerToFetch == aiConfig.provider) aiConfig.apiKey else "",
                                if (providerToFetch == aiConfig.provider) aiConfig.customBaseUrl else providerToFetch.defaultBaseUrl
                            )
                        },
                        enabled = !isFetchingModels
                    ) {
                        Text(if (isFetchingModels) "Загрузка..." else "Загрузить из API", fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = groupByCompany,
                        onClick = { groupByCompany = true },
                        label = { Text("По компаниям", fontSize = 12.sp) }
                    )
                    FilterChip(
                        selected = !groupByCompany,
                        onClick = { groupByCompany = false },
                        label = { Text("По провайдерам", fontSize = 12.sp) }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Поиск (OpenAI, Gemini, Claude, Grok, Qwen, DeepSeek...)") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                if (groupByCompany) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AiCompany.values().toList()) { company ->
                            FilterChip(
                                selected = sheetCompany == company,
                                onClick = { sheetCompany = company },
                                label = { Text(company.shortLabel, fontSize = 12.sp) }
                            )
                        }
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = sheetProvider == null,
                                onClick = { sheetProvider = null },
                                label = { Text("Все", fontSize = 12.sp) }
                            )
                        }
                        items(AiProvider.values().toList()) { prov ->
                            FilterChip(
                                selected = sheetProvider == prov,
                                onClick = { sheetProvider = prov },
                                label = { Text(prov.displayName.substringBefore(" ("), fontSize = 12.sp) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val q = searchQuery.trim().lowercase()
                val companyCatalog = remember(groupByCompany, sheetCompany, sheetProvider, q, fetchedModels, localModels, aiConfig.provider) {
                    if (groupByCompany) {
                        buildCompanyCatalogEntries(
                            fetchedModels = fetchedModels,
                            currentProvider = aiConfig.provider,
                            localModelNames = localModels.map { it.name }
                        ).filter { entry ->
                            val matchCompany = sheetCompany == AiCompany.ALL || entry.company == sheetCompany
                            val matchQuery = q.isBlank() ||
                                entry.modelId.lowercase().contains(q) ||
                                entry.company.displayName.lowercase().contains(q) ||
                                entry.provider.displayName.lowercase().contains(q)
                            matchCompany && matchQuery
                        }
                    } else {
                        val list = mutableListOf<com.example.data.model.CompanyCatalogModel>()
                        val providers = if (sheetProvider == null) AiProvider.values().toList() else listOf(sheetProvider!!)
                        providers.forEach { prov ->
                            if (prov == AiProvider.LOCAL_ON_DEVICE) {
                                localModels.forEach { lm ->
                                    list.add(
                                        com.example.data.model.CompanyCatalogModel(
                                            company = com.example.data.model.inferAiCompany(lm.name, prov),
                                            provider = prov,
                                            modelId = lm.name,
                                            isLocal = true
                                        )
                                    )
                                }
                            } else {
                                val live = if (prov == sheetProvider || prov == aiConfig.provider) fetchedModels else emptyList()
                                (prov.popularModels + live).distinct().forEach { m ->
                                    list.add(
                                        com.example.data.model.CompanyCatalogModel(
                                            company = com.example.data.model.inferAiCompany(m, prov),
                                            provider = prov,
                                            modelId = m,
                                            isLocal = false
                                        )
                                    )
                                }
                            }
                        }
                        if (q.isBlank()) list else list.filter {
                            it.modelId.lowercase().contains(q) ||
                                it.provider.displayName.lowercase().contains(q) ||
                                it.company.displayName.lowercase().contains(q)
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(330.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if ((groupByCompany && (sheetCompany == AiCompany.ALL || sheetCompany == AiCompany.CUSTOM)) ||
                        (!groupByCompany && (sheetProvider == null || sheetProvider == AiProvider.LOCAL_ON_DEVICE))
                    ) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                    .clickable {
                                        showAllModelsSheet = false
                                        onOpenLocalModels()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Менеджер локальных ИИ (GGUF / 4 библиотеки)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text("Hugging Face, Ollama, ModelScope, GitHub и файлы телефона", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    items(companyCatalog) { entry ->
                        val isActive = aiConfig.provider == entry.provider && aiConfig.model == entry.modelId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                )
                                .clickable {
                                    if (entry.isLocal || entry.provider == AiProvider.LOCAL_ON_DEVICE) {
                                        val local = localModels.firstOrNull { it.name == entry.modelId }
                                        if (local != null) {
                                            viewModel.loadLocalModelInMemory(local, activateProvider = true)
                                        }
                                    } else {
                                        viewModel.selectProviderAndModel(entry.provider, entry.modelId)
                                    }
                                    showAllModelsSheet = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.modelId,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${entry.company.displayName} • ${entry.provider.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isActive) {
                                Icon(Icons.Default.Check, contentDescription = "Выбрано", tint = OmniSuccessGreen, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomModelDialog) {
        AlertDialog(
            onDismissRequest = { showCustomModelDialog = false },
            title = {
                Text(
                    text = "ID модели (${aiConfig.provider.displayName})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Введите точный идентификатор модели провайдера:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = customModelInput,
                        onValueChange = { customModelInput = it },
                        singleLine = true,
                        placeholder = { Text(aiConfig.provider.defaultModel) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = customModelInput.trim()
                        if (trimmed.isNotBlank()) {
                            viewModel.setModel(trimmed)
                        }
                        showCustomModelDialog = false
                    }
                ) {
                    Text("Применить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomModelDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
fun PluginItemRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

@Composable
fun MessageBubble(
    message: MessageEntity,
    onSpeak: (String) -> Unit,
    onCopy: (String) -> Unit,
    onRetry: () -> Unit
) {
    val isUser = message.role == "user"

    if (isUser) {
        // User message: Right-aligned pill/bubble matching Screenshot 1 with optional media attachment
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = 20.dp,
                            topEnd = 20.dp,
                            bottomStart = 20.dp,
                            bottomEnd = 4.dp
                        )
                    )
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("user_message_bubble"),
                horizontalAlignment = Alignment.End
            ) {
                // If message has photo attachment
                if (message.attachmentUri.isNotBlank()) {
                    if (message.attachmentType == "image") {
                        AsyncImage(
                            model = message.attachmentUri,
                            contentDescription = "Прикрепленное фото",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = "Документ",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Документ прикреплен",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                if (message.content.isNotBlank()) {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    } else {
        // Assistant message: Left-aligned with Action Card if present, and action buttons row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .testTag("assistant_message_container"),
            horizontalAlignment = Alignment.Start
        ) {
            val actionCards = remember(message.actionsJson, message.hasAction, message.actionTitle, message.actionStatusText, message.actionSuccess) {
                val decoded = if (message.actionsJson.isNotBlank()) {
                    DeviceActionSerializer.fromJson(message.actionsJson)
                } else emptyList()
                if (decoded.isNotEmpty()) {
                    decoded
                } else if (message.hasAction) {
                    listOf(
                        DeviceAction(
                            type = try {
                                ActionType.valueOf(message.actionType)
                            } catch (_: Exception) {
                                ActionType.NONE
                            },
                            title = message.actionTitle,
                            statusText = message.actionStatusText,
                            status = if (message.actionSuccess) ActionStatus.SUCCESS else ActionStatus.FAILED,
                            iconKey = message.actionIconKey,
                            detail = message.actionDetail
                        )
                    )
                } else {
                    emptyList()
                }
            }

            if (actionCards.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    actionCards.forEach { act ->
                        ActionExecutionCard(
                            title = act.title,
                            statusText = act.statusText,
                            iconKey = act.iconKey,
                            status = act.status,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                if (message.content.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            // Text response
            if (message.content.isNotBlank()) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 16.sp,
                        lineHeight = 23.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Bottom action icons row matching Screenshot 1 (48dp touch targets)
                Row(
                    modifier = Modifier.testTag("message_action_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onCopy(message.content) }) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Копировать",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    var liked by remember { mutableStateOf(false) }
                    IconButton(onClick = { liked = !liked }) {
                        Icon(
                            imageVector = Icons.Default.ThumbUp,
                            contentDescription = "Нравится",
                            tint = if (liked) OmniSuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(onClick = { onSpeak(message.content) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Озвучить",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(onClick = onRetry) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Повторить",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun saveBitmapToCache(context: Context, bitmap: Bitmap): String {
    return try {
        val file = File(context.cacheDir, "omni_photo_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            out.flush()
        }
        Uri.fromFile(file).toString()
    } catch (_: Exception) {
        ""
    }
}
