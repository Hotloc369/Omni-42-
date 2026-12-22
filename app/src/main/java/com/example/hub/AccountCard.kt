package com.example.hub

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.viewmodel.OmniViewModel

@Composable
fun AccountCard(vm: OmniViewModel) {
    val cfg by vm.aiConfig.collectAsState()
    val status by vm.loginStatus.collectAsState()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Аккаунт OpenRouter", style = MaterialTheme.typography.titleMedium)
            Text(when {
                status.isNotBlank() -> status
                cfg.usingAccount && cfg.apiKey.isEmpty() -> "Ключ недоступен. Отключите аккаунт и войдите заново."
                cfg.usingAccount -> "Подключён · " + cfg.model
                cfg.hasAccount -> "Сохранён на телефоне. Сейчас выбран другой способ подключения."
                else -> "Вход через браузер без ручного ввода ключа. Стартовая модель — openrouter/free. Другие модели могут расходовать баланс."
            }, style = MaterialTheme.typography.bodyMedium)
            if (status == "Ожидаю входа в браузере…") {
                OutlinedButton(onClick = vm::cancelLogin) { Text("Отменить вход") }
            } else if (cfg.hasAccount) {
                if (!cfg.usingAccount) Button(onClick = vm::activateAccount) { Text("Использовать аккаунт") }
                TextButton(onClick = vm::logout) { Text("Отключить на телефоне") }
                Text("Для отзыва доступа удалите ключ Omni на openrouter.ai/settings/keys.",
                    style = MaterialTheme.typography.bodySmall)
            } else Button(onClick = vm::login) { Text("Подключить аккаунт") }
            MoreAccounts()
        }
    }
    Spacer(Modifier.height(18.dp))
}
