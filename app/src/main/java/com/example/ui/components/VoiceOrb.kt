package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.VoiceOrbState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun VoiceOrbControl(
    orbState: VoiceOrbState,
    audioLevel: Float,
    onPrimaryTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "voice_orb_anim")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    val smoothedAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 350f),
        label = "audio_level"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    val activeRingColor = when (orbState) {
        VoiceOrbState.IDLE -> primaryColor
        VoiceOrbState.LISTENING -> secondaryColor
        VoiceOrbState.THINKING -> primaryColor
        VoiceOrbState.SPEAKING -> secondaryColor
        VoiceOrbState.LIVE_CONNECTING -> primaryColor
        VoiceOrbState.LIVE_ACTIVE -> secondaryColor
    }

    val cdListen = stringResource(R.string.cd_mic_listen)
    val cdStop = stringResource(R.string.cd_mic_stop)

    val statusTitleAm = when (orbState) {
        VoiceOrbState.IDLE -> "ለመናገር ይንኩ"
        VoiceOrbState.LISTENING -> "በማዳመጥ ላይ..."
        VoiceOrbState.THINKING -> "በማሰብ ላይ..."
        VoiceOrbState.SPEAKING -> "በመናገር ላይ..."
        VoiceOrbState.LIVE_CONNECTING -> "ቀጥታ ውይይት በመገናኘት ላይ..."
        VoiceOrbState.LIVE_ACTIVE -> "ቀጥታ ውይይት ክፍት ነው"
    }
    val statusSubEn = when (orbState) {
        VoiceOrbState.IDLE -> "Tap to speak in Amharic or English"
        VoiceOrbState.LISTENING -> "Listening • Tap again to finish"
        VoiceOrbState.THINKING -> "Understanding with Gemini AI"
        VoiceOrbState.SPEAKING -> "Speaking reply • Tap to interrupt"
        VoiceOrbState.LIVE_CONNECTING -> "Connecting to gemini-3.8-live..."
        VoiceOrbState.LIVE_ACTIVE -> "Gemini 3.8 Live • Speak freely or tap to end"
    }

    val buttonTag = if (orbState == VoiceOrbState.LISTENING || orbState == VoiceOrbState.LIVE_ACTIVE) {
        "stop_listen_button"
    } else {
        "mic_listen_button"
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(196.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = size.minDimension * 0.31f

                // Outer ambient radial halo
                val haloScale = when (orbState) {
                    VoiceOrbState.LISTENING -> 1.18f + smoothedAudio * 0.35f
                    VoiceOrbState.LIVE_ACTIVE -> 1.24f * pulse
                    VoiceOrbState.LIVE_CONNECTING -> 1.16f * pulse
                    VoiceOrbState.THINKING -> 1.15f * pulse
                    VoiceOrbState.SPEAKING -> 1.12f * pulse
                    VoiceOrbState.IDLE -> 1.04f * pulse
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            activeRingColor.copy(alpha = 0.28f),
                            activeRingColor.copy(alpha = 0.06f),
                            activeRingColor.copy(alpha = 0f)
                        ),
                        center = center,
                        radius = baseRadius * haloScale * 1.45f
                    ),
                    radius = baseRadius * haloScale * 1.45f,
                    center = center
                )

                // Acoustic wave spokes when active
                val barCount = 24
                for (i in 0 until barCount) {
                    val angleDeg = (i * (360f / barCount)) +
                        if (orbState == VoiceOrbState.THINKING || orbState == VoiceOrbState.LIVE_CONNECTING || orbState == VoiceOrbState.LIVE_ACTIVE) {
                            rotation
                        } else {
                            0f
                        }
                    val rad = angleDeg * (PI / 180.0)
                    val waveAmp = when (orbState) {
                        VoiceOrbState.LISTENING -> 8.dp.toPx() + (smoothedAudio * 26.dp.toPx()) *
                            (0.55f + 0.45f * sin(i * 1.3f + rotation * 0.08f))
                        VoiceOrbState.LIVE_ACTIVE -> 12.dp.toPx() + 16.dp.toPx() *
                            absSin(i * 1.1f + rotation * 0.07f)
                        VoiceOrbState.LIVE_CONNECTING,
                        VoiceOrbState.THINKING -> 10.dp.toPx() + 10.dp.toPx() *
                            sin(i * 0.8f + rotation * 0.05f)
                        VoiceOrbState.SPEAKING -> 12.dp.toPx() + 12.dp.toPx() *
                            absSin(i * 0.9f + rotation * 0.06f)
                        VoiceOrbState.IDLE -> 4.dp.toPx()
                    }
                    val startR = baseRadius + 8.dp.toPx()
                    val endR = startR + waveAmp
                    val start = Offset(
                        x = center.x + (startR * cos(rad)).toFloat(),
                        y = center.y + (startR * sin(rad)).toFloat()
                    )
                    val end = Offset(
                        x = center.x + (endR * cos(rad)).toFloat(),
                        y = center.y + (endR * sin(rad)).toFloat()
                    )
                    drawLine(
                        color = if (i % 2 == 0) activeRingColor.copy(alpha = 0.78f)
                        else primaryColor.copy(alpha = 0.55f),
                        start = start,
                        end = end,
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Crisp inner ring
                drawCircle(
                    color = activeRingColor.copy(alpha = 0.65f),
                    radius = baseRadius + 4.dp.toPx(),
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            val interactionSource = remember { MutableInteractionSource() }
            Surface(
                modifier = Modifier
                    .size(108.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .testTag(buttonTag)
                    .semantics {
                        contentDescription = if (orbState == VoiceOrbState.LISTENING || orbState == VoiceOrbState.LIVE_ACTIVE) {
                            cdStop
                        } else {
                            cdListen
                        }
                    }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true),
                        role = Role.Button,
                        onClick = onPrimaryTap
                    ),
                shape = CircleShape,
                color = when (orbState) {
                    VoiceOrbState.LISTENING -> tertiaryColor
                    VoiceOrbState.LIVE_ACTIVE -> secondaryColor
                    VoiceOrbState.LIVE_CONNECTING,
                    VoiceOrbState.THINKING -> MaterialTheme.colorScheme.primaryContainer
                    VoiceOrbState.SPEAKING -> secondaryColor
                    VoiceOrbState.IDLE -> primaryColor
                },
                tonalElevation = 8.dp,
                shadowElevation = 10.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = when (orbState) {
                                    VoiceOrbState.LISTENING -> listOf(
                                        tertiaryColor,
                                        tertiaryColor.copy(alpha = 0.82f)
                                    )
                                    VoiceOrbState.LIVE_ACTIVE -> listOf(
                                        secondaryColor,
                                        primaryColor.copy(alpha = 0.85f)
                                    )
                                    VoiceOrbState.SPEAKING -> listOf(
                                        secondaryColor,
                                        secondaryColor.copy(alpha = 0.85f)
                                    )
                                    VoiceOrbState.LIVE_CONNECTING,
                                    VoiceOrbState.THINKING -> listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.secondaryContainer
                                    )
                                    VoiceOrbState.IDLE -> listOf(
                                        primaryColor,
                                        primaryColor.copy(alpha = 0.86f)
                                    )
                                }
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val iconTint = when (orbState) {
                        VoiceOrbState.LISTENING -> MaterialTheme.colorScheme.onTertiary
                        VoiceOrbState.LIVE_CONNECTING,
                        VoiceOrbState.THINKING -> MaterialTheme.colorScheme.onPrimaryContainer
                        VoiceOrbState.LIVE_ACTIVE,
                        VoiceOrbState.SPEAKING -> MaterialTheme.colorScheme.onSecondary
                        VoiceOrbState.IDLE -> MaterialTheme.colorScheme.onPrimary
                    }
                    Icon(
                        imageVector = when (orbState) {
                            VoiceOrbState.IDLE -> Icons.Rounded.Mic
                            VoiceOrbState.LISTENING -> Icons.Rounded.Stop
                            VoiceOrbState.LIVE_CONNECTING,
                            VoiceOrbState.THINKING -> Icons.Rounded.GraphicEq
                            VoiceOrbState.SPEAKING -> Icons.Rounded.VolumeUp
                            VoiceOrbState.LIVE_ACTIVE -> Icons.Rounded.CallEnd
                        },
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(46.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = statusTitleAm,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Text(
            text = statusSubEn,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private fun absSin(x: Float): Float {
    val s = sin(x)
    return if (s < 0f) -s else s
}
