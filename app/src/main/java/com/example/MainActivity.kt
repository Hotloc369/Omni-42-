package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.components.DrawerContent
import com.example.ui.overlay.AssistantOverlayActivity
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CommandsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.OmniTheme
import com.example.ui.viewmodel.OmniViewModel
import kotlinx.coroutines.launch

import com.example.ui.screens.LocalModelsScreen
import com.example.ui.screens.OmniOnboardingScreen
import com.example.ui.screens.SandboxScreen

enum class Screen {
    ONBOARDING,
    CENTER,
    CHAT,
    SETTINGS,
    COMMANDS,
    LOCAL_MODELS,
    SANDBOX
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: OmniViewModel = viewModel()
            val aiConfig by viewModel.aiConfig.collectAsState()
            LaunchedEffect(Unit) {
                val chatId = intent.getLongExtra("openConversation", -1L)
                if (chatId > 0 && viewModel.chats.value.any { it.id == chatId }) viewModel.selectChat(chatId)
                else if (chatId > 0) viewModel.openExisting(chatId)
                intent.removeExtra("openConversation")
            }

            OmniTheme(themeMode = aiConfig.themeMode) {
                com.example.device.ApprovalDialog(viewModel.deviceCommander.approval)
                OmniApp(
                    viewModel = viewModel,
                    connections = intent.getBooleanExtra("connections", false),
                    onLaunchVoiceAssistantOverlay = {
                        val intent = Intent(this@MainActivity, AssistantOverlayActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        startActivity(intent)
                    }
                )
            }
        }
    }
}

@Composable
fun OmniApp(
    viewModel: OmniViewModel,
    connections: Boolean = false,
    onLaunchVoiceAssistantOverlay: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val chats by viewModel.chats.collectAsState()
    val activeChatId by viewModel.activeChatId.collectAsState()
    val aiConfig by viewModel.aiConfig.collectAsState()

    val context = androidx.compose.ui.platform.LocalContext.current
    val onboardingPrefs = remember(context) {
        context.getSharedPreferences("omni_first_run", android.content.Context.MODE_PRIVATE)
    }
    var onboardingComplete by remember {
        mutableStateOf(onboardingPrefs.getBoolean("complete", false))
    }
    var currentScreen by remember {
        mutableStateOf(
            when {
                !onboardingComplete -> Screen.ONBOARDING
                connections -> Screen.SETTINGS
                else -> Screen.CHAT
            }
        )
    }
    LaunchedEffect(viewModel) {
        viewModel.toastEvent.collect { msg ->
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(aiConfig.floatingOverlayEnabled) {
        if (aiConfig.floatingOverlayEnabled) {
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.M || android.provider.Settings.canDrawOverlays(context)) {
                com.example.service.OmniOverlayService.start(context)
            }
        }
    }

    // Handle back button
    BackHandler(enabled = drawerState.isOpen || currentScreen != Screen.CHAT) {
        if (drawerState.isOpen) {
            coroutineScope.launch { drawerState.close() }
        } else if (currentScreen == Screen.ONBOARDING) {
            // Keep first-run setup in control until the user explicitly finishes it.
        } else if (currentScreen != Screen.CHAT) {
            currentScreen = if (currentScreen == Screen.SETTINGS && !onboardingComplete) {
                Screen.ONBOARDING
            } else {
                Screen.CHAT
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = currentScreen != Screen.ONBOARDING,
        drawerContent = {
            DrawerContent(
                chats = chats,
                activeChatId = activeChatId,
                aiConfig = aiConfig,
                onSelectChat = { chatId ->
                    viewModel.selectChat(chatId)
                    currentScreen = Screen.CHAT
                    coroutineScope.launch { drawerState.close() }
                },
                onOpenCenter = {
                    currentScreen = Screen.CENTER
                    coroutineScope.launch { drawerState.close() }
                },
                onOpenCommands = {
                    currentScreen = Screen.COMMANDS
                    coroutineScope.launch { drawerState.close() }
                },
                onOpenLocalModels = {
                    currentScreen = Screen.LOCAL_MODELS
                    coroutineScope.launch { drawerState.close() }
                },
                onOpenSandbox = {
                    currentScreen = Screen.SANDBOX
                    coroutineScope.launch { drawerState.close() }
                },
                onOpenVoiceAssistant = {
                    coroutineScope.launch { drawerState.close() }
                    onLaunchVoiceAssistantOverlay()
                },
                onOpenSettings = {
                    currentScreen = Screen.SETTINGS
                    coroutineScope.launch { drawerState.close() }
                },
                onDeleteChat = { chat ->
                    viewModel.deleteChat(chat)
                }
            )
        }
    ) {
        Scaffold(
            bottomBar = {
                if (currentScreen != Screen.ONBOARDING) {
                // Bottom Assistant Trigger Handle (Google Assistant style gesture pill)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(bottom = 6.dp)
                        .clickable { onLaunchVoiceAssistantOverlay() }
                        .testTag("google_assistant_bottom_handle"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(72.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f))
                    )
                }
                }
            },
            modifier = Modifier.fillMaxSize()
        ) { innerPadding ->
            when (currentScreen) {
                Screen.ONBOARDING -> OmniOnboardingScreen(
                    onOpenAiSetup = { currentScreen = Screen.SETTINGS },
                    onFinishOffline = {
                        onboardingPrefs.edit().putBoolean("complete", true).apply()
                        onboardingComplete = true
                        currentScreen = Screen.CENTER
                    },
                    modifier = Modifier.padding(innerPadding)
                )
                Screen.CENTER -> com.example.hub.Center(Modifier.padding(innerPadding), viewModel) { currentScreen = it }
                Screen.CHAT -> {
                    ChatScreen(
                        viewModel = viewModel,
                        onOpenDrawer = {
                            coroutineScope.launch { drawerState.open() }
                        },
                        onOpenVoiceAssistant = onLaunchVoiceAssistantOverlay,
                        onOpenLocalModels = { currentScreen = Screen.LOCAL_MODELS },
                        onOpenSandbox = { currentScreen = Screen.SANDBOX },
                        modifier = Modifier.padding(innerPadding)
                    )
                }

                Screen.SETTINGS -> {
                    SettingsScreen(
                        viewModel = viewModel,
                        onBack = { currentScreen = if (onboardingComplete) Screen.CHAT else Screen.ONBOARDING },
                        onOpenLocalModels = { currentScreen = Screen.LOCAL_MODELS },
                        modifier = Modifier.padding(innerPadding)
                    )
                }

                Screen.COMMANDS -> {
                    CommandsScreen(
                        viewModel = viewModel,
                        onBack = { currentScreen = Screen.CHAT },
                        onSelectCommand = { commandText ->
                            currentScreen = Screen.CHAT
                            viewModel.sendUserMessage(commandText)
                        },
                        modifier = Modifier.padding(innerPadding)
                    )
                }

                Screen.LOCAL_MODELS -> {
                    LocalModelsScreen(
                        viewModel = viewModel,
                        onBack = { currentScreen = Screen.CHAT },
                        onOpenChatWithLocal = { viewModel.openLoadedModelChat { currentScreen = Screen.CHAT } },
                        modifier = Modifier.padding(innerPadding)
                    )
                }

                Screen.SANDBOX -> {
                    SandboxScreen(
                        viewModel = viewModel,
                        onBack = { currentScreen = Screen.CHAT },
                        onSendToChat = { prompt ->
                            currentScreen = Screen.CHAT
                            viewModel.sendUserMessage(prompt)
                        },
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}
