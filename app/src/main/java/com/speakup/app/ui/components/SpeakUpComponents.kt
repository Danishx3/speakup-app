package com.speakup.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.speakup.app.R
import com.speakup.app.domain.model.ChatMessage
import com.speakup.app.domain.model.PronunciationWordScore
import com.speakup.app.domain.model.SessionStep
import com.speakup.app.domain.model.VoiceError
import com.speakup.app.ui.theme.GentleAmberLight
import com.speakup.app.ui.theme.GentleAmberOnLight
import com.speakup.app.ui.theme.PronunciationAlertRed
import com.speakup.app.ui.theme.SuccessGreenLight
import com.speakup.app.ui.theme.SuccessGreenOnLight

@Composable
fun SpeakUpMicButton(
    isRecording: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonLabel: String? = null,
    amplitude: Float = 0.5f,
    enabled: Boolean = true
) {
    val transition = rememberInfiniteTransition(label = "micPulse")
    val pulseScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (isRecording) 1.18f + (amplitude.coerceIn(0f, 1f) * 0.28f) else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        if (isRecording) {
            AnimatedWaveformBar(
                amplitude = amplitude,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(96.dp)
        ) {
            if (isRecording) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f))
                )
            }
            FilledIconButton(
                onClick = onClick,
                enabled = enabled,
                modifier = Modifier.size(72.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (isRecording) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = buttonLabel ?: stringResource(
                        if (isRecording) R.string.mic_tap_to_stop else R.string.mic_tap_to_speak
                    ),
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = buttonLabel ?: stringResource(
                if (isRecording) R.string.mic_listening else R.string.mic_tap_to_speak
            ),
            style = MaterialTheme.typography.labelLarge,
            color = if (isRecording) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
fun AnimatedWaveformBar(
    amplitude: Float = 0.6f,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val boost = 0.45f + (amplitude.coerceIn(0f, 1f) * 0.55f)
    val barMultipliers = List(7) { idx ->
        transition.animateFloat(
            initialValue = 0.2f,
            targetValue = boost,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 320 + (idx % 3) * 120),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar$idx"
        )
    }
    Row(
        modifier = modifier.height(28.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        barMultipliers.forEach { state ->
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height((8 + 20 * state.value).dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.secondary)
            )
        }
    }
}

@Composable
fun SessionProgressBar(
    currentStep: SessionStep,
    modifier: Modifier = Modifier
) {
    val stepTitle = when (currentStep) {
        SessionStep.WARM_UP -> stringResource(R.string.session_step_1)
        SessionStep.PATTERN_INTRO -> stringResource(R.string.session_step_2)
        SessionStep.CONTROLLED_DRILL -> stringResource(R.string.session_step_3)
        SessionStep.ROLE_PLAY -> stringResource(R.string.session_step_4)
        SessionStep.FEEDBACK_REPORT -> stringResource(R.string.session_step_5)
        SessionStep.REVIEW -> stringResource(R.string.session_step_6)
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.session_step_progress, currentStep.stepNumber, stepTitle),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SessionStep.entries.forEach { step ->
                val active = step.stepNumber <= currentStep.stepNumber
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                )
            }
        }
    }
}

@Composable
fun ScoreRing(
    score: Int,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 128.dp
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val accentColor = MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val ringColor = if (score >= 80) accentColor else primaryColor

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size)
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokeWidth = 12.dp.toPx()
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = (score.coerceIn(0, 100) / 100f) * 360f,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun EncouragingFeedbackBanner(
    isCorrect: Boolean,
    correctedSentence: String,
    tip: String,
    modifier: Modifier = Modifier
) {
    val containerColor = if (isCorrect) SuccessGreenLight else GentleAmberLight
    val contentColor = if (isCorrect) SuccessGreenOnLight else GentleAmberOnLight
    val title = stringResource(if (isCorrect) R.string.drill_great_title else R.string.drill_almost_title)

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isCorrect) Icons.Rounded.CheckCircle else Icons.Rounded.Lightbulb,
                    contentDescription = null,
                    tint = contentColor
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = contentColor,
                    fontWeight = FontWeight.Bold
                )
            }
            if (correctedSentence.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = correctedSentence,
                    style = MaterialTheme.typography.bodyLarge,
                    color = contentColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (tip.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = tip,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor
                )
            }
        }
    }
}

@Composable
fun TranscriptBubble(
    message: ChatMessage,
    modifier: Modifier = Modifier
) {
    val alignment = if (message.isLearner) Alignment.End else Alignment.Start
    val bgColor = when {
        message.isHint -> MaterialTheme.colorScheme.secondaryContainer
        message.isLearner -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surface
    }
    val textColor = when {
        message.isHint -> MaterialTheme.colorScheme.onSecondaryContainer
        message.isLearner -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Surface(
            color = bgColor,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (message.isLearner) 18.dp else 4.dp,
                bottomEnd = if (message.isLearner) 4.dp else 18.dp
            ),
            tonalElevation = if (message.isLearner) 0.dp else 2.dp
        ) {
            Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (message.wordScores.isEmpty()) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor
                    )
                } else {
                    PronunciationAnnotatedText(
                        wordScores = message.wordScores,
                        defaultColor = textColor
                    )
                }
            }
        }
    }
}

@Composable
fun PronunciationAnnotatedText(
    wordScores: List<PronunciationWordScore>,
    defaultColor: Color
) {
    val annotated = buildAnnotatedString {
        wordScores.forEachIndexed { index, item ->
            if (index > 0) append(" ")
            if (item.needsAttention) {
                withStyle(
                    SpanStyle(
                        color = PronunciationAlertRed,
                        fontWeight = FontWeight.Bold,
                        textDecoration = TextDecoration.Underline
                    )
                ) {
                    append(item.word)
                }
            } else {
                withStyle(SpanStyle(color = defaultColor)) {
                    append(item.word)
                }
            }
        }
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyLarge
    )
}

@Composable
fun VoiceErrorBanner(
    error: VoiceError,
    modifier: Modifier = Modifier
) {
    val message = when (error) {
        VoiceError.NoInternet -> stringResource(R.string.error_no_internet)
        VoiceError.MicPermissionDenied -> stringResource(R.string.error_mic_permission)
        VoiceError.EmptyAudio -> stringResource(R.string.error_empty_audio)
        VoiceError.NoisyOrUnclearAudio -> stringResource(R.string.error_noisy_audio)
        VoiceError.DailyQuotaReached -> stringResource(R.string.error_daily_quota)
        is VoiceError.Server -> error.message.ifBlank { stringResource(R.string.error_generic_voice) }
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Lightbulb,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}
