package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.SettingsSuggest
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.AiCompany
import com.example.data.model.AiProvider
import com.example.data.model.AppThemeMode
import com.example.data.model.buildCompanyCatalogEntries
import com.example.ui.theme.OmniBlack
import com.example.ui.theme.OmniSuccessGreen
import com.example.ui.viewmodel.OmniViewModel
import com.example.ui.viewmodel.TestConnectionState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: OmniViewModel,
    onBack: () -> Unit,
    onOpenLocalModels: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val aiConfig by viewModel.aiConfig.collectAsState()
    val testState by viewModel.testConnectionState.collectAsState()
    val fetchedModels by viewModel.fetchedModels.collectAsState()
    val isFetchingModels by viewModel.isFetchingModels.collectAsState()
    val fetchModelsError by viewModel.fetchModelsError.collectAsState()
    val localModels by viewModel.localModels.collectAsState()
    val isAccessibilityEnabled by viewModel.isAccessibilityEnabled.collectAsState()
    val isScreenSharing by viewModel.isScreenSharing.collectAsState()

    DisposableEffect(lifecycleOwner) {
        viewModel.refreshAccessibilityState()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshAccessibilityState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var selectedProvider by remember(aiConfig) { mutableStateOf(aiConfig.provider) }
    var apiKeyText by remember(aiConfig) { mutableStateOf(if (aiConfig.usingAccount) "" else aiConfig.apiKey) }
    var customUrlText by remember(aiConfig) { mutableStateOf(aiConfig.customBaseUrl) }
    var selectedModel by remember(aiConfig) { mutableStateOf(aiConfig.model) }
    var systemPromptText by remember(aiConfig) { mutableStateOf(aiConfig.systemPrompt) }
    var isKeyVisible by remember { mutableStateOf(false) }

    var showModelDialog by remember { mutableStateOf(false) }
    var showPromptDialog by remember { mutableStateOf(false) }
    var showPermissionsDialog by remember { mutableStateOf(false) }
    var showDefaultAssistantDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showAllProvidersDialog by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()

    Scaffold(
        topBar = {
            // Header matching Screenshot 3: Back arrow | "Подключение ИИ"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 8.dp, vertical = 12.dp)
                    .testTag("settings_top_bar"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Назад",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Подключение ИИ",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            com.example.hub.PanelPreferences(viewModel)
            com.example.hub.AccountCard(viewModel)
            Text("Ручное подключение и локальные модели", style = MaterialTheme.typography.titleMedium)
            // Section 1: Провайдер
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Провайдер",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "По компаниям / Все (${AiProvider.values().size})",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier
                        .clickable { showAllProvidersDialog = true }
                        .padding(4.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Main providers card container (primary 4 + "Другие провайдеры")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                val primaryProviders = listOf(
                    AiProvider.OPEN_AI,
                    AiProvider.ANTHROPIC,
                    AiProvider.GEMINI,
                    AiProvider.DEEPSEEK,
                    AiProvider.GROQ,
                    AiProvider.LOCAL_ON_DEVICE
                )

                primaryProviders.forEach { provider ->
                    val isSelected = provider == selectedProvider
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (selectedProvider != provider) {
                                    apiKeyText = ""
                                    customUrlText = provider.defaultBaseUrl
                                    isKeyVisible = false
                                }
                                selectedProvider = provider
                                selectedModel = provider.defaultModel
                                viewModel.clearFetchedModels()
                            }
                            .padding(horizontal = 16.dp, vertical = 15.dp)
                            .testTag("provider_option_${provider.name}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = provider.displayName,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 16.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Выбрано",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // If currently selected provider is outside primary list, show it
                if (!primaryProviders.contains(selectedProvider)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedProvider.displayName,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Выбрано",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // More providers button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAllProvidersDialog = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Каталог по компаниям (OpenAI, Google, Grok, Qwen, DeepSeek...)",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 14.sp
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Открыть",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Custom Base URL field if CUSTOM or OLLAMA
            if (selectedProvider == AiProvider.CUSTOM || selectedProvider == AiProvider.OLLAMA || selectedProvider == AiProvider.LM_STUDIO) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Базовый URL (${selectedProvider.displayName})",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = customUrlText,
                    onValueChange = { if (it != customUrlText) apiKeyText = ""; customUrlText = it },
                    placeholder = { Text(selectedProvider.defaultBaseUrl) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("custom_url_input")
                )
            }

            // Local GGUF Quick Access Card when LOCAL_ON_DEVICE is selected
            if (selectedProvider == AiProvider.LOCAL_ON_DEVICE) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onOpenLocalModels,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("settings_open_local_models_btn")
                ) {
                    Text("Открыть менеджер локальных моделей (GGUF)")
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Добавляйте любые .gguf файлы или скачивайте модели с Hugging Face (как в PocketPal). API-ключ не нужен.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Section 2: API-ключ
            Text(
                text = "API-ключ",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = apiKeyText,
                onValueChange = {
                    apiKeyText = it
                    viewModel.resetTestState()
                },
                placeholder = { Text(if (aiConfig.keyNeedsReentry) "Введите ключ заново" else "sk-...") },
                visualTransformation = if (isKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                        Icon(
                            imageVector = if (isKeyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Показать ключ",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent
                ),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_api_key_input")
            )

            // Helper notice under key matching Screenshot 3
            Text(
                text = "Ключ хранится только на этом устройстве.",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp)
            )

            // Smart detected provider suggestion if user pasted a key for another service
            val detectedProvider = remember(apiKeyText) { com.example.data.util.ApiKeyUtils.detectProviderFromKey(apiKeyText) }
            if (detectedProvider != null && detectedProvider != selectedProvider) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                        .clickable {
                            selectedProvider = detectedProvider
                            selectedModel = detectedProvider.defaultModel
                            viewModel.resetTestState()
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Распознан ключ от ${detectedProvider.displayName}! Нажмите здесь для авто-переключения.",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Section 3: Модель
            Text(
                text = "Модель",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { showModelDialog = true }
                    .padding(horizontal = 16.dp, vertical = 18.dp)
                    .testTag("settings_model_selector_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selectedModel,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Выбрать",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Section 4: Button "Проверить и сохранить" matching Screenshot 3
            val isLoading = testState is TestConnectionState.Loading

            Button(
                onClick = {
                    val cleaned = com.example.data.util.ApiKeyUtils.cleanApiKey(apiKeyText)
                    apiKeyText = cleaned
                    viewModel.testAndSaveSettings(
                        provider = selectedProvider,
                        apiKey = cleaned,
                        customBaseUrl = customUrlText,
                        model = selectedModel,
                        systemPrompt = systemPromptText
                    )
                },
                enabled = !isLoading,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = OmniBlack,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("settings_test_and_save_btn")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Проверка...",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                } else {
                    Text(
                        text = "Проверить и сохранить",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )
                    )
                }
            }

            // Status message from test & Error Recovery
            AnimatedVisibility(visible = testState is TestConnectionState.Success || testState is TestConnectionState.Error) {
                Spacer(modifier = Modifier.height(14.dp))
                when (val state = testState) {
                    is TestConnectionState.Success -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(OmniSuccessGreen.copy(alpha = 0.12f))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = OmniSuccessGreen)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = OmniSuccessGreen
                            )
                        }
                    }
                    is TestConnectionState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(16.dp)
                        ) {
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    Icons.Default.Error,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = state.error,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Action buttons to recover
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        viewModel.saveDirectWithoutTest(
                                            provider = selectedProvider,
                                            apiKey = apiKeyText,
                                            customBaseUrl = customUrlText,
                                            model = selectedModel,
                                            systemPrompt = systemPromptText
                                        )
                                    },
                                    shape = RoundedCornerShape(20.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Сохранить всё равно", fontSize = 13.sp)
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Button(
                                    onClick = {
                                        apiKeyText = ""
                                        viewModel.saveDirectWithoutTest(
                                            provider = selectedProvider,
                                            apiKey = "",
                                            customBaseUrl = customUrlText,
                                            model = selectedModel,
                                            systemPrompt = systemPromptText
                                        )
                                    },
                                    shape = RoundedCornerShape(20.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Режим без ключа", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                    else -> {}
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Section 5: Интерфейс и Тема
            Text(
                text = "Интерфейс",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                // Тема оформления: Светлая / Тёмная / Системная
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showThemeDialog = true }
                        .padding(horizontal = 16.dp, vertical = 18.dp)
                        .testTag("settings_theme_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Тема оформления",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = aiConfig.themeMode.displayName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Выбрать тему",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Section 6: Ассистент
            Text(
                text = "Ассистент",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                // Item 1: Ассистент по умолчанию (как Google Ассистент)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDefaultAssistantDialog = true }
                        .padding(horizontal = 16.dp, vertical = 18.dp)
                        .testTag("settings_default_assistant_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ассистент по умолчанию",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Вызов свайпом из углов или кнопкой «Домой»",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Открыть",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Item 2: Системный промпт
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showPromptDialog = true }
                        .padding(horizontal = 16.dp, vertical = 18.dp)
                        .testTag("settings_prompt_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Характер и инструкции ассистента",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Открыть",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Item 3: Разрешения для команд
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showPermissionsDialog = true }
                        .padding(horizontal = 16.dp, vertical = 18.dp)
                        .testTag("settings_permissions_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Разрешения для команд",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Открыть",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Item 4: Плавающий виджет поверх приложений
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Виджет поверх других приложений",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Плавающая кнопка Omni на экране для быстрого вызова",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = aiConfig.floatingOverlayEnabled,
                        onCheckedChange = { viewModel.toggleFloatingOverlay(it) },
                        modifier = Modifier.testTag("settings_overlay_switch")
                    )
                }

                // Item 5: Озвучивать ответы (TTS)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Голосовой ответ ассистента",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Озвучивать ответы и подтверждения команд вслух",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = aiConfig.voiceFeedbackEnabled,
                        onCheckedChange = { viewModel.toggleVoiceFeedback(it) },
                        modifier = Modifier.testTag("settings_voice_tts_switch")
                    )
                }

                // Item 6: Управление телефоном, клики и ввод текста (Accessibility)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.openAccessibilitySettings() }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("settings_accessibility_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.TouchApp,
                        contentDescription = null,
                        tint = if (isAccessibilityEnabled) OmniSuccessGreen else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Управление экраном и ввод текста",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isAccessibilityEnabled) {
                                "Спец. возможности включены — ИИ нажимает кнопки, скроллит и пишет в приложениях"
                            } else {
                                "Выключено — нажмите, чтобы включить службу «Omni Управление экраном»"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isAccessibilityEnabled) OmniSuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Открыть спец. возможности",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Item 7: Трансляция экрана (Live Vision)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = isScreenSharing) { viewModel.stopScreenSharing() }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("settings_screen_share_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.ScreenShare,
                        contentDescription = null,
                        tint = if (isScreenSharing) OmniSuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Трансляция экрана (Vision Live)",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isScreenSharing) {
                                "ИИ сейчас видит экран • Нажмите, чтобы остановить"
                            } else {
                                "Включается кнопкой трансляции в верхней панели чата или в меню [+]"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isScreenSharing) OmniSuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(36.dp))
        }
    }

    // Company & Providers Catalog Modal Dialog
    if (showAllProvidersDialog) {
        var browseByCompany by remember { mutableStateOf(true) }
        var selectedCompanyFilter by remember { mutableStateOf(AiCompany.ALL) }
        var providerSearch by remember { mutableStateOf("") }

        val companyEntries = remember(fetchedModels, selectedProvider, localModels, selectedCompanyFilter, providerSearch) {
            val all = buildCompanyCatalogEntries(
                fetchedModels = fetchedModels,
                currentProvider = selectedProvider,
                localModelNames = localModels.map { it.name }
            )
            val q = providerSearch.trim().lowercase()
            all.filter { item ->
                val matchesCompany = selectedCompanyFilter == AiCompany.ALL || item.company == selectedCompanyFilter
                val matchesQuery = q.isBlank() ||
                    item.modelId.lowercase().contains(q) ||
                    item.company.displayName.lowercase().contains(q) ||
                    item.provider.displayName.lowercase().contains(q)
                matchesCompany && matchesQuery
            }
        }

        val filteredProviders = remember(providerSearch) {
            val q = providerSearch.trim().lowercase()
            if (q.isBlank()) AiProvider.values().toList()
            else AiProvider.values().filter {
                it.displayName.lowercase().contains(q) ||
                    it.popularModels.any { m -> m.lowercase().contains(q) }
            }
        }

        AlertDialog(
            onDismissRequest = { showAllProvidersDialog = false },
            title = { Text("Каталог ИИ") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = browseByCompany,
                            onClick = { browseByCompany = true },
                            label = { Text("По компаниям", fontSize = 12.sp) }
                        )
                        FilterChip(
                            selected = !browseByCompany,
                            onClick = { browseByCompany = false },
                            label = { Text("По провайдерам", fontSize = 12.sp) }
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    OutlinedTextField(
                        value = providerSearch,
                        onValueChange = { providerSearch = it },
                        placeholder = {
                            Text(if (browseByCompany) "Поиск компании или модели..." else "Поиск провайдера или модели...")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (browseByCompany) {
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(AiCompany.values().toList()) { company ->
                                FilterChip(
                                    selected = company == selectedCompanyFilter,
                                    onClick = { selectedCompanyFilter = company },
                                    label = { Text(company.shortLabel, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Column(
                        modifier = Modifier
                            .height(300.dp)
                            .verticalScroll(rememberScrollState())
                            .fillMaxWidth()
                    ) {
                        if (browseByCompany) {
                            companyEntries.forEach { entry ->
                                val isCurrent = entry.provider == selectedProvider && entry.modelId == selectedModel
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (selectedProvider != entry.provider) {
                                                apiKeyText = ""
                                                customUrlText = entry.provider.defaultBaseUrl
                                                isKeyVisible = false
                                            }
                                            selectedProvider = entry.provider
                                            selectedModel = entry.modelId
                                            if (entry.provider.defaultBaseUrl.isNotBlank()) {
                                                customUrlText = entry.provider.defaultBaseUrl
                                            }
                                            if (entry.isLocal) {
                                                localModels.firstOrNull { it.name == entry.modelId }?.let { localEntity ->
                                                    viewModel.loadLocalModelInMemory(localEntity, activateProvider = true)
                                                }
                                            }
                                            viewModel.clearFetchedModels()
                                            showAllProvidersDialog = false
                                        }
                                        .padding(vertical = 9.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.modelId,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${entry.company.shortLabel} • ${entry.provider.displayName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isCurrent) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = OmniSuccessGreen)
                                    }
                                }
                            }
                        } else {
                            filteredProviders.forEach { provider ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (selectedProvider != provider) {
                                                apiKeyText = ""
                                                customUrlText = provider.defaultBaseUrl
                                                isKeyVisible = false
                                            }
                                            selectedProvider = provider
                                            selectedModel = provider.defaultModel
                                            if (provider.defaultBaseUrl.isNotBlank()) {
                                                customUrlText = provider.defaultBaseUrl
                                            }
                                            viewModel.clearFetchedModels()
                                            showAllProvidersDialog = false
                                        }
                                        .padding(vertical = 10.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${provider.primaryCompany.shortLabel} • ${provider.displayName}",
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontWeight = if (provider == selectedProvider) FontWeight.Bold else FontWeight.Normal
                                            )
                                        )
                                        Text(
                                            text = "${provider.popularModels.size} мод. • По умолч.: ${provider.defaultModel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (provider == selectedProvider) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = OmniSuccessGreen)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAllProvidersDialog = false }) {
                    Text("Закрыть")
                }
            }
        )
    }

    // Theme Mode Dialog
    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Тема оформления") },
            text = {
                Column {
                    AppThemeMode.values().forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setThemeMode(mode)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = mode.displayName,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (mode == aiConfig.themeMode) FontWeight.Bold else FontWeight.Normal
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            if (mode == aiConfig.themeMode) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = OmniSuccessGreen)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }

    // Default Assistant Dialog (Google Assistant invocation guidance)
    if (showDefaultAssistantDialog) {
        AlertDialog(
            onDismissRequest = { showDefaultAssistantDialog = false },
            title = { Text("Вызов Omni как Google Ассистента") },
            text = {
                Column {
                    Text(
                        text = "Вы можете вызывать Omni в любой момент поверх любых приложений точно так же, как стандартного ассистента Google:\n\n" +
                                "• Свайпом из нижних углов экрана вверх\n" +
                                "• Долгим удержанием центральной кнопки «Домой» (кружка)\n" +
                                "• Удержанием нижней навигационной полоски\n\n" +
                                "Для этого выберите Omni в настройках Android в качестве «Цифрового помощника».",
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 22.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            val intent = try {
                                Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                            } catch (_: Exception) {
                                Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                            }
                            try {
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                val generalSettings = Intent(Settings.ACTION_SETTINGS).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                                context.startActivity(generalSettings)
                            }
                            showDefaultAssistantDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = OmniBlack),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.SettingsSuggest, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Назначить Omni по умолчанию")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDefaultAssistantDialog = false }) {
                    Text("Закрыть")
                }
            }
        )
    }

    // Model Selection Dialog
    if (showModelDialog) {
        var modelSearchQuery by remember { mutableStateOf("") }
        val mergedModels = remember(selectedProvider, fetchedModels, modelSearchQuery) {
            val all = (selectedProvider.popularModels + fetchedModels).distinct()
            val q = modelSearchQuery.trim().lowercase()
            if (q.isBlank()) all else all.filter { it.lowercase().contains(q) }
        }
        var customModelInput by remember(selectedModel) { mutableStateOf(selectedModel) }

        AlertDialog(
            onDismissRequest = { showModelDialog = false },
            title = { Text("Модель (${selectedProvider.displayName})") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Fetch live models button
                    Button(
                        onClick = {
                            viewModel.fetchAvailableModels(
                                provider = selectedProvider,
                                apiKey = apiKeyText,
                                customBaseUrl = customUrlText
                            )
                        },
                        enabled = !isFetchingModels,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isFetchingModels) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Загрузка списка из API...", fontSize = 13.sp)
                        } else {
                            Text("Загрузить все модели по API", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (!fetchModelsError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = fetchModelsError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (fetchedModels.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Загружено с сервера: ${fetchedModels.size} моделей",
                            style = MaterialTheme.typography.bodySmall,
                            color = OmniSuccessGreen
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = modelSearchQuery,
                        onValueChange = { modelSearchQuery = it },
                        placeholder = { Text("Фильтр по названию модели...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        mergedModels.forEach { preset ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedModel = preset
                                        customModelInput = preset
                                        showModelDialog = false
                                    }
                                    .padding(horizontal = 6.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = preset,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (preset == selectedModel) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (preset == selectedModel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                if (preset == selectedModel) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = OmniSuccessGreen, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = customModelInput,
                        onValueChange = { customModelInput = it },
                        label = { Text("Или введите ID модели вручную") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (customModelInput.isNotBlank()) {
                            selectedModel = customModelInput.trim().removePrefix("models/")
                        }
                        showModelDialog = false
                    }
                ) {
                    Text("Готово")
                }
            },
            dismissButton = {
                TextButton(onClick = { showModelDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }

    // System Prompt Dialog
    if (showPromptDialog) {
        var tempPrompt by remember { mutableStateOf(systemPromptText) }
        AlertDialog(
            onDismissRequest = { showPromptDialog = false },
            title = { Text("Системный промпт ассистента") },
            text = {
                Column {
                    Text(
                        text = "Определяет поведение, характер и стиль ответов Omni:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = tempPrompt,
                        onValueChange = { tempPrompt = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        maxLines = 8
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        systemPromptText = tempPrompt
                        viewModel.saveDirectWithoutTest(
                            provider = selectedProvider,
                            apiKey = apiKeyText,
                            customBaseUrl = customUrlText,
                            model = selectedModel,
                            systemPrompt = tempPrompt
                        )
                        showPromptDialog = false
                    }
                ) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPromptDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }

    // Permissions Dialog
    if (showPermissionsDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionsDialog = false },
            title = { Text("Разрешения для команд") },
            text = {
                Column {
                    Text("Для выполнения команд ассистенту необходимы следующие системные разрешения Android:")
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("• Фонарик: управление вспышкой камеры (CAMERA)")
                    Text("• Голосовые команды: доступ к микрофону (RECORD_AUDIO)")
                    Text("• Оверлей: показ виджета поверх всех приложений (SYSTEM_ALERT_WINDOW)")
                    Text("• Управление экраном: клики, скролл и ввод текста (Спец. возможности)")
                    Text("• Трансляция экрана: захват экрана для Vision ИИ (MediaProjection)")
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:${context.packageName}")
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            context.startActivity(intent)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = OmniBlack),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Открыть настройки приложения")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPermissionsDialog = false }) {
                    Text("Понятно")
                }
            }
        )
    }
}
