package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ActionStatus
import com.example.ui.theme.OmniSuccessGreen

@Composable
fun ActionExecutionCard(
    title: String,
    statusText: String,
    iconKey: String,
    status: ActionStatus = ActionStatus.SUCCESS,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = true,
        enter = fadeIn() + slideInVertically()
    ) {
        val icon = getIconForKey(iconKey)

        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(16.dp)
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("action_execution_card_${title.lowercase()}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Icon container
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            // Text column
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Status indicator
            when (status) {
                ActionStatus.RUNNING -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                ActionStatus.SUCCESS, ActionStatus.IDLE -> {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Успешно",
                        tint = OmniSuccessGreen,
                        modifier = Modifier.size(24.dp)
                    )
                }
                ActionStatus.FAILED -> {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Ошибка",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun getIconForKey(key: String): ImageVector {
    val k = key.lowercase()
    return when {
        k.contains("flashlight") || k.contains("фонарик") -> Icons.Default.FlashlightOn
        k.contains("youtube") || k.contains("ютуб") -> Icons.Default.PlayArrow
        k.contains("alarm") || k.contains("будильник") -> Icons.Default.Alarm
        k.contains("timer") || k.contains("таймер") -> Icons.Default.Timer
        k.contains("volume") || k.contains("громкость") -> Icons.Default.VolumeUp
        k.contains("battery") || k.contains("батарея") -> Icons.Default.BatteryChargingFull
        k.contains("settings") || k.contains("настройки") -> Icons.Default.Settings
        k.contains("search") || k.contains("поиск") -> Icons.Default.Search
        k.contains("edit") || k.contains("type") -> Icons.Default.Edit
        k.contains("tap") || k.contains("click") -> Icons.Default.TouchApp
        k.contains("scroll") -> Icons.Default.SwapVert
        k.contains("nav") -> Icons.Default.TouchApp
        k.contains("screen") -> Icons.Default.ScreenShare
        k.contains("terminal") || k.contains("sh") || k.contains("sandbox_sh") -> Icons.Default.Terminal
        k.contains("code") || k.contains("js") -> Icons.Default.Code
        k.contains("file") || k.contains("folder") -> Icons.Default.Folder
        k.contains("wait") || k.contains("agent") -> Icons.Default.Schedule
        else -> Icons.Default.Apps
    }
}
