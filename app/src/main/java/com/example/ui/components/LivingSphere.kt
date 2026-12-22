package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OmniBlack

/**
 * LivingSphere: A compact, organic, glowing breathing animated sphere ("живая сфера")
 * representing the Omni voice assistant.
 *
 * Features:
 * - Fluid breathing idle animation with multi-layered neon aura.
 * - Reactive audio-waves and pulsing rings when listening or speaking.
 * - Tap to morph/expand into bottom sheet or trigger voice interaction.
 */
@Composable
fun LivingSphere(
    isListening: Boolean,
    audioRms: Float = 0f,
    modifier: Modifier = Modifier,
    size: Dp = 68.dp,
    statusText: String? = null,
    onClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "living_sphere_anim")

    // Breathing pulse scale
    val breathingScale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isListening) 900 else 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sphere_breath"
    )

    // Outer glow pulse
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isListening) 700 else 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sphere_glow"
    )

    // Continuous rotation for radiant colors
    val rotationAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isListening) 4000 else 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sphere_rotation"
    )

    // Sound wave RMS factor
    val dynamicRms = if (isListening) (audioRms.coerceIn(0f, 10f) / 10f) else 0f
    val dynamicScale = breathingScale * (1f + dynamicRms * 0.25f)

    Column(
        modifier = modifier.testTag("living_sphere_container"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Status capsule pill (if text provided)
        if (!statusText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1C1C1E).copy(alpha = 0.92f))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp
                    ),
                    color = if (isListening) Color(0xFF38BDF8) else Color(0xFFE2E8F0),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // The living sphere itself
        Box(
            modifier = Modifier
                .size(size)
                .scale(dynamicScale)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                )
                .testTag("living_sphere_orb"),
            contentAlignment = Alignment.Center
        ) {
            // Canvas for multi-layer glowing rings & reactive aura
            Canvas(modifier = Modifier.size(size)) {
                val centerOffset = Offset(this.size.width / 2f, this.size.height / 2f)
                val baseRadius = this.size.width / 2f

                // 1. Outermost soft aura ring
                val outerColors = listOf(
                    Color(0xFF00F0FF).copy(alpha = 0.25f * glowAlpha),
                    Color(0xFF8B5CF6).copy(alpha = 0.35f * glowAlpha),
                    Color(0xFF3B82F6).copy(alpha = 0.20f * glowAlpha),
                    Color.Transparent
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = outerColors,
                        center = centerOffset,
                        radius = baseRadius * 1.35f
                    ),
                    radius = baseRadius * 1.35f,
                    center = centerOffset
                )

                // 2. Middle vibrant ring with subtle stroke
                val ringBrush = Brush.sweepGradient(
                    colors = listOf(
                        Color(0xFF00F5FF),
                        Color(0xFF8B5CF6),
                        Color(0xFF3B82F6),
                        Color(0xFF06B6D4),
                        Color(0xFF00F5FF)
                    ),
                    center = centerOffset
                )

                drawCircle(
                    brush = ringBrush,
                    radius = baseRadius - 1.5f,
                    center = centerOffset,
                    style = Stroke(width = if (isListening) 3.5f else 2.2f)
                )

                // 3. Audio reactive ripple if speaking
                if (dynamicRms > 0.05f) {
                    drawCircle(
                        color = Color(0xFF38BDF8).copy(alpha = dynamicRms.coerceAtMost(0.6f)),
                        radius = baseRadius * (1f + dynamicRms * 0.3f),
                        center = centerOffset,
                        style = Stroke(width = 2f)
                    )
                }

                // 4. Inner core gradient: pure dark OLED core with inner specular glow
                val coreBrush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF1E1E28),
                        Color(0xFF0D0D12),
                        OmniBlack
                    ),
                    center = Offset(centerOffset.x * 0.85f, centerOffset.y * 0.75f),
                    radius = baseRadius
                )
                drawCircle(
                    brush = coreBrush,
                    radius = baseRadius - 3f,
                    center = centerOffset
                )
            }

            // Interior living element: compact voice waveform inside sphere core
            VoiceWaveform(
                isListening = isListening,
                audioRms = audioRms,
                size = size * 0.65f
            )
        }
    }
}
