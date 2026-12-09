package com.speakup.app.domain.repository

import com.speakup.app.domain.model.AccentOption
import com.speakup.app.domain.model.ChatMessage
import com.speakup.app.domain.model.ConversationContext
import com.speakup.app.domain.model.PronunciationWordScore
import com.speakup.app.domain.model.SpeechSpeedOption
import com.speakup.app.domain.model.VoiceError
import com.speakup.app.domain.model.VoicePipelineEvent
import kotlinx.coroutines.flow.Flow
import java.io.File

data class SttTranscriptResult(
    val transcript: String,
    val wpm: Int,
    val pauseCount: Int
)

interface VoicePipelineRepository {
    fun runVoiceTurn(
        wavFile: File,
        history: List<ChatMessage>,
        context: ConversationContext,
        saveAudioOptIn: Boolean
    ): Flow<VoicePipelineEvent>

    suspend fun transcribeOnly(
        wavFile: File,
        saveAudioOptIn: Boolean
    ): Result<SttTranscriptResult>

    suspend fun assessPronunciation(
        wavFile: File,
        referenceText: String,
        accent: AccentOption,
        saveAudioOptIn: Boolean
    ): Result<List<PronunciationWordScore>>

    suspend fun speakText(
        text: String,
        accent: AccentOption,
        speed: SpeechSpeedOption
    ): VoiceError?

    suspend fun stopPlayback()
}
