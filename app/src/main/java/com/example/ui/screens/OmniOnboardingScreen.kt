package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun OmniOnboardingScreen(
    onOpenAiSetup: () -> Unit,
    onFinishOffline: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Icon(
                Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(18.dp)
            )
        }
        Text(
            "Добро пожаловать в Omni",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Один помощник для общения с ИИ, управления телефоном, агентов и автоматизации. Давайте сначала познакомимся с возможностями и настройками.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OnboardingCard(
            icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
            title = "ИИ и модели",
            description = "Подключите своего провайдера в настройках Omni или используйте локальную модель. Buddy поддерживает агентные подключения, Orbit — дополнительные режимы и провайдеры."
        )
        OnboardingCard(
            icon = { Icon(Icons.Default.Extension, contentDescription = null) },
            title = "Инструменты в одном приложении",
            description = "Функции устройств, агенты Buddy и инструменты Orbit доступны из Центра Omni. Истории и учётные записи модулей сохраняются отдельно."
        )
        OnboardingCard(
            icon = { Icon(Icons.Default.Security, contentDescription = null) },
            title = "Вы управляете доступом",
            description = "Разрешения на экран, спецвозможности, микрофон и показ поверх приложений выдаются Android отдельно. Включайте только те возможности, которыми собираетесь пользоваться."
        )

        Text("Необходимые разрешения можно включить сейчас или позже в настройках Android.",
            style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                modifier = Modifier.weight(1f)
            ) { Text("Спецвозможности") }
            OutlinedButton(
                onClick = {
                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    } else {
                        Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)
                    }
                    context.startActivity(intent)
                },
                modifier = Modifier.weight(1f)
            ) { Text("Плавающая кнопка") }
        }

        Button(onClick = onOpenAiSetup, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Tune, contentDescription = null)
            Text("  Настроить ИИ")
        }
        OutlinedButton(onClick = onFinishOffline, modifier = Modifier.fillMaxWidth()) {
            Text("Завершить ознакомление")
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun OnboardingCard(
    icon: @Composable () -> Unit,
    title: String,
    description: String
) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
                androidx.compose.foundation.layout.Box(Modifier.padding(10.dp)) { icon() }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(description, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
