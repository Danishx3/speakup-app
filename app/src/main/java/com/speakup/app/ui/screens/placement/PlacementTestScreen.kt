package com.speakup.app.ui.screens.placement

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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import com.speakup.app.data.seed.FakeSpeakUpData
import com.speakup.app.domain.model.CefrLevel
import com.speakup.app.domain.model.PlacementResult
import com.speakup.app.domain.model.VoiceError
import com.speakup.app.domain.repository.CurriculumRepository
import com.speakup.app.domain.repository.SessionRepository
import com.speakup.app.domain.repository.UserPreferencesRepository
import com.speakup.app.domain.repository.VoicePipelineRepository
import com.speakup.app.ui.components.SpeakUpMicButton
import com.speakup.app.ui.components.VoiceErrorBanner
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

data class PlacementUiState(
    val questions: List<String> = FakeSpeakUpData.placementQuestions,
    val currentIndex: Int = 0,
    val isRecording: Boolean = false,
    val isProcessingVoice: Boolean = false,
    val isEvaluating: Boolean = false,
    val voiceError: VoiceError? = null,
    val answers: List<String> = emptyList(),
    val wpmSamples: List<Int> = emptyList(),
    val pauseTotal: Int = 0,
    val result: PlacementResult? = null
)

@HiltViewModel
class PlacementViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val curriculumRepository: CurriculumRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val audioRecorder: VoiceAudioRecorder,
    private val voicePipeline: VoicePipelineRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlacementUiState())
    val uiState: StateFlow<PlacementUiState> = _uiState.asStateFlow()

    val amplitude: StateFlow<Float> = audioRecorder.amplitude

    fun hasMicPermission(): Boolean = audioRecorder.hasMicPermission()

    fun onMicPermissionDenied() {
        _uiState.value = _uiState.value.copy(voiceError = VoiceError.MicPermissionDenied)
    }

    fun hearCurrentQuestion() {
        val q = _uiState.value.questions.getOrNull(_uiState.value.currentIndex) ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(voiceError = null)
            val profile = preferencesRepository.userProfile.first()
            val err = voicePipeline.speakText(q, profile.accent, profile.speechSpeed)
            if (err != null) {
                _uiState.value = _uiState.value.copy(voiceError = err)
            }
        }
    }

    fun toggleRecording() {
        val current = _uiState.value
        if (current.isProcessingVoice || current.isEvaluating) return

        if (!current.isRecording) {
            viewModelScope.launch { voicePipeline.stopPlayback() }
            if (!audioRecorder.startRecording()) {
                _uiState.value = current.copy(voiceError = VoiceError.MicPermissionDenied)
            } else {
                _uiState.value = current.copy(isRecording = true, voiceError = null)
            }
        } else {
            viewModelScope.launch {
                _uiState.value = _uiState.value.copy(isRecording = false, isProcessingVoice = true)
                when (val rec = audioRecorder.stopRecording()) {
                    RecordingResult.PermissionDenied ->
                        _uiState.value = _uiState.value.copy(isProcessingVoice = false, voiceError = VoiceError.MicPermissionDenied)
                    RecordingResult.EmptyOrTooShort ->
                        _uiState.value = _uiState.value.copy(isProcessingVoice = false, voiceError = VoiceError.EmptyAudio)
                    is RecordingResult.Error ->
                        _uiState.value = _uiState.value.copy(isProcessingVoice = false, voiceError = VoiceError.Server(rec.message))
                    is RecordingResult.Success -> {
                        val profile = preferencesRepository.userProfile.first()
                        val res = voicePipeline.transcribeOnly(rec.wavFile, profile.saveAudioRecordings)
                        res.onSuccess { stt ->
                            val cur = _uiState.value
                            val updatedAnswers = cur.answers.toMutableList().apply {
                                if (cur.currentIndex < size) set(cur.currentIndex, stt.transcript)
                                else add(stt.transcript)
                            }
                            val updatedWpms = cur.wpmSamples + stt.wpm
                            _uiState.value = cur.copy(
                                isProcessingVoice = false,
                                answers = updatedAnswers,
                                wpmSamples = updatedWpms,
                                pauseTotal = cur.pauseTotal + stt.pauseCount
                            )
                        }.onFailure {
                            _uiState.value = _uiState.value.copy(
                                isProcessingVoice = false,
                                voiceError = VoiceError.NoInternet
                            )
                        }
                    }
                }
            }
        }
    }

    fun nextOrFinish() {
        val current = _uiState.value
        if (current.currentIndex < current.questions.lastIndex) {
            _uiState.value = current.copy(
                currentIndex = current.currentIndex + 1,
                isRecording = false,
                voiceError = null
            )
        } else {
            evaluatePlacement()
        }
    }

    fun evaluatePlacement() {
        val current = _uiState.value
        viewModelScope.launch {
            _uiState.value = current.copy(isEvaluating = true, voiceError = null)
            val avgWpm = current.wpmSamples.filter { it > 0 }.average().takeIf { !it.isNaN() }?.roundToInt() ?: 105
            val fluencySummary = "$avgWpm WPM average, ${current.pauseTotal} pauses > 2s across 5 answers"

            val res = sessionRepository.submitPlacementTest(
                questions = current.questions,
                answers = current.answers,
                fluencyData = fluencySummary
            )
            res.onSuccess { placement ->
                preferencesRepository.setPlacementResult(placement.level)
                curriculumRepository.unlockUpToLevel(placement.level)
                _uiState.value = _uiState.value.copy(isEvaluating = false, result = placement)
            }.onFailure {
                _uiState.value = _uiState.value.copy(
                    isEvaluating = false,
                    voiceError = VoiceError.NoInternet
                )
            }
        }
    }

    fun estimateLocallyOffline() {
        val answers = _uiState.value.answers
        val avgWords = answers.map { it.split(Regex("\\s+")).size }.average().takeIf { !it.isNaN() } ?: 10.0
        val estimatedLevel = when {
            avgWords < 7 -> CefrLevel.A2
            avgWords < 16 -> CefrLevel.B1
            else -> CefrLevel.B2
        }
        val fallback = PlacementResult(
            level = estimatedLevel,
            confidence = 0.72f,
            reason = "Estimated locally from response length and fluency while offline.",
            weakAreas = listOf("Present perfect", "Polite conditionals")
        )
        viewModelScope.launch {
            preferencesRepository.setPlacementResult(fallback.level)
            curriculumRepository.unlockUpToLevel(fallback.level)
            _uiState.value = _uiState.value.copy(voiceError = null, result = fallback)
        }
    }

    fun stopAudioOnExit() {
        viewModelScope.launch {
            if (audioRecorder.isRecording.value) audioRecorder.stopRecording()
            voicePipeline.stopPlayback()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacementTestScreen(
    onBack: () -> Unit,
    onCompleted: () -> Unit,
    viewModel: PlacementViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val amplitude by viewModel.amplitude.collectAsStateWithLifecycle()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.toggleRecording() else viewModel.onMicPermissionDenied()
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.stopAudioOnExit() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.placement_title)) },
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
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val result = state.result
            when {
                state.isEvaluating -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(R.string.placement_analyzing),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
                result == null -> {
                    Text(
                        text = stringResource(R.string.placement_subtitle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    LinearProgressIndicator(
                        progress = { (state.currentIndex + 1).toFloat() / state.questions.size },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = stringResource(
                            R.string.placement_question_counter,
                            state.currentIndex + 1,
                            state.questions.size
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = state.questions[state.currentIndex],
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            FilledTonalButton(
                                onClick = viewModel::hearCurrentQuestion,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.placement_hear_question))
                            }
                        }
                    }

                    state.voiceError?.let { err ->
                        VoiceErrorBanner(error = err)
                        if (state.answers.size >= state.questions.size) {
                            OutlinedButton(
                                onClick = viewModel::estimateLocallyOffline,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.placement_offline_estimate))
                            }
                        }
                    }

                    if (state.isProcessingVoice) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    val currentAnswer = state.answers.getOrNull(state.currentIndex)
                    if (currentAnswer != null) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = stringResource(R.string.placement_recorded_sample),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = currentAnswer,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    SpeakUpMicButton(
                        isRecording = state.isRecording,
                        amplitude = amplitude,
                        enabled = !state.isProcessingVoice,
                        onClick = {
                            if (!state.isRecording && !viewModel.hasMicPermission()) {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                viewModel.toggleRecording()
                            }
                        },
                        buttonLabel = if (state.isRecording) null else stringResource(R.string.placement_tap_to_answer),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )

                    Button(
                        onClick = viewModel::nextOrFinish,
                        enabled = currentAnswer != null && !state.isRecording && !state.isProcessingVoice,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (state.currentIndex < state.questions.lastIndex) {
                                    R.string.next_label
                                } else {
                                    R.string.placement_finish
                                }
                            )
                        )
                    }
                }
                else -> {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.placement_result_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "${result.level.code} • ${result.level.label}",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(
                                    R.string.placement_confidence,
                                    (result.confidence * 100).roundToInt()
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = result.reason,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.placement_focus_areas),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        result.weakAreas.take(2).forEach { area ->
                            AssistChip(onClick = {}, label = { Text(area) })
                        }
                    }

                    Button(
                        onClick = onCompleted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                    ) {
                        Text(text = stringResource(R.string.placement_start_learning))
                    }
                }
            }
        }
    }
}
