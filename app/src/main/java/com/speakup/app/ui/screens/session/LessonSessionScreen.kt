package com.speakup.app.ui.screens.session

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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Mic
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
import androidx.compose.material3.Switch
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
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.speakup.app.R
import com.speakup.app.data.audio.RecordingResult
import com.speakup.app.data.audio.VoiceAudioRecorder
import com.speakup.app.data.seed.FakeSpeakUpData
import com.speakup.app.domain.model.ChatMessage
import com.speakup.app.domain.model.ConversationContext
import com.speakup.app.domain.model.DrillFeedback
import com.speakup.app.domain.model.FeedbackReport
import com.speakup.app.domain.model.LessonUnit
import com.speakup.app.domain.model.ReviewCard
import com.speakup.app.domain.model.SessionStep
import com.speakup.app.domain.model.TaskType
import com.speakup.app.domain.model.VoiceError
import com.speakup.app.domain.model.VoicePipelineEvent
import com.speakup.app.domain.repository.CurriculumRepository
import com.speakup.app.domain.repository.ReviewRepository
import com.speakup.app.domain.repository.SessionRepository
import com.speakup.app.domain.repository.UserPreferencesRepository
import com.speakup.app.domain.repository.VoicePipelineRepository
import com.speakup.app.domain.service.ExtraDrillGenerator
import com.speakup.app.ui.components.EncouragingFeedbackBanner
import com.speakup.app.ui.components.ScoreRing
import com.speakup.app.ui.components.SessionProgressBar
import com.speakup.app.ui.components.SpeakUpMicButton
import com.speakup.app.ui.components.TaskPromptCard
import com.speakup.app.ui.components.TranscriptBubble
import com.speakup.app.ui.components.VoiceErrorBanner
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

data class LessonSessionUiState(
    val unit: LessonUnit? = null,
    val currentStep: SessionStep = SessionStep.WARM_UP,
    val isRecording: Boolean = false,
    val isProcessingVoice: Boolean = false,
    val isGeneratingFeedback: Boolean = false,
    val feedbackError: String? = null,
    val voiceError: VoiceError? = null,
    val warmUpAnswered: Boolean = false,
    val warmUpWpm: Int = 114,
    val warmUpPauses: Int = 2,
    val activePatternRecordingKey: String? = null,
    val patternScores: Map<String, Int> = emptyMap(),
    val drillIndex: Int = 0,
    val remainingDrillSeconds: Int? = null,
    val drillTranscript: String? = null,
    val drillFeedback: DrillFeedback? = null,
    val autoSilenceMode: Boolean = false,
    val rolePlayMessages: List<ChatMessage> = emptyList(),
    val rolePlayTurn: Int = 1,
    val feedbackReport: FeedbackReport? = null,
    val activeReviewRecordingIdx: Int? = null,
    val reviewScores: Map<Int, Int> = emptyMap()
)

@HiltViewModel
class LessonSessionViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val curriculumRepository: CurriculumRepository,
    private val sessionRepository: SessionRepository,
    private val reviewRepository: ReviewRepository,
    private val audioRecorder: VoiceAudioRecorder,
    private val voicePipeline: VoicePipelineRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val unitId: String = savedStateHandle["unitId"] ?: "B1-1"
    private var timerJob: Job? = null
    private var sessionStartMs: Long = System.currentTimeMillis()

    private val _uiState = MutableStateFlow(
        LessonSessionUiState(
            currentStep = SessionStep.entries.getOrElse(savedStateHandle["stepIdx"] ?: 0) {
                SessionStep.WARM_UP
            },
            drillIndex = savedStateHandle["drillIdx"] ?: 0
        )
    )
    val uiState: StateFlow<LessonSessionUiState> = _uiState.asStateFlow()

    val amplitude: StateFlow<Float> = audioRecorder.amplitude

    init {
        viewModelScope.launch {
            val baseUnit = curriculumRepository.getUnitById(unitId)
                ?: FakeSpeakUpData.seedUnits.first { it.id == "B1-1" }
            val recurringErrors = runCatching { sessionRepository.getRecurringErrorTypes() }.getOrDefault(emptySet())
            val extraDrills = ExtraDrillGenerator.drillsForErrorTypes(recurringErrors)
            val unit = if (extraDrills.isEmpty()) baseUnit else baseUnit.copy(drills = baseUnit.drills + extraDrills)
            val opening = ChatMessage(
                id = "rp-0",
                isLearner = false,
                text = unit.rolePlay.openingLine.ifBlank { "Hi! Ready to practice?" },
                timestampMs = System.currentTimeMillis()
            )
            _uiState.value = _uiState.value.copy(
                unit = unit,
                rolePlayMessages = listOf(opening)
            )
            resetDrillTimerForCurrentItem()
        }
    }

    fun hasMicPermission(): Boolean = audioRecorder.hasMicPermission()

    fun onMicPermissionDenied() {
        _uiState.value = _uiState.value.copy(voiceError = VoiceError.MicPermissionDenied)
    }

    fun goToStep(step: SessionStep) {
        savedStateHandle["stepIdx"] = step.ordinal
        timerJob?.cancel()
        viewModelScope.launch { voicePipeline.stopPlayback() }
        _uiState.value = _uiState.value.copy(
            currentStep = step,
            isRecording = false,
            isProcessingVoice = false,
            voiceError = null
        )
        if (step == SessionStep.CONTROLLED_DRILL) {
            resetDrillTimerForCurrentItem()
        } else if (step == SessionStep.FEEDBACK_REPORT && _uiState.value.feedbackReport == null) {
            requestFeedbackReport()
        }
    }

    fun toggleWarmUpRecording() {
        val cur = _uiState.value
        if (cur.isProcessingVoice) return
        if (!cur.isRecording) {
            if (!audioRecorder.startRecording()) {
                _uiState.value = cur.copy(voiceError = VoiceError.MicPermissionDenied)
            } else {
                _uiState.value = cur.copy(isRecording = true, voiceError = null)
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
                            _uiState.value = _uiState.value.copy(
                                isProcessingVoice = false,
                                warmUpAnswered = true,
                                warmUpWpm = stt.wpm.takeIf { it > 0 } ?: 114,
                                warmUpPauses = stt.pauseCount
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

    fun hearSentence(sentence: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(voiceError = null)
            val profile = preferencesRepository.userProfile.first()
            val err = voicePipeline.speakText(sentence, profile.accent, profile.speechSpeed)
            if (err != null) {
                _uiState.value = _uiState.value.copy(voiceError = err)
            }
        }
    }

    fun togglePatternRepeat(patternId: String, exampleIndex: Int, referenceText: String) {
        val key = "$patternId-$exampleIndex"
        val cur = _uiState.value
        if (cur.activePatternRecordingKey != key) {
            if (!audioRecorder.startRecording()) {
                _uiState.value = cur.copy(voiceError = VoiceError.MicPermissionDenied)
            } else {
                _uiState.value = cur.copy(activePatternRecordingKey = key, isRecording = true, voiceError = null)
            }
        } else {
            viewModelScope.launch {
                _uiState.value = _uiState.value.copy(
                    activePatternRecordingKey = null,
                    isRecording = false,
                    isProcessingVoice = true
                )
                when (val rec = audioRecorder.stopRecording()) {
                    is RecordingResult.Success -> {
                        val profile = preferencesRepository.userProfile.first()
                        val result = voicePipeline.assessPronunciation(
                            wavFile = rec.wavFile,
                            referenceText = referenceText,
                            accent = profile.accent,
                            saveAudioOptIn = profile.saveAudioRecordings
                        )
                        result.onSuccess { words ->
                            val avg = if (words.isEmpty()) 88 else words.map { it.accuracyScore }.average().roundToInt()
                            val updated = _uiState.value.patternScores.toMutableMap().apply { put(key, avg) }
                            _uiState.value = _uiState.value.copy(isProcessingVoice = false, patternScores = updated)
                        }.onFailure {
                            _uiState.value = _uiState.value.copy(isProcessingVoice = false, voiceError = VoiceError.NoInternet)
                        }
                    }
                    RecordingResult.EmptyOrTooShort ->
                        _uiState.value = _uiState.value.copy(isProcessingVoice = false, voiceError = VoiceError.EmptyAudio)
                    RecordingResult.PermissionDenied ->
                        _uiState.value = _uiState.value.copy(isProcessingVoice = false, voiceError = VoiceError.MicPermissionDenied)
                    is RecordingResult.Error ->
                        _uiState.value = _uiState.value.copy(isProcessingVoice = false, voiceError = VoiceError.Server(rec.message))
                }
            }
        }
    }

    fun toggleDrillRecording() {
        val cur = _uiState.value
        val unit = cur.unit ?: return
        val drill = unit.drills.getOrNull(cur.drillIndex) ?: return
        if (cur.isProcessingVoice) return

        if (!cur.isRecording) {
            if (!audioRecorder.startRecording()) {
                _uiState.value = cur.copy(voiceError = VoiceError.MicPermissionDenied)
            } else {
                _uiState.value = cur.copy(isRecording = true, voiceError = null)
                startTimedDrillCountdownIfNeeded(drill.taskType)
            }
        } else {
            stopAndCheckDrill(drill)
        }
    }

    private fun startTimedDrillCountdownIfNeeded(taskType: TaskType) {
        if (taskType != TaskType.PICTURE_DESCRIBE && taskType != TaskType.ONE_MINUTE_CHALLENGE) return
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            var remaining = _uiState.value.remainingDrillSeconds ?: 60
            while (remaining > 0 && _uiState.value.isRecording) {
                delay(1_000L)
                remaining--
                _uiState.value = _uiState.value.copy(remainingDrillSeconds = remaining)
            }
            if (remaining == 0 && _uiState.value.isRecording) {
                val drill = _uiState.value.unit?.drills?.getOrNull(_uiState.value.drillIndex)
                if (drill != null) {
                    stopAndCheckDrill(drill)
                }
            }
        }
    }

    private fun stopAndCheckDrill(drill: com.speakup.app.domain.model.DrillItem) {
        timerJob?.cancel()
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
                    val sttResult = voicePipeline.transcribeOnly(rec.wavFile, profile.saveAudioRecordings)
                    sttResult.onSuccess { stt ->
                        val checkResult = sessionRepository.checkDrill(
                            pattern = drill.targetPattern,
                            drillPrompt = drill.prompt,
                            transcript = stt.transcript
                        )
                        checkResult.onSuccess { fb ->
                            _uiState.value = _uiState.value.copy(
                                isProcessingVoice = false,
                                drillTranscript = stt.transcript,
                                drillFeedback = fb
                            )
                        }.onFailure {
                            _uiState.value = _uiState.value.copy(
                                isProcessingVoice = false,
                                drillTranscript = stt.transcript,
                                voiceError = VoiceError.NoInternet
                            )
                        }
                    }.onFailure {
                        _uiState.value = _uiState.value.copy(
                            isProcessingVoice = false,
                            voiceError = VoiceError.NoisyOrUnclearAudio
                        )
                    }
                }
            }
        }
    }

    fun nextDrillOrStep() {
        val cur = _uiState.value
        val totalDrills = cur.unit?.drills?.size ?: 0
        if (cur.drillIndex + 1 < totalDrills) {
            val nextIdx = cur.drillIndex + 1
            savedStateHandle["drillIdx"] = nextIdx
            _uiState.value = cur.copy(
                drillIndex = nextIdx,
                drillTranscript = null,
                drillFeedback = null,
                voiceError = null
            )
            resetDrillTimerForCurrentItem()
        } else {
            goToStep(SessionStep.ROLE_PLAY)
        }
    }

    private fun resetDrillTimerForCurrentItem() {
        timerJob?.cancel()
        val drill = _uiState.value.unit?.drills?.getOrNull(_uiState.value.drillIndex)
        val initialSeconds = when (drill?.taskType) {
            TaskType.PICTURE_DESCRIBE, TaskType.ONE_MINUTE_CHALLENGE -> 60
            else -> null
        }
        _uiState.value = _uiState.value.copy(remainingDrillSeconds = initialSeconds)
    }

    fun toggleAutoSilenceMode(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(autoSilenceMode = enabled)
    }

    fun toggleRolePlayRecording() {
        val cur = _uiState.value
        if (cur.isProcessingVoice) return

        if (!cur.isRecording) {
            viewModelScope.launch { voicePipeline.stopPlayback() }
            val started = audioRecorder.startRecording(
                autoSilenceDetect = cur.autoSilenceMode,
                onSilenceDetected = { stopRolePlayAndStream() }
            )
            if (!started) {
                _uiState.value = cur.copy(voiceError = VoiceError.MicPermissionDenied)
            } else {
                _uiState.value = cur.copy(isRecording = true, voiceError = null)
            }
        } else {
            stopRolePlayAndStream()
        }
    }

    private fun stopRolePlayAndStream() {
        if (!_uiState.value.isRecording) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRecording = false)
            when (val rec = audioRecorder.stopRecording()) {
                RecordingResult.PermissionDenied ->
                    _uiState.value = _uiState.value.copy(voiceError = VoiceError.MicPermissionDenied)
                RecordingResult.EmptyOrTooShort ->
                    _uiState.value = _uiState.value.copy(voiceError = VoiceError.EmptyAudio)
                is RecordingResult.Error ->
                    _uiState.value = _uiState.value.copy(voiceError = VoiceError.Server(rec.message))
                is RecordingResult.Success -> streamRolePlayTurn(rec.wavFile)
            }
        }
    }

    private suspend fun streamRolePlayTurn(wavFile: java.io.File) {
        val unit = _uiState.value.unit ?: return
        _uiState.value = _uiState.value.copy(isProcessingVoice = true, voiceError = null)

        val profile = preferencesRepository.userProfile.first()
        val context = ConversationContext(
            level = unit.level,
            patterns = unit.patterns.map { it.pattern },
            character = unit.rolePlay.character,
            characterPersonality = unit.rolePlay.characterPersonality,
            situation = unit.rolePlay.situation,
            learnerGoal = unit.rolePlay.learnerGoal,
            maxTurns = unit.rolePlay.maxTurns,
            accent = profile.accent,
            speed = profile.speechSpeed
        )

        val history = _uiState.value.rolePlayMessages
        val streamingId = "rp-t-${System.currentTimeMillis()}"

        voicePipeline.runVoiceTurn(
            wavFile = wavFile,
            history = history,
            context = context,
            saveAudioOptIn = profile.saveAudioRecordings
        ).collect { event ->
            when (event) {
                is VoicePipelineEvent.Transcribed -> {
                    val learnerMsg = ChatMessage(
                        id = "rp-l-${System.currentTimeMillis()}",
                        isLearner = true,
                        text = event.transcript,
                        timestampMs = System.currentTimeMillis(),
                        wordScores = event.wordScores
                    )
                    val tutorPlaceholder = ChatMessage(
                        id = streamingId,
                        isLearner = false,
                        text = "…",
                        timestampMs = System.currentTimeMillis() + 1L
                    )
                    _uiState.value = _uiState.value.copy(
                        rolePlayMessages = _uiState.value.rolePlayMessages + learnerMsg + tutorPlaceholder
                    )
                }
                is VoicePipelineEvent.TutorTextDelta -> {
                    val updated = _uiState.value.rolePlayMessages.map { msg ->
                        if (msg.id == streamingId) msg.copy(text = event.accumulatedText) else msg
                    }
                    _uiState.value = _uiState.value.copy(rolePlayMessages = updated)
                }
                is VoicePipelineEvent.TutorDone -> {
                    val updated = _uiState.value.rolePlayMessages.map { msg ->
                        if (msg.id == streamingId) msg.copy(text = event.fullReply) else msg
                    }
                    _uiState.value = _uiState.value.copy(
                        isProcessingVoice = false,
                        rolePlayMessages = updated,
                        rolePlayTurn = (_uiState.value.rolePlayTurn + 1).coerceAtMost(unit.rolePlay.maxTurns)
                    )
                }
                is VoicePipelineEvent.Failed -> {
                    _uiState.value = _uiState.value.copy(
                        isProcessingVoice = false,
                        voiceError = event.error,
                        rolePlayMessages = _uiState.value.rolePlayMessages.filterNot {
                            it.id == streamingId && it.text == "…"
                        }
                    )
                }
            }
        }
    }

    fun requestFeedbackReport() {
        val unit = _uiState.value.unit ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isGeneratingFeedback = true, feedbackError = null)
            val messages = _uiState.value.rolePlayMessages
            val result = sessionRepository.generateSessionFeedback(
                unit = unit,
                rolePlayMessages = messages,
                wpm = _uiState.value.warmUpWpm,
                pauseCount = _uiState.value.warmUpPauses
            )
            result.onSuccess { report ->
                _uiState.value = _uiState.value.copy(
                    isGeneratingFeedback = false,
                    feedbackReport = report
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isGeneratingFeedback = false,
                    feedbackError = err.localizedMessage ?: "Unable to reach feedback service."
                )
            }
        }
    }

    fun useOfflineFallbackReport() {
        val unit = _uiState.value.unit ?: return
        val fallback = FakeSpeakUpData.fakeFeedbackReport(unitId = unit.id, unitTitle = unit.title)
        viewModelScope.launch {
            sessionRepository.saveReport(fallback)
        }
        _uiState.value = _uiState.value.copy(
            feedbackError = null,
            feedbackReport = fallback
        )
    }

    fun toggleReviewMistakeSpeak(index: Int, correctedSentence: String) {
        val cur = _uiState.value
        if (cur.activeReviewRecordingIdx != index) {
            if (!audioRecorder.startRecording()) {
                _uiState.value = cur.copy(voiceError = VoiceError.MicPermissionDenied)
            } else {
                _uiState.value = cur.copy(activeReviewRecordingIdx = index, isRecording = true, voiceError = null)
            }
        } else {
            viewModelScope.launch {
                _uiState.value = _uiState.value.copy(
                    activeReviewRecordingIdx = null,
                    isRecording = false,
                    isProcessingVoice = true
                )
                when (val rec = audioRecorder.stopRecording()) {
                    is RecordingResult.Success -> {
                        val profile = preferencesRepository.userProfile.first()
                        val res = voicePipeline.assessPronunciation(
                            wavFile = rec.wavFile,
                            referenceText = correctedSentence,
                            accent = profile.accent,
                            saveAudioOptIn = profile.saveAudioRecordings
                        )
                        res.onSuccess { words ->
                            val score = if (words.isEmpty()) 90 else words.map { it.accuracyScore }.average().roundToInt()
                            val updated = _uiState.value.reviewScores.toMutableMap().apply { put(index, score) }
                            _uiState.value = _uiState.value.copy(isProcessingVoice = false, reviewScores = updated)
                        }.onFailure {
                            _uiState.value = _uiState.value.copy(isProcessingVoice = false, voiceError = VoiceError.NoInternet)
                        }
                    }
                    RecordingResult.EmptyOrTooShort ->
                        _uiState.value = _uiState.value.copy(isProcessingVoice = false, voiceError = VoiceError.EmptyAudio)
                    RecordingResult.PermissionDenied ->
                        _uiState.value = _uiState.value.copy(isProcessingVoice = false, voiceError = VoiceError.MicPermissionDenied)
                    is RecordingResult.Error ->
                        _uiState.value = _uiState.value.copy(isProcessingVoice = false, voiceError = VoiceError.Server(rec.message))
                }
            }
        }
    }

    fun finishSession(onDone: () -> Unit) {
        viewModelScope.launch {
            val cur = _uiState.value
            val report = cur.feedbackReport
            if (report != null) {
                sessionRepository.saveReport(report)
                val cards = report.topMistakes.mapIndexed { idx, mistake ->
                    ReviewCard(
                        id = "${report.sessionId}-card-$idx",
                        originalSentence = mistake.original,
                        correctedSentence = mistake.corrected,
                        explanation = mistake.explanation,
                        errorType = mistake.errorType,
                        intervalDays = 1,
                        nextReviewAtMs = System.currentTimeMillis()
                    )
                }
                reviewRepository.saveCards(cards)
            }
            cur.unit?.let { curriculumRepository.markUnitCompleted(it.id) }
            val elapsedSec = ((System.currentTimeMillis() - sessionStartMs) / 1000L).toInt().coerceIn(60, 1800)
            preferencesRepository.recordSessionCompletion(xpEarned = 50, practicedSeconds = elapsedSec)
            onDone()
        }
    }

    fun stopAudioOnExit() {
        timerJob?.cancel()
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
fun LessonSessionScreen(
    onBack: () -> Unit,
    onOpenFeedbackReport: (String) -> Unit,
    onSessionFinished: () -> Unit,
    viewModel: LessonSessionViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val amplitude by viewModel.amplitude.collectAsStateWithLifecycle()
    val unit = state.unit

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            viewModel.onMicPermissionDenied()
        }
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.stopAudioOnExit() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(unit?.let { "${it.id}: ${it.title}" } ?: stringResource(R.string.app_name)) },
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
        if (unit == null) return@Scaffold

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SessionProgressBar(currentStep = state.currentStep)

            state.voiceError?.let { err ->
                VoiceErrorBanner(error = err)
            }

            if (state.isProcessingVoice) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = stringResource(R.string.voice_processing),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            when (state.currentStep) {
                SessionStep.WARM_UP -> {
                    Text(
                        text = stringResource(R.string.warmup_subtitle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = unit.warmUpQuestion,
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                    if (state.warmUpAnswered) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.warmup_baseline_label, state.warmUpWpm, state.warmUpPauses),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(16.dp)
                            )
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
                                viewModel.toggleWarmUpRecording()
                            }
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                    Button(
                        onClick = { viewModel.goToStep(SessionStep.PATTERN_INTRO) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                    ) {
                        Text(stringResource(R.string.continue_label))
                    }
                }

                SessionStep.PATTERN_INTRO -> {
                    unit.patterns.forEach { pattern ->
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = pattern.pattern,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = pattern.meaning,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                pattern.examples.forEachIndexed { idx, ex ->
                                    val key = "${pattern.id}-$idx"
                                    val score = state.patternScores[key]
                                    val isRecThis = state.activePatternRecordingKey == key
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.background
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(text = ex, style = MaterialTheme.typography.bodyLarge)
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                FilledTonalButton(
                                                    onClick = { viewModel.hearSentence(ex) },
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null)
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(stringResource(R.string.pattern_listen))
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        if (!isRecThis && !viewModel.hasMicPermission()) {
                                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                        } else {
                                                            viewModel.togglePatternRepeat(pattern.id, idx, ex)
                                                        }
                                                    },
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Mic, contentDescription = null)
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        stringResource(
                                                            if (isRecThis) R.string.mic_tap_to_stop else R.string.pattern_repeat
                                                        )
                                                    )
                                                }
                                            }
                                            if (score != null) {
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = stringResource(R.string.pattern_score, score),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.secondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (unit.vocabulary.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.pattern_vocab_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        unit.vocabulary.forEach { vocab ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = vocab.word,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = vocab.meaning,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            text = vocab.exampleSentence,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { viewModel.hearSentence(vocab.exampleSentence) }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                            contentDescription = stringResource(R.string.pattern_listen)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { viewModel.goToStep(SessionStep.CONTROLLED_DRILL) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                    ) {
                        Text(stringResource(R.string.continue_label))
                    }
                }

                SessionStep.CONTROLLED_DRILL -> {
                    val drills = unit.drills
                    val drill = drills.getOrNull(state.drillIndex)
                    if (drill == null) {
                        Button(
                            onClick = { viewModel.goToStep(SessionStep.ROLE_PLAY) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        ) {
                            Text(stringResource(R.string.continue_label))
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.drill_counter, state.drillIndex + 1, drills.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TaskPromptCard(
                            drill = drill,
                            remainingSeconds = state.remainingDrillSeconds
                        )
                        state.drillTranscript?.let { spoken ->
                            Text(
                                text = stringResource(R.string.drill_you_said, spoken),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        state.drillFeedback?.let { fb ->
                            EncouragingFeedbackBanner(
                                isCorrect = fb.isCorrect,
                                correctedSentence = fb.correctedSentence,
                                tip = fb.tip
                            )
                        }
                        SpeakUpMicButton(
                            isRecording = state.isRecording,
                            amplitude = amplitude,
                            enabled = !state.isProcessingVoice,
                            onClick = {
                                if (!state.isRecording && !viewModel.hasMicPermission()) {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    viewModel.toggleDrillRecording()
                                }
                            },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                        Button(
                            onClick = viewModel::nextDrillOrStep,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                        ) {
                            Text(stringResource(R.string.next_label))
                        }
                    }
                }

                SessionStep.ROLE_PLAY -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${unit.rolePlay.character} • ${unit.rolePlay.characterPersonality}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = stringResource(
                                        R.string.roleplay_turn_counter,
                                        state.rolePlayTurn,
                                        unit.rolePlay.maxTurns
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = stringResource(R.string.roleplay_your_goal, unit.rolePlay.learnerGoal),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (unit.finalTask.successCriteria.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.roleplay_final_criteria),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                unit.finalTask.successCriteria.forEach { criterion ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = criterion,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }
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

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.rolePlayMessages.forEach { msg ->
                            TranscriptBubble(message = msg)
                        }
                    }

                    if (state.rolePlayTurn >= unit.rolePlay.maxTurns) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.roleplay_wrapup_note),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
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
                                viewModel.toggleRolePlayRecording()
                            }
                        },
                        buttonLabel = if (state.isRecording) {
                            stringResource(R.string.roleplay_recording_now)
                        } else {
                            stringResource(R.string.roleplay_hold_to_speak)
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )

                    Button(
                        onClick = { viewModel.goToStep(SessionStep.FEEDBACK_REPORT) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                    ) {
                        Text(stringResource(R.string.continue_label))
                    }
                }

                SessionStep.FEEDBACK_REPORT -> {
                    when {
                        state.isGeneratingFeedback -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = stringResource(R.string.session_generating_feedback),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                        state.feedbackReport != null -> {
                            val report = state.feedbackReport!!
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                ScoreRing(
                                    score = report.overallScore,
                                    label = stringResource(R.string.feedback_overall_score)
                                )
                                Text(
                                    text = report.nextStepAdvice,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                OutlinedButton(
                                    onClick = { onOpenFeedbackReport(report.sessionId) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                ) {
                                    Text(stringResource(R.string.session_view_full_report))
                                }
                                Button(
                                    onClick = { viewModel.goToStep(SessionStep.REVIEW) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                ) {
                                    Text(stringResource(R.string.continue_label))
                                }
                            }
                        }
                        else -> {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (!state.feedbackError.isNullOrBlank()) {
                                    VoiceErrorBanner(error = VoiceError.NoInternet)
                                }
                                Button(
                                    onClick = viewModel::requestFeedbackReport,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                ) {
                                    Text(stringResource(R.string.session_retry_feedback))
                                }
                                OutlinedButton(
                                    onClick = viewModel::useOfflineFallbackReport,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                ) {
                                    Text(stringResource(R.string.session_use_offline_report))
                                }
                            }
                        }
                    }
                }

                SessionStep.REVIEW -> {
                    val mistakes = state.feedbackReport?.topMistakes.orEmpty()
                    mistakes.forEachIndexed { idx, mistake ->
                        val score = state.reviewScores[idx]
                        val isRecThis = state.activeReviewRecordingIdx == idx
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = mistake.corrected,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = mistake.explanation,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { viewModel.hearSentence(mistake.corrected) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.pattern_listen))
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            if (!isRecThis && !viewModel.hasMicPermission()) {
                                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            } else {
                                                viewModel.toggleReviewMistakeSpeak(idx, mistake.corrected)
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Mic, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isRecThis) {
                                                stringResource(R.string.mic_tap_to_stop)
                                            } else {
                                                stringResource(R.string.review_speak_prompt)
                                            }
                                        )
                                    }
                                }
                                if (score != null) {
                                    Text(
                                        text = stringResource(R.string.pattern_score, score),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                    Button(
                        onClick = { viewModel.finishSession(onSessionFinished) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                    ) {
                        Text(stringResource(R.string.session_finish_unit))
                    }
                }
            }
        }
    }
}
