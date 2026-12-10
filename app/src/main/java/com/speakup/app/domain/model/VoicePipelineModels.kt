package com.speakup.app.domain.model

sealed interface VoiceError {
    data object NoInternet : VoiceError
    data object MicPermissionDenied : VoiceError
    data object EmptyAudio : VoiceError
    data object NoisyOrUnclearAudio : VoiceError
    data object DailyQuotaReached : VoiceError
    data class Server(val message: String) : VoiceError
}

sealed interface VoicePipelineEvent {
    data class Transcribed(
        val transcript: String,
        val wpm: Int,
        val pauseCount: Int,
        val wordScores: List<PronunciationWordScore> = emptyList()
    ) : VoicePipelineEvent

    data class TutorTextDelta(val delta: String, val accumulatedText: String) : VoicePipelineEvent

    data class GrammarTip(
        val original: String,
        val corrected: String,
        val tip: String,
        val errorType: ErrorType
    ) : VoicePipelineEvent

    data class TutorDone(val fullReply: String, val wasFiltered: Boolean = false) : VoicePipelineEvent
    data class Failed(val error: VoiceError) : VoicePipelineEvent
}

data class ConversationContext(
    val level: CefrLevel,
    val patterns: List<String>,
    val character: String,
    val characterPersonality: String,
    val situation: String,
    val learnerGoal: String,
    val maxTurns: Int = 8,
    val accent: AccentOption = AccentOption.AMERICAN,
    val speed: SpeechSpeedOption = SpeechSpeedOption.NORMAL_1_0X,
    val mode: String = "roleplay"
)
