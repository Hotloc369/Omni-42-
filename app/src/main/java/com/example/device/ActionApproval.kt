package com.example.device

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.data.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class ActionDeclined(val reason: String) : CancellationException(reason)

class ActionApproval {
    class Request(val actions: List<DeviceAction>) {
        internal val answer = CompletableDeferred<Boolean>()
    }
    private val current = MutableStateFlow<Request?>(null)
    val pending = current.asStateFlow()

    suspend fun check(actions: List<DeviceAction>) {
        if (actions.isEmpty()) return
        if (actions.size > 25 || actions.sumOf { it.detail.length.toLong() + it.title.length } > 12000L)
            throw ActionDeclined("Слишком большой запрос. Разделите его на части.")
        val request = Request(actions.toList())
        if (!current.compareAndSet(null, request)) throw ActionDeclined("Уже ожидается подтверждение.")
        try {
            if (withTimeoutOrNull(60000L) { request.answer.await() } != true)
                throw ActionDeclined("Действия отменены.")
        } finally {
            current.compareAndSet(request, null)
        }
    }
}

@Composable
fun ApprovalDialog(approval: ActionApproval) {
    val pending by approval.pending.collectAsState()
    val request = pending ?: return
    key(request) {
        AlertDialog(
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            onDismissRequest = { request.answer.complete(false) },
            title = { Text("Разрешить действия?") },
            text = {
                Text(request.actions.mapIndexed { i, a ->
                    (i + 1).toString() + ". " + a.title + " (" + a.type.name + ")\n" + a.detail
                }.joinToString("\n\n"), modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()))
            },
            confirmButton = { Button(onClick = { request.answer.complete(true) }) { Text("Выполнить") } },
            dismissButton = { TextButton(onClick = { request.answer.complete(false) }) { Text("Отмена") } }
        )
    }
}
