package com.speakup.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.speakup.app.R
import com.speakup.app.domain.model.DrillItem
import com.speakup.app.domain.model.TaskType

private data class TaskVisualMeta(
    val titleRes: Int,
    val icon: ImageVector,
    val timedSeconds: Int? = null
)

private fun TaskType.visualMeta(): TaskVisualMeta = when (this) {
    TaskType.REPEAT_AFTER_ME -> TaskVisualMeta(R.string.task_repeat_after_me, Icons.Rounded.RecordVoiceOver)
    TaskType.SENTENCE_TRANSFORM -> TaskVisualMeta(R.string.task_sentence_transform, Icons.Rounded.SwapHoriz)
    TaskType.QUICK_QA -> TaskVisualMeta(R.string.task_quick_qa, Icons.Rounded.QuestionAnswer)
    TaskType.PICTURE_DESCRIBE -> TaskVisualMeta(R.string.task_picture_describe, Icons.Rounded.Image, timedSeconds = 60)
    TaskType.ROLE_PLAY -> TaskVisualMeta(R.string.task_role_play, Icons.Rounded.ChatBubbleOutline)
    TaskType.STORYTELLING -> TaskVisualMeta(R.string.task_storytelling, Icons.Rounded.AutoStories)
    TaskType.DEBATE -> TaskVisualMeta(R.string.task_debate, Icons.Rounded.Forum)
    TaskType.ONE_MINUTE_CHALLENGE -> TaskVisualMeta(R.string.task_one_minute, Icons.Rounded.Timer, timedSeconds = 60)
    TaskType.FIX_THE_MISTAKE -> TaskVisualMeta(R.string.task_fix_mistake, Icons.Rounded.Build)
}

@Composable
fun TaskPromptCard(
    drill: DrillItem,
    remainingSeconds: Int? = null,
    modifier: Modifier = Modifier
) {
    val meta = drill.taskType.visualMeta()

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(
                    onClick = {},
                    leadingIcon = {
                        Icon(imageVector = meta.icon, contentDescription = null)
                    },
                    label = {
                        Text(text = stringResource(meta.titleRes))
                    }
                )
                val timerValue = remainingSeconds ?: meta.timedSeconds
                if (timerValue != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.task_timer_seconds, timerValue),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = drill.targetPattern,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = drill.prompt,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (!drill.wrongSentence.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = stringResource(R.string.task_wrong_sentence_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = drill.wrongSentence,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            if (!drill.picturePromptCaption.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = drill.picturePromptCaption,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            if (drill.hint.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.task_hint_label, drill.hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
