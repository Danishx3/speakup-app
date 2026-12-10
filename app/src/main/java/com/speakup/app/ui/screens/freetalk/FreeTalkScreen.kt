package com.speakup.app.ui.screens.freetalk

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.speakup.app.R
import com.speakup.app.data.audio.RecordingResult
import com.speakup.app.data.audio.VoiceAudioRecorder
import com.speakup.app.data.seed.CurriculumSeedData
import com.speakup.app.domain.model.ChatMessage
import com.speakup.app.domain.model.ConversationContext
import com.speakup.app.domain.model.ReviewCard
import com.speakup.app.domain.model.VoiceError
import com.speakup.app.domain.model.VoicePipelineEvent
import com.speakup.app.domain.repository.ReviewRepository
import com.speakup.app.domain.repository.UserPreferencesRepository
import com.speakup.app.domain.repository.VoicePipelineRepository
import com.speakup.app.ui.components.EncouragingFeedbackBanner
import com.speakup.app.ui.components.SpeakUpMicButton
import com.speakup.app.ui.components.TranscriptBubble
import com.speakup.app.ui.components.VoiceErrorBanner
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FreeTalkUiState(
    val topics: List<Pair<String, String>> = CurriculumSeedData.freeTalkTopics,
    val selectedTopicIndex: Int = 0,
    val customTopic: String? = null,
    val autoSilenceMode: Boolean = false,
    val teachMistakes: Boolean = true,
    val latestGrammarTip: VoicePipelineEvent.GrammarTip? = null,
    val tipSavedToReview: Boolean = false,
    val isRecording: Boolean = false,
    val isProcessing: Boolean = false,
    val voiceError: VoiceError? = null,
    val messages: List<ChatMessage> = listOf(
        ChatMessage(
            id = "ft-0",
            isLearner = false,
            text = "Hey! Let's chat over a virtual coffee. How has your week been going so far?",
            timestampMs = System.currentTimeMillis()
        )
    )
)

@HiltViewModel
class FreeTalkViewModel @Inject constructor(
    private val audioRecorder: VoiceAudioRecorder,
    private val voicePipeline: VoicePipelineRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val reviewRepository: ReviewRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(FreeTalkUiState())
    val uiState: StateFlow<FreeTalkUiState> = _uiState.asStateFlow()

    val amplitude: StateFlow<Float> = audioRecorder.amplitude

    fun hasMicPermission(): Boolean = audioRecorder.hasMicPermission()

    fun onMicPermissionDenied() {
        _uiState.value = _uiState.value.copy(voiceError = VoiceError.MicPermissionDenied)
    }

    fun selectTopic(index: Int) {
        val topic = _uiState.value.topics.getOrNull(index) ?: return
        viewModelScope.launch { voicePipeline.stopPlayback() }
        _uiState.value = _uiState.value.copy(
            selectedTopicIndex = index,
            customTopic = null,
            latestGrammarTip = null,
            tipSavedToReview = false,
            isRecording = false,
            isProcessing = false,
            voiceError = null,
            messages = listOf(
                ChatMessage(
                    id = "ft-topic-$index",
                    isLearner = false,
                    text = "Great choice: ${topic.first}! ${topic.second} What are your thoughts?",
                    timestampMs = System.currentTimeMillis()
                )
            )
        )
    }

    fun startCustomTopic(topicText: String) {
        val cleaned = topicText.trim()
        if (cleaned.isBlank()) return
        viewModelScope.launch { voicePipeline.stopPlayback() }
        _uiState.value = _uiState.value.copy(
            customTopic = cleaned,
            latestGrammarTip = null,
            tipSavedToReview = false,
            isRecording = false,
            isProcessing = false,
            voiceError = null,
            messages = listOf(
                ChatMessage(
                    id = "ft-custom-${System.currentTimeMillis()}",
                    isLearner = false,
                    text = "Awesome, let's talk about \"$cleaned\"! What's on your mind first?",
                    timestampMs = System.currentTimeMillis()
                )
            )
        )
    }

    fun toggleAutoSilenceMode(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(autoSilenceMode = enabled)
    }

    fun toggleTeachMistakes(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(teachMistakes = enabled)
    }

    fun hearCorrectedTip(sentence: String) {
        viewModelScope.launch {
            val profile = preferencesRepository.userProfile.first()
            voicePipeline.speakText(sentence, profile.accent, profile.speechSpeed)
        }
    }

    fun saveLatestTipToReview() {
        val tip = _uiState.value.latestGrammarTip ?: return
        viewModelScope.launch {
            val card = ReviewCard(
                id = "ft-card-${System.currentTimeMillis()}",
                originalSentence = tip.original,
                correctedSentence = tip.corrected,
                explanation = tip.tip,
                errorType = tip.errorType,
                intervalDays = 1,
                nextReviewAtMs = System.currentTimeMillis()
            )
            reviewRepository.saveCards(listOf(card))
            _uiState.value = _uiState.value.copy(tipSavedToReview = true)
        }
    }

    fun requestHint() {
        val hintMsg = ChatMessage(
            id = "ft-hint-${System.currentTimeMillis()}",
            isLearner = false,
            text = "Starter phrase: \"Honestly, what surprised me most was…\"",
            timestampMs = System.currentTimeMillis(),
            isHint = true
        )
        _uiState.value = _uiState.value.copy(messages = _uiState.value.messages + hintMsg)
    }

    fun toggleRecording() {
        val cur = _uiState.value
        if (cur.isProcessing) return

        if (!cur.isRecording) {
            viewModelScope.launch { voicePipeline.stopPlayback() }
            val started = audioRecorder.startRecording(
                autoSilenceDetect = cur.autoSilenceMode,
                onSilenceDetected = { stopAndProcessTurn() }
            )
            if (!started) {
                _uiState.value = cur.copy(voiceError = VoiceError.MicPermissionDenied)
            } else {
                _uiState.value = cur.copy(isRecording = true, voiceError = null)
            }
        } else {
            stopAndProcessTurn()
        }
    }

    private fun stopAndProcessTurn() {
        if (!_uiState.value.isRecording) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRecording = false)
            when (val rec = audioRecorder.stopRecording()) {
                RecordingResult.PermissionDenied -> {
                    _uiState.value = _uiState.value.copy(voiceError = VoiceError.MicPermissionDenied)
                }
                RecordingResult.EmptyOrTooShort -> {
                    _uiState.value = _uiState.value.copy(voiceError = VoiceError.EmptyAudio)
                }
                is RecordingResult.Error -> {
                    _uiState.value = _uiState.value.copy(voiceError = VoiceError.Server(rec.message))
                }
                is RecordingResult.Success -> {
                    processRecordedAudio(rec.wavFile, (rec.durationMs / 1000L).toInt().coerceAtLeast(3))
                }
            }
        }
    }

    private suspend fun processRecordedAudio(wavFile: java.io.File, spokenSeconds: Int) {
        _uiState.value = _uiState.value.copy(
            isProcessing = true,
            voiceError = null,
            latestGrammarTip = null,
            tipSavedToReview = false
        )
        val profile = preferencesRepository.userProfile.first()
        val activeSituation = _uiState.value.customTopic
            ?: _uiState.value.topics[_uiState.value.selectedTopicIndex].let { "${it.first}: ${it.second}" }
        val context = ConversationContext(
            level = profile.currentLevel,
            patterns = listOf("Natural follow-up questions", "Connecting ideas smoothly"),
            character = "Alex",
            characterPersonality = "Warm, attentive friend and supportive English coach",
            situation = activeSituation,
            learnerGoal = "Have an open, natural conversation and learn from mistakes",
            maxTurns = 12,
            accent = profile.accent,
            speed = profile.speechSpeed,
            mode = if (_uiState.value.teachMistakes) "freetalk" else "roleplay"
        )

        val historySnapshot = _uiState.value.messages
        val streamingId = "ft-t-${System.currentTimeMillis()}"

        voicePipeline.runVoiceTurn(
            wavFile = wavFile,
            history = historySnapshot,
            context = context,
            saveAudioOptIn = profile.saveAudioRecordings
        ).collect { event ->
            when (event) {
                is VoicePipelineEvent.Transcribed -> {
                    val learnerMsg = ChatMessage(
                        id = "ft-l-${System.currentTimeMillis()}",
                        isLearner = true,
                        text = event.transcript,
                        timestampMs = System.currentTimeMillis(),
                        wordScores = event.wordScores
                    )
                    val placeholderTutor = ChatMessage(
                        id = streamingId,
                        isLearner = false,
                        text = "…",
                        timestampMs = System.currentTimeMillis() + 1L
                    )
                    _uiState.value = _uiState.value.copy(
                        messages = _uiState.value.messages + learnerMsg + placeholderTutor
                    )
                }
                is VoicePipelineEvent.TutorTextDelta -> {
                    val updated = _uiState.value.messages.map { msg ->
                        if (msg.id == streamingId) msg.copy(text = event.accumulatedText) else msg
                    }
                    _uiState.value = _uiState.value.copy(messages = updated)
                }
                is VoicePipelineEvent.GrammarTip -> {
                    _uiState.value = _uiState.value.copy(
                        latestGrammarTip = event,
                        tipSavedToReview = false
                    )
                }
                is VoicePipelineEvent.TutorDone -> {
                    val updated = _uiState.value.messages.map { msg ->
                        if (msg.id == streamingId) msg.copy(text = event.fullReply) else msg
                    }
                    preferencesRepository.recordSessionCompletion(xpEarned = 10, practicedSeconds = spokenSeconds)
                    _uiState.value = _uiState.value.copy(
                        isProcessing = false,
                        messages = updated
                    )
                }
                is VoicePipelineEvent.Failed -> {
                    _uiState.value = _uiState.value.copy(
                        isProcessing = false,
                        voiceError = event.error,
                        messages = _uiState.value.messages.filterNot { it.id == streamingId && it.text == "…" }
                    )
                }
            }
        }
    }

    fun stopAudioOnExit() {
        viewModelScope.launch {
            if (audioRecorder.isRecording.value) {
                audioRecorder.stopRecording()
            }
            voicePipeline.stopPlayback()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FreeTalkScreen(
    onBack: () -> Unit,
    viewModel: FreeTalkViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val amplitude by viewModel.amplitude.collectAsStateWithLifecycle()
    var showCustomDialog by remember { mutableStateOf(false) }
    var customTopicInput by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleRecording()
        } else {
            viewModel.onMicPermissionDenied()
        }
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.stopAudioOnExit() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.freetalk_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.freetalk_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.customTopic != null,
                    onClick = { showCustomDialog = true },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    label = {
                        Text(state.customTopic ?: stringResource(R.string.freetalk_custom_topic_chip))
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                state.topics.forEachIndexed { index, pair ->
                    FilterChip(
                        selected = state.customTopic == null && state.selectedTopicIndex == index,
                        onClick = { viewModel.selectTopic(index) },
                        label = { Text(pair.first) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.freetalk_teach_toggle),
                    style = MaterialTheme.typography.bodyMedium
                )
                Switch(
                    checked = state.teachMistakes,
                    onCheckedChange = viewModel::toggleTeachMistakes
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.roleplay_auto_silence),
                    style = MaterialTheme.typography.bodyMedium
                )
                Switch(
                    checked = state.autoSilenceMode,
                    onCheckedChange = viewModel::toggleAutoSilenceMode
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                state.messages.forEach { message ->
                    TranscriptBubble(message = message)
                }

                state.latestGrammarTip?.let { tip ->
                    EncouragingFeedbackBanner(
                        isCorrect = false,
                        correctedSentence = tip.corrected,
                        tip = tip.tip
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { viewModel.hearCorrectedTip(tip.corrected) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.feedback_hear_correct))
                        }
                        OutlinedButton(
                            onClick = viewModel::saveLatestTipToReview,
                            enabled = !state.tipSavedToReview,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                stringResource(
                                    if (state.tipSavedToReview) {
                                        R.string.freetalk_saved_to_review
                                    } else {
                                        R.string.freetalk_save_to_review
                                    }
                                )
                            )
                        }
                    }
                }
            }

            state.voiceError?.let { err ->
                VoiceErrorBanner(error = err)
            }

            if (state.isProcessing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = stringResource(R.string.voice_processing),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            OutlinedButton(
                onClick = viewModel::requestHint,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.freetalk_hint_button))
            }

            Spacer(modifier = Modifier.height(2.dp))

            SpeakUpMicButton(
                isRecording = state.isRecording,
                amplitude = amplitude,
                enabled = !state.isProcessing,
                onClick = {
                    if (!state.isRecording && !viewModel.hasMicPermission()) {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        viewModel.toggleRecording()
                    }
                },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }

    if (showCustomDialog) {
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            title = { Text(stringResource(R.string.freetalk_custom_topic_chip)) },
            text = {
                OutlinedTextField(
                    value = customTopicInput,
                    onValueChange = { customTopicInput = it },
                    placeholder = { Text(stringResource(R.string.freetalk_custom_topic_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCustomDialog = false
                        viewModel.startCustomTopic(customTopicInput)
                    }
                ) {
                    Text(stringResource(R.string.freetalk_start_topic))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
