package com.speakup.app.ui.screens.review

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import com.speakup.app.domain.model.PronunciationWordScore
import com.speakup.app.domain.model.ReviewCard
import com.speakup.app.domain.model.VoiceError
import com.speakup.app.domain.repository.ReviewRepository
import com.speakup.app.domain.repository.UserPreferencesRepository
import com.speakup.app.domain.repository.VoicePipelineRepository
import com.speakup.app.ui.components.EncouragingFeedbackBanner
import com.speakup.app.ui.components.PronunciationAnnotatedText
import com.speakup.app.ui.components.SpeakUpMicButton
import com.speakup.app.ui.components.VoiceErrorBanner
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

data class ReviewCheckResult(
    val averageScore: Int,
    val wordScores: List<PronunciationWordScore>,
    val passed: Boolean
)

@HiltViewModel
class ReviewCardsViewModel @Inject constructor(
    private val reviewRepository: ReviewRepository,
    private val audioRecorder: VoiceAudioRecorder,
    private val voicePipeline: VoicePipelineRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    init {
        viewModelScope.launch { reviewRepository.ensureFakeSeeded() }
    }

    val dueCards: StateFlow<List<ReviewCard>> = reviewRepository.observeDueCards()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    private val _voiceError = MutableStateFlow<VoiceError?>(null)
    val voiceError: StateFlow<VoiceError?> = _voiceError.asStateFlow()

    private val _lastCheck = MutableStateFlow<ReviewCheckResult?>(null)
    val lastCheck: StateFlow<ReviewCheckResult?> = _lastCheck.asStateFlow()

    val amplitude: StateFlow<Float> = audioRecorder.amplitude

    fun hasMicPermission(): Boolean = audioRecorder.hasMicPermission()

    fun onMicPermissionDenied() {
        _voiceError.value = VoiceError.MicPermissionDenied
    }

    fun hearSentence(sentence: String) {
        viewModelScope.launch {
            _voiceError.value = null
            val profile = preferencesRepository.userProfile.first()
            _voiceError.value = voicePipeline.speakText(sentence, profile.accent, profile.speechSpeed)
        }
    }

    fun toggleRecording(referenceSentence: String) {
        if (_isChecking.value) return
        if (!_isRecording.value) {
            viewModelScope.launch { voicePipeline.stopPlayback() }
            if (!audioRecorder.startRecording()) {
                _voiceError.value = VoiceError.MicPermissionDenied
            } else {
                _isRecording.value = true
                _voiceError.value = null
                _lastCheck.value = null
            }
        } else {
            viewModelScope.launch {
                _isRecording.value = false
                _isChecking.value = true
                when (val rec = audioRecorder.stopRecording()) {
                    RecordingResult.PermissionDenied -> {
                        _isChecking.value = false
                        _voiceError.value = VoiceError.MicPermissionDenied
                    }
                    RecordingResult.EmptyOrTooShort -> {
                        _isChecking.value = false
                        _voiceError.value = VoiceError.EmptyAudio
                    }
                    is RecordingResult.Error -> {
                        _isChecking.value = false
                        _voiceError.value = VoiceError.Server(rec.message)
                    }
                    is RecordingResult.Success -> {
                        val profile = preferencesRepository.userProfile.first()
                        val res = voicePipeline.assessPronunciation(
                            wavFile = rec.wavFile,
                            referenceText = referenceSentence,
                            accent = profile.accent,
                            saveAudioOptIn = profile.saveAudioRecordings
                        )
                        res.onSuccess { words ->
                            val avg = if (words.isEmpty()) 85 else words.map { it.accuracyScore }.average().roundToInt()
                            _isChecking.value = false
                            _lastCheck.value = ReviewCheckResult(
                                averageScore = avg,
                                wordScores = words,
                                passed = avg >= 75
                            )
                        }.onFailure {
                            _isChecking.value = false
                            _voiceError.value = VoiceError.NoInternet
                        }
                    }
                }
            }
        }
    }

    fun submitAttempt(cardId: String, isCorrect: Boolean) {
        viewModelScope.launch {
            _isRecording.value = false
            _lastCheck.value = null
            _voiceError.value = null
            reviewRepository.recordAttempt(cardId, isCorrect)
        }
    }

    fun stopAudioOnExit() {
        viewModelScope.launch {
            if (audioRecorder.isRecording.value) audioRecorder.stopRecording()
            voicePipeline.stopPlayback()
        }
    }
}

@Composable
fun ReviewCardsScreen(
    viewModel: ReviewCardsViewModel = hiltViewModel()
) {
    val cards by viewModel.dueCards.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val isChecking by viewModel.isChecking.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
    val lastCheck by viewModel.lastCheck.collectAsStateWithLifecycle()
    val amplitude by viewModel.amplitude.collectAsStateWithLifecycle()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) viewModel.onMicPermissionDenied()
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.stopAudioOnExit() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.review_title),
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = stringResource(R.string.review_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        val currentCard = cards.firstOrNull()
        if (currentCard == null) {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.review_empty_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.review_empty_subtitle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        } else {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AssistChip(
                            onClick = {},
                            label = { Text(currentCard.errorType.displayLabel) }
                        )
                        Text(
                            text = stringResource(R.string.review_interval_days, currentCard.intervalDays),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    Text(
                        text = stringResource(R.string.feedback_you_said),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = currentCard.originalSentence,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = stringResource(R.string.review_speak_prompt),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = currentCard.correctedSentence,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = currentCard.explanation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { viewModel.hearSentence(currentCard.correctedSentence) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.feedback_hear_correct))
                    }
                }
            }

            voiceError?.let { err ->
                VoiceErrorBanner(error = err)
            }

            if (isChecking) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            lastCheck?.let { check ->
                if (check.wordScores.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            PronunciationAnnotatedText(
                                wordScores = check.wordScores,
                                defaultColor = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                EncouragingFeedbackBanner(
                    isCorrect = check.passed,
                    correctedSentence = stringResource(R.string.review_pronunciation_score, check.averageScore),
                    tip = currentCard.explanation
                )
            }

            SpeakUpMicButton(
                isRecording = isRecording,
                amplitude = amplitude,
                enabled = !isChecking,
                onClick = {
                    if (!isRecording && !viewModel.hasMicPermission()) {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        viewModel.toggleRecording(currentCard.correctedSentence)
                    }
                },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.submitAttempt(currentCard.id, isCorrect = false) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                ) {
                    Text(stringResource(R.string.review_mark_retry))
                }
                Button(
                    onClick = { viewModel.submitAttempt(currentCard.id, isCorrect = true) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                ) {
                    Text(stringResource(R.string.review_mark_correct))
                }
            }
        }
    }
}
