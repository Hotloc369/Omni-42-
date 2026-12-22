package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.LocalModelEntity
import com.example.data.model.AiCompany
import com.example.data.model.AiProvider
import com.example.localai.DeviceHardwareInfo
import com.example.localai.HfCatalogCategory
import com.example.localai.HfGgufFile
import com.example.localai.HfModelSummary
import com.example.localai.LocalLlmLoadState
import com.example.localai.LocalSpeedProfile
import com.example.localai.ModelDownloadProgress
import com.example.localai.ModelLibrarySource
import com.example.ui.theme.OmniBlack
import com.example.ui.theme.OmniSuccessGreen
import com.example.ui.viewmodel.OmniViewModel
import java.util.Locale

@Composable
fun LocalModelsScreen(
    viewModel: OmniViewModel,
    onBack: () -> Unit,
    onOpenChatWithLocal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val localModels by viewModel.localModels.collectAsState()
    val aiConfig by viewModel.aiConfig.collectAsState()
    val loadState by viewModel.localLlmLoadState.collectAsState()
    val activeDownloads by viewModel.activeDownloads.collectAsState()
    val hfResults by viewModel.hfSearchResults.collectAsState()
    val hfCategory by viewModel.hfCategory.collectAsState()
    val selectedSource by viewModel.selectedLibrarySource.collectAsState()
    val selectedCompany by viewModel.selectedLibraryCompany.collectAsState()
    val hfRepoFiles by viewModel.hfRepoFiles.collectAsState()
    val hfSelectedRepo by viewModel.hfSelectedRepo.collectAsState()
    val isHfLoading by viewModel.isHfLoading.collectAsState()
    val hfError by viewModel.hfError.collectAsState()

    val hwInfo = remember { viewModel.getDeviceHardwareInfo() }
    var batteryIgnored by remember { mutableStateOf(viewModel.isBatteryOptimizationIgnored()) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var showUrlDialog by remember { mutableStateOf(false) }
    var editingModel by remember { mutableStateOf<LocalModelEntity?>(null) }

    // Zero-permission Storage Access Framework picker for .gguf files
    val ggufFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importLocalModelFromUri(uri)
        }
    }

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .testTag("local_models_top_bar"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("local_models_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Назад",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Локальные ИИ (GGUF)",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "После загрузки работают без интернета",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { ggufFilePicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.testTag("local_models_import_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = "Добавить файл GGUF",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = { showUrlDialog = true },
                    modifier = Modifier.testTag("local_models_url_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Link,
                        contentDescription = "Скачать по ссылке URL",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Мои модели (${localModels.size})") },
                    modifier = Modifier.testTag("local_tab_my_models")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Библиотеки ИИ") },
                    modifier = Modifier.testTag("local_tab_catalog")
                )
            }

            if (selectedTab == 0) {
                MyLocalModelsTab(
                    models = localModels,
                    activeProviderIsLocal = aiConfig.provider == AiProvider.LOCAL_ON_DEVICE,
                    activeLocalModelId = aiConfig.activeLocalModelId,
                    loadState = loadState,
                    activeDownloads = activeDownloads.values.toList(),
                    hwInfo = hwInfo,
                    batteryIgnored = batteryIgnored,
                    onOpenBatterySettings = {
                        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                        } else {
                            Intent(Settings.ACTION_SETTINGS).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
                        }
                        try {
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:${context.packageName}")
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            context.startActivity(fallback)
                        }
                        batteryIgnored = viewModel.isBatteryOptimizationIgnored()
                    },
                    onImportFile = { ggufFilePicker.launch(arrayOf("*/*")) },
                    onOpenCatalog = { selectedTab = 1 },
                    onOpenUrlDialog = { showUrlDialog = true },
                    onLoadModel = { model -> viewModel.loadLocalModelInMemory(model, activateProvider = true) },
                    onUnloadModel = { viewModel.unloadLocalModel() },
                    onBenchmark = { viewModel.benchmarkLocalModel() },
                    onEditModel = { editingModel = it },
                    onDeleteModel = { viewModel.deleteLocalModel(it) },
                    onCancelDownload = { viewModel.cancelDownload(it) },
                    onOptimizeWeakPhone = { viewModel.optimizeModelsForWeakPhone() },
                    onGoToChat = onOpenChatWithLocal
                )
            } else {
                HuggingFaceCatalogTab(
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    onSearchSubmit = { viewModel.searchHuggingFace(searchQuery) },
                    onExpand = { viewModel.expandedSearch(searchQuery) },
                    onDirect = { showUrlDialog = true },
                    onAlternative = {
                        searchQuery = hfSelectedRepo.orEmpty().substringAfterLast('/').substringAfter(':')
                            .removeSuffix("-GGUF").removeSuffix("-gguf")
                        viewModel.findOtherBuilds()
                    },
                    repos = hfResults.distinctBy { it.repoId },
                    selectedSource = selectedSource,
                    onSelectSource = { src ->
                        viewModel.selectLibrarySource(src, searchQuery)
                    },
                    selectedCompany = selectedCompany,
                    onSelectCompany = { comp ->
                        viewModel.selectLibraryCompany(comp, searchQuery)
                    },
                    selectedCategory = hfCategory,
                    onSelectCategory = { cat ->
                        searchQuery = ""
                        viewModel.selectHuggingFaceCategory(cat)
                    },
                    selectedRepo = hfSelectedRepo,
                    repoFiles = hfRepoFiles,
                    isLoading = isHfLoading,
                    errorText = hfError,
                    hwInfo = hwInfo,
                    activeDownloads = activeDownloads,
                    onSelectRepo = { viewModel.loadHfRepoFiles(it) },
                    onClearRepo = { viewModel.clearHfRepoFiles() },
                    onDownloadFile = { viewModel.downloadHfModel(it) },
                    onCancelDownload = { viewModel.cancelDownload(it) }
                )
            }
        }
    }

    if (showUrlDialog) {
        DirectUrlDownloadDialog(
            onDismiss = { showUrlDialog = false },
            onDownload = { url, name ->
                viewModel.downloadDirectUrlModel(url, name)
                showUrlDialog = false
                selectedTab = 0
            }
        )
    }

    editingModel?.let { model ->
        LocalModelConfigDialog(
            model = model,
            maxCores = hwInfo.cpuCores,
            onDismiss = { editingModel = null },
            onSave = { updated ->
                viewModel.updateLocalModel(updated)
                editingModel = null
            }
        )
    }
}

@Composable
private fun MyLocalModelsTab(
    models: List<LocalModelEntity>,
    activeProviderIsLocal: Boolean,
    activeLocalModelId: String,
    loadState: LocalLlmLoadState,
    activeDownloads: List<ModelDownloadProgress>,
    hwInfo: DeviceHardwareInfo,
    batteryIgnored: Boolean,
    onOpenBatterySettings: () -> Unit,
    onImportFile: () -> Unit,
    onOpenCatalog: () -> Unit,
    onOpenUrlDialog: () -> Unit,
    onLoadModel: (LocalModelEntity) -> Unit,
    onUnloadModel: () -> Unit,
    onBenchmark: () -> Unit,
    onEditModel: (LocalModelEntity) -> Unit,
    onDeleteModel: (LocalModelEntity) -> Unit,
    onCancelDownload: (String) -> Unit,
    onOptimizeWeakPhone: () -> Unit,
    onGoToChat: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hardware & RAM Advisor Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surfaceVariant,
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            )
                        )
                    )
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = String.format(
                                Locale.US,
                                "ОЗУ: %.1f / %.1f ГБ свободно • %d ядер CPU",
                                hwInfo.availableRamGb,
                                hwInfo.totalRamGb,
                                hwInfo.cpuCores
                            ),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Рекомендуемые модели для телефона: ${hwInfo.recommendedMaxBillions}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val simdLabel = buildList {
                        if (hwInfo.hasDotProdSimd) add("DOTPROD")
                        if (hwInfo.hasFp16Simd) add("FP16")
                    }.joinToString("/").ifBlank { "NEON" }
                    Text(
                        text = "Оптим. потоки: ${hwInfo.optimalThreads} • ARM SIMD: $simdLabel • ${if (hwInfo.isWeakPhone) "Рекомендуется режим слабого телефона" else "Мощный чипсет"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )

                    OutlinedButton(
                        onClick = onOptimizeWeakPhone,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("optimize_weak_phone_btn")
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Ускорить для слабого телефона (n_ctx 1024 • ${hwInfo.optimalThreads} потоков)",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (batteryIgnored) OmniSuccessGreen.copy(alpha = 0.14f)
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            )
                            .clickable { onOpenBatterySettings() }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.BatteryChargingFull,
                            contentDescription = null,
                            tint = if (batteryIgnored) OmniSuccessGreen else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (batteryIgnored) {
                                    "Защита от выгрузки системой активна"
                                } else {
                                    "Включить защиту от выгрузки Android"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (batteryIgnored) OmniSuccessGreen else MaterialTheme.colorScheme.primary
                            )
                            if (!batteryIgnored) {
                                Text(
                                    text = "Разрешите «Без ограничений» для фоновой работы ИИ в RAM",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Active Loaded Model Status Card (Keep-Alive State)
        item {
            ActiveEngineStatusCard(
                loadState = loadState,
                activeProviderIsLocal = activeProviderIsLocal,
                onUnload = onUnloadModel,
                onBenchmark = onBenchmark,
                onGoToChat = onGoToChat
            )
        }

        // Active Downloads
        items(activeDownloads, key = { it.key }) { dl ->
            DownloadProgressCard(progress = dl, onCancel = { onCancelDownload(dl.key) })
        }

        // Quick Add Row (File + HuggingFace + URL)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onImportFile,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("local_add_file_btn")
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Файл .gguf", maxLines = 1, fontSize = 13.sp)
                }
                Button(
                    onClick = onOpenCatalog,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OmniBlack, contentColor = Color.White),
                    modifier = Modifier.weight(1f).testTag("local_open_hf_btn")
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Библиотеки ИИ", maxLines = 1, fontSize = 13.sp)
                }
            }
        }

        if (models.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Локальных моделей пока нет",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Добавьте свой .gguf файл из памяти телефона, вставьте прямую ссылку или скачайте готовую модель (Qwen3, Llama, Gemma, DeepSeek, Vikhr) из 4 библиотек: Hugging Face, Ollama, ModelScope и GitHub. Модель запускается 1 раз и остаётся в памяти.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    TextButton(onClick = onOpenUrlDialog) {
                        Text("Или скачать по прямой URL-ссылке")
                    }
                }
            }
        } else {
            items(models, key = { it.id }) { model ->
                val isLoaded = loadState is LocalLlmLoadState.Ready && loadState.model.id == model.id
                val isLoadingThis = loadState is LocalLlmLoadState.Loading && loadState.modelName == model.name
                val isSelectedInConfig = activeProviderIsLocal && activeLocalModelId == model.id

                LocalModelCard(
                    model = model,
                    isLoaded = isLoaded,
                    isLoading = isLoadingThis,
                    isSelected = isSelectedInConfig,
                    onLoad = { onLoadModel(model) },
                    onUnload = onUnloadModel,
                    onEdit = { onEditModel(model) },
                    onDelete = { onDeleteModel(model) }
                )
            }
        }
    }
}

@Composable
private fun ActiveEngineStatusCard(
    loadState: LocalLlmLoadState,
    activeProviderIsLocal: Boolean,
    onUnload: () -> Unit,
    onBenchmark: () -> Unit,
    onGoToChat: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                when (loadState) {
                    is LocalLlmLoadState.Ready -> OmniSuccessGreen.copy(alpha = 0.12f)
                    is LocalLlmLoadState.Error -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
            )
            .border(
                width = 1.dp,
                color = when (loadState) {
                    is LocalLlmLoadState.Ready -> OmniSuccessGreen.copy(alpha = 0.5f)
                    is LocalLlmLoadState.Error -> MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)
                },
                shape = RoundedCornerShape(18.dp)
            )
            .padding(16.dp)
            .testTag("local_engine_status_card")
    ) {
        when (loadState) {
            is LocalLlmLoadState.Idle -> {
                Text(
                    text = "Движок в режиме ожидания",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Нажмите «Запустить в RAM» у любой модели, чтобы загрузить её 1 раз и удерживать в памяти поверх приложений.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            is LocalLlmLoadState.Loading -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Загрузка в RAM: ${loadState.modelName}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Инициализация весов GGUF...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is LocalLlmLoadState.Ready -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = OmniSuccessGreen,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Активна в памяти: ${loadState.model.name}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val tpsStr = if (loadState.lastTps > 0f) {
                            String.format(Locale.US, " • %.1f ток/с", loadState.lastTps)
                        } else ""
                        val keepText = if (loadState.model.keepAliveInBackground) "Удерживается фоновым сервисом" else "Обычный режим"
                        Text(
                            text = "Запуск ${loadState.loadTimeMs} мс$tpsStr • $keepText",
                            style = MaterialTheme.typography.bodySmall,
                            color = OmniSuccessGreen
                        )
                    }
                }

                if (!loadState.lowRamWarning.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = loadState.lowRamWarning,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
                            .padding(10.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onGoToChat,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = OmniBlack, contentColor = Color.White),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (activeProviderIsLocal) "Открыть чат" else "Включить в чате", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onBenchmark,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Тест", fontSize = 12.sp)
                    }
                    IconButton(onClick = onUnload) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Выгрузить из памяти",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            is LocalLlmLoadState.Error -> {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Default.Error,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = loadState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalModelCard(
    model: LocalModelEntity,
    isLoaded: Boolean,
    isLoading: Boolean,
    isSelected: Boolean,
    onLoad: () -> Unit,
    onUnload: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(14.dp)
            .testTag("local_model_card_${model.id}")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = model.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                val sizeLabel = formatBytes(model.fileSizeBytes)
                val tpsLabel = if (model.lastTps > 0f) String.format(Locale.US, " • %.1f tok/s", model.lastTps) else ""
                val profileName = runCatching { LocalSpeedProfile.valueOf(model.speedProfile).shortLabelOrName() }
                    .getOrDefault(model.speedProfile)
                Text(
                    text = "${model.quantization} • $sizeLabel • n_ctx ${model.contextSize} • $profileName$tpsLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (model.keepAliveInBackground) {
                    Text(
                        text = "Keep-Alive + Турбо-ядро: удерживается в RAM",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Tune, contentDescription = "Параметры модели", tint = MaterialTheme.colorScheme.onSurface)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Удалить модель", tint = MaterialTheme.colorScheme.error)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isLoaded) {
                Button(
                    onClick = onUnload,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OmniSuccessGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isSelected) "Запущена в RAM • Нажмите для выгрузки" else "В памяти • Выгрузить",
                        fontSize = 13.sp
                    )
                }
            } else {
                Button(
                    onClick = onLoad,
                    enabled = !isLoading,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OmniBlack, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Загрузка...", fontSize = 13.sp)
                    } else {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Запустить 1 раз и держать в RAM", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun HuggingFaceCatalogTab(
    onExpand: () -> Unit,
    onDirect: () -> Unit,
    onAlternative: () -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    repos: List<HfModelSummary>,
    selectedSource: ModelLibrarySource,
    onSelectSource: (ModelLibrarySource) -> Unit,
    selectedCompany: AiCompany,
    onSelectCompany: (AiCompany) -> Unit,
    selectedCategory: HfCatalogCategory,
    onSelectCategory: (HfCatalogCategory) -> Unit,
    selectedRepo: String?,
    repoFiles: List<HfGgufFile>,
    isLoading: Boolean,
    errorText: String?,
    hwInfo: DeviceHardwareInfo,
    activeDownloads: Map<String, ModelDownloadProgress>,
    onSelectRepo: (String) -> Unit,
    onClearRepo: () -> Unit,
    onDownloadFile: (HfGgufFile) -> Unit,
    onCancelDownload: (String) -> Unit
) {
    val localCompanies = remember {
        listOf(
            AiCompany.ALL,
            AiCompany.ALIBABA,
            AiCompany.META,
            AiCompany.GOOGLE,
            AiCompany.DEEPSEEK,
            AiCompany.MICROSOFT,
            AiCompany.MISTRAL,
            AiCompany.HUGGINGFACE,
            AiCompany.RUSSIAN,
            AiCompany.COGNITIVE,
            AiCompany.CUSTOM
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        if (selectedRepo == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Модель или автор/репозиторий") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("hf_search_input")
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = onSearchSubmit,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(OmniBlack)
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Искать", tint = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (searchQuery.isNotBlank() && !searchQuery.contains("/")) {
                    item { TextButton(onClick = onExpand, enabled = !isLoading) { Text("Поиск до 500 · HF") } }
                }
                item { TextButton(onClick = onDirect) { Text("Скачать по ссылке") } }
                item { TextButton(onClick = { onSelectRepo("Qwen/Qwen2.5-0.5B-Instruct-GGUF") }) { Text("Qwen 0.5B") } }
            }
            // Source site selector (HuggingFace, Ollama Registry, ModelScope, GitHub GGUF)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().testTag("library_source_row")
            ) {
                items(ModelLibrarySource.values().toList()) { source ->
                    FilterChip(
                        selected = source == selectedSource,
                        onClick = { onSelectSource(source) },
                        label = { Text(source.label, fontSize = 12.sp) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Creator company selector (Alibaba, Meta, Google, DeepSeek, etc.)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().testTag("library_company_row")
            ) {
                items(localCompanies) { company ->
                    FilterChip(
                        selected = company == selectedCompany,
                        onClick = { onSelectCompany(company) },
                        label = { Text(company.shortLabel, fontSize = 12.sp) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(HfCatalogCategory.values().toList()) { category ->
                    FilterChip(
                        selected = category == selectedCategory && searchQuery.isBlank(),
                        onClick = { onSelectCategory(category) },
                        label = { Text(category.label, fontSize = 12.sp) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
            }
            if (!errorText.isNullOrBlank()) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(repos, key = { "${it.source.name}_${it.repoId}" }) { repo ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onSelectRepo(repo.repoId) }
                            .padding(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = repo.company.shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                            Text(
                                text = repo.source.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = repo.repoId,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val subtitle = repo.tagHint.ifBlank {
                            "Загрузок: ${repo.downloads} • Лайков: ${repo.likes}"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Выбрать файл и скачать →",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        } else {
            // Selected HuggingFace Repository -> Show GGUF quantizations
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onClearRepo) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Назад")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = selectedRepo,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
            }
            if (!errorText.isNullOrBlank()) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
            ) {
                item {
                    TextButton(onClick = onDirect) { Text("Скачать по ссылке GGUF") }
                    if (!isLoading && (repoFiles.isEmpty() || errorText != null)) {
                        Column {
                            OutlinedButton(onClick = { onSelectRepo(selectedRepo) }) { Text("Повторить") }
                            Button(onClick = onAlternative) { Text("Найти другие сборки") }
                        }
                    }
                }
                items(repoFiles, key = { it.downloadUrl }) { file ->
                    val dlProgress = activeDownloads[file.downloadUrl]
                    val fileGb = file.sizeBytes / (1024.0 * 1024.0 * 1024.0)
                    val fitsRam = file.sizeBytes <= 0L || (fileGb <= hwInfo.availableRamGb * 0.80 && fileGb <= hwInfo.totalRamGb * 0.45)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.fileName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${file.quantization} • ${formatBytes(file.sizeBytes)} • " +
                                        if (file.sizeBytes <= 0) "Размер неизвестен" else if (fitsRam) "ОЗУ предположительно хватит" else "Возможно, не хватит ОЗУ",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (fitsRam) OmniSuccessGreen else MaterialTheme.colorScheme.error
                                )
                            }

                            if (dlProgress == null) {
                                Button(onClick = { onDownloadFile(file) }) { Text("Скачать") }
                            } else {
                                IconButton(onClick = { onCancelDownload(file.downloadUrl) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Отменить", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }

                        if (dlProgress != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { dlProgress.percent / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%d%% (%s / %s) • %.1f МБ/с",
                                    dlProgress.percent,
                                    formatBytes(dlProgress.bytesDownloaded),
                                    formatBytes(dlProgress.totalBytes),
                                    dlProgress.speedMbps
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadProgressCard(
    progress: ModelDownloadProgress,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Скачивание: ${progress.fileName}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "%d%% • %s / %s (%.1f МБ/с)",
                        progress.percent,
                        formatBytes(progress.bytesDownloaded),
                        formatBytes(progress.totalBytes),
                        progress.speedMbps
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onCancel) {
                Icon(Icons.Default.Close, contentDescription = "Отменить скачивание", tint = MaterialTheme.colorScheme.error)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { progress.percent / 100f },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun DirectUrlDownloadDialog(
    onDismiss: () -> Unit,
    onDownload: (String, String) -> Unit
) {
    var urlText by remember { mutableStateOf("") }
    var nameText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Скачать модель GGUF по URL") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Вставьте прямую ссылку на файл .gguf (Hugging Face, ModelScope, GitHub и др.):",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = urlText,
                    onValueChange = { urlText = it },
                    label = { Text("URL файла .gguf") },
                    placeholder = { Text("https://huggingface.co/.../model-q4_k_m.gguf") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    label = { Text("Название (необязательно)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onDownload(urlText, nameText) },
                enabled = urlText.isNotBlank()
            ) {
                Text("Скачать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun LocalModelConfigDialog(
    model: LocalModelEntity,
    maxCores: Int,
    onDismiss: () -> Unit,
    onSave: (LocalModelEntity) -> Unit
) {
    var name by remember { mutableStateOf(model.name) }
    var contextSize by remember { mutableIntStateOf(model.contextSize) }
    var threads by remember { mutableIntStateOf(model.threads) }
    var temperature by remember { mutableFloatStateOf(model.temperature) }
    var maxTokens by remember { mutableIntStateOf(model.maxTokens) }
    var useMlock by remember { mutableStateOf(model.useMlock) }
    var keepAlive by remember { mutableStateOf(model.keepAliveInBackground) }
    var templateOverride by remember { mutableStateOf(model.chatTemplateOverride) }
    var speedProfile by remember {
        mutableStateOf(
            runCatching { LocalSpeedProfile.valueOf(model.speedProfile) }.getOrDefault(LocalSpeedProfile.TURBO)
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Настройки модели") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Режим Турбо-ядра:",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LocalSpeedProfile.values().forEach { profile ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (speedProfile == profile) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { speedProfile = profile }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.label,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = if (speedProfile == profile) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (speedProfile == profile) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = profile.desc,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Контекст (n_ctx): $contextSize токенов (Анти-амнезия сжатия включена)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1024, 2048, 4096, 8192).forEach { ctx ->
                        OutlinedButton(
                            onClick = { contextSize = ctx },
                            colors = if (contextSize == ctx) ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ) else ButtonDefaults.outlinedButtonColors(),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("$ctx", fontSize = 11.sp)
                        }
                    }
                }

                Text(
                    text = "Потоки CPU (n_threads): $threads",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Slider(
                    value = threads.toFloat(),
                    onValueChange = { threads = it.toInt().coerceIn(1, maxCores.coerceAtLeast(2)) },
                    valueRange = 1f..maxCores.coerceAtLeast(2).toFloat()
                )

                Text(
                    text = String.format(Locale.US, "Температура: %.2f • Макс. токенов: %d", temperature, maxTokens),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Slider(
                    value = maxTokens.toFloat().coerceIn(32f, 2048f),
                    onValueChange = { maxTokens = it.toInt() },
                    valueRange = 32f..2048f
                )
                Text("Лимит ответа зависит от свободного контекста и профиля скорости.",
                    style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = temperature,
                    onValueChange = { temperature = it },
                    valueRange = 0f..1.5f
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Удерживать в RAM (Keep-Alive)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Фоновый сервис помогает удерживать модель в памяти",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = keepAlive, onCheckedChange = { keepAlive = it })
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Lock RAM (use_mlock)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Жёсткая фиксация страниц памяти (если ОЗУ достаточно)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = useMlock, onCheckedChange = { useMlock = it })
                }

                OutlinedTextField(
                    value = templateOverride,
                    onValueChange = { templateOverride = it },
                    label = { Text("Шаблон чата (пусто = авто из GGUF)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        model.copy(
                            name = name.trim().ifBlank { model.name },
                            contextSize = contextSize,
                            threads = threads,
                            temperature = temperature,
                            maxTokens = maxTokens,
                            useMlock = useMlock,
                            keepAliveInBackground = keepAlive,
                            chatTemplateOverride = templateOverride.trim(),
                            speedProfile = speedProfile.name
                        )
                    )
                }
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "размер неизвестен"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f ГБ", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f МБ", mb)
        else -> String.format(Locale.US, "%.0f КБ", kb)
    }
}

private fun LocalSpeedProfile.shortLabelOrName(): String = when (this) {
    LocalSpeedProfile.LOW_END_FAST -> "Слабый тел."
    LocalSpeedProfile.TURBO -> "Турбо"
    LocalSpeedProfile.BALANCED -> "Баланс"
    LocalSpeedProfile.QUALITY -> "Точность"
}
