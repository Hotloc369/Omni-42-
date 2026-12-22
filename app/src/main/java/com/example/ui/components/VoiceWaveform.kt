package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.OmniAccentBlue
import com.example.ui.theme.OmniAccentCyan
import com.example.ui.theme.OmniAccentPurple
import kotlin.math.sin

@Composable
fun VoiceWaveform(
    isListening: Boolean,
    audioRms: Float = 0f,
    modifier: Modifier = Modifier,
    size: Dp = 80.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave_anim")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = this.size.width
            val height = this.size.height
            val centerY = height / 2f
            val baseAmp = if (isListening) (height * 0.28f * (0.4f + audioRms * 0.6f) * pulse) else (height * 0.08f)

            // Outer glow circle if listening
            if (isListening) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            OmniAccentCyan.copy(alpha = 0.25f),
                            OmniAccentPurple.copy(alpha = 0.05f),
                            Color.Transparent
                        ),
                        center = Offset(width / 2f, centerY),
                        radius = (width / 2f) * pulse
                    )
                )
            }

            // Draw 3 organic sine waves overlapping like Siri / Omni
            val waveCount = 3
            val colors = listOf(
                OmniAccentCyan,
                OmniAccentBlue,
                OmniAccentPurple
            )

            for (w in 0 until waveCount) {
                val path = Path()
                val waveOffset = (w * Math.PI / 2f).toFloat()
                val freq = 2.0f + w * 0.5f
                val amp = baseAmp * (1f - w * 0.2f)

                path.moveTo(0f, centerY)
                val step = 4f
                var x = 0f
                while (x <= width) {
                    val normX = (x / width)
                    // Envelope window (fade out at edges)
                    val envelope = sin(normX * Math.PI).toFloat()
                    val y = centerY + sin(normX * freq * 3.14159f + phase + waveOffset) * amp * envelope
                    path.lineTo(x, y.toFloat())
                    x += step
                }

                drawPath(
                    path = path,
                    color = colors[w].copy(alpha = if (isListening) 0.85f else 0.4f),
                    style = Stroke(
                        width = if (isListening) 3.5f else 2f,
                        cap = StrokeCap.Round
                    )
                )
            }
        }
    }
}
