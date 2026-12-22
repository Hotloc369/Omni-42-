package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.viewmodel.OmniViewModel

data class CommandItem(
    val title: String,
    val phrase: String,
    val icon: ImageVector,
    val category: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommandsScreen(
    viewModel: OmniViewModel,
    onBack: () -> Unit,
    onSelectCommand: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val commands = listOf(
        CommandItem(
            "Пакет из 10 задач сразу",
            "1. Включи фонарик\n2. Установи громкость 60%\n3. Открой настройки\n4. Прокрути вниз\n5. Прокрути вверх\n6. Проверь батарею\n7. Поставь таймер на 5 минут\n8. Поставь будильник на 8:00\n9. Открой Telegram\n10. Напиши Привет!",
            Icons.Default.Checklist,
            "Пакет 10+"
        ),
        CommandItem("Написать текст в приложении", "Введи Привет, как дела?", Icons.Default.Edit, "Управление UI"),
        CommandItem("Нажать кнопку на экране", "Нажми Поиск", Icons.Default.TouchApp, "Управление UI"),
        CommandItem("Прокрутить экран вниз", "Прокрути вниз", Icons.Default.SwapVert, "Управление UI"),
        CommandItem("Что сейчас на экране?", "Что сейчас на экране?", Icons.Default.ScreenShare, "Зрение"),
        CommandItem("Включить фонарик", "Включи фонарик", Icons.Default.FlashlightOn, "Устройство"),
        CommandItem("Выключить фонарик", "Выключи фонарик", Icons.Default.FlashlightOn, "Устройство"),
        CommandItem("Открыть YouTube", "Открой YouTube", Icons.Default.PlayArrow, "Приложения"),
        CommandItem("Открыть Telegram", "Открой Telegram", Icons.Default.Send, "Приложения"),
        CommandItem("Запустить Камеру", "Открой камеру", Icons.Default.CameraAlt, "Приложения"),
        CommandItem("Поставить будильник", "Поставь будильник на 7:00", Icons.Default.Alarm, "Часы"),
        CommandItem("Запустить таймер", "Поставь таймер на 5 минут", Icons.Default.Timer, "Часы"),
        CommandItem("Максимальная громкость", "Громкость на максимум", Icons.Default.VolumeUp, "Звук"),
        CommandItem("Без звука", "Выключи звук", Icons.Default.VolumeUp, "Звук"),
        CommandItem("Уровень заряда батареи", "Сколько зарядки?", Icons.Default.BatteryChargingFull, "Система"),
        CommandItem("Открыть настройки", "Открой настройки", Icons.Default.Settings, "Система"),
        CommandItem("Поиск в интернете", "Найди в интернете последние новости", Icons.Default.Language, "Поиск")
    )

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 8.dp, vertical = 12.dp)
                    .testTag("commands_top_bar"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("commands_back_btn")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Назад",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Мои команды",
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { com.example.hub.RoutineCenter(viewModel) }
            item {
                Text(
                    text = "Нажмите на любую команду для быстрого запуска или произнесите её голосом:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }

            items(commands) { cmd ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable {
                            onSelectCommand(cmd.phrase)
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("command_card_${cmd.title}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = cmd.icon,
                            contentDescription = cmd.title,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = cmd.title,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "«${cmd.phrase}»",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = cmd.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
