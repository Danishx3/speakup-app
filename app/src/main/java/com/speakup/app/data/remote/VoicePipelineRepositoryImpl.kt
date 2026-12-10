package com.speakup.app.data.remote

import com.speakup.app.data.audio.VoiceAudioPlayer
import com.speakup.app.data.audio.VoiceAudioRecorder
import com.speakup.app.domain.model.AccentOption
import com.speakup.app.domain.model.ChatMessage
import com.speakup.app.domain.model.ConversationContext
import com.speakup.app.domain.model.ErrorType
import com.speakup.app.domain.model.PhonemeScore
import com.speakup.app.domain.model.PronunciationWordScore
import com.speakup.app.domain.model.SpeechSpeedOption
import com.speakup.app.domain.model.VoiceError
import com.speakup.app.domain.model.VoicePipelineEvent
import com.speakup.app.domain.repository.SttTranscriptResult
import com.speakup.app.domain.repository.VoicePipelineRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoicePipelineRepositoryImpl @Inject constructor(
    private val apiService: SpeakUpApiService,
    private val audioPlayer: VoiceAudioPlayer,
    private val audioRecorder: VoiceAudioRecorder,
    private val json: Json
) : VoicePipelineRepository {

    override fun runVoiceTurn(
        wavFile: File,
        history: List<ChatMessage>,
        context: ConversationContext,
        saveAudioOptIn: Boolean
    ): Flow<VoicePipelineEvent> = flow {
        try {
            // 1. Upload recorded WAV audio to /stt
            val audioPart = MultipartBody.Part.createFormData(
                name = "audio",
                filename = wavFile.name,
                body = wavFile.asRequestBody("audio/wav".toMediaType())
            )
            val langBody = "en".toRequestBody("text/plain".toMediaType())
            val sttResponse = apiService.transcribeAudio(audioPart, langBody)

            if (sttResponse.transcript.isBlank()) {
                emit(VoicePipelineEvent.Failed(VoiceError.NoisyOrUnclearAudio))
                return@flow
            }

            // Optional parallel/subsequent pronunciation score on user's spoken line
            val wordScores = runCatching {
                val pronPart = MultipartBody.Part.createFormData(
                    name = "audio",
                    filename = wavFile.name,
                    body = wavFile.asRequestBody("audio/wav".toMediaType())
                )
                val refBody = sttResponse.transcript.toRequestBody("text/plain".toMediaType())
                val accentBody = context.accent.code.toRequestBody("text/plain".toMediaType())
                apiService.assessPronunciation(pronPart, refBody, accentBody).words.map { w ->
                    PronunciationWordScore(
                        word = w.word,
                        accuracyScore = w.accuracyScore,
                        phonemes = w.phonemes.map { PhonemeScore(it.phoneme, it.accuracyScore) }
                    )
                }
            }.getOrDefault(emptyList())

            emit(
                VoicePipelineEvent.Transcribed(
                    transcript = sttResponse.transcript,
                    wpm = sttResponse.fluency?.wpm ?: 0,
                    pauseCount = sttResponse.fluency?.pauseCount ?: 0,
                    wordScores = wordScores
                )
            )

            // 2. Stream /chat NDJSON and queue each TTS audio chunk immediately
            audioPlayer.resetQueue()
            val chatRequest = ChatRequestDto(
                transcript = sttResponse.transcript,
                history = history.filter { !it.isHint }.map { msg ->
                    ChatTurnDto(
                        role = if (msg.isLearner) "user" else "assistant",
                        content = msg.text
                    )
                },
                level = context.level.code,
                patterns = context.patterns,
                character = context.character,
                characterPersonality = context.characterPersonality,
                situation = context.situation,
                learnerGoal = context.learnerGoal,
                maxTurns = context.maxTurns,
                accent = context.accent.code,
                speed = context.speed.multiplier,
                mode = context.mode
            )

            val responseBody = apiService.chatStream(chatRequest)
            val source = responseBody.source()
            val textBuilder = StringBuilder()

            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (line.isBlank()) continue
                val event = runCatching {
                    json.decodeFromString<ChatStreamEventDto>(line)
                }.getOrNull() ?: continue

                when (event.type) {
                    "text_delta" -> {
                        val delta = event.text.orEmpty()
                        if (delta.isNotEmpty()) {
                            textBuilder.append(delta)
                            emit(VoicePipelineEvent.TutorTextDelta(delta, textBuilder.toString()))
                        }
                    }
                    "audio_chunk" -> {
                        val b64 = event.audioBase64
                        if (!b64.isNullOrBlank()) {
                            val bytes = java.util.Base64.getDecoder().decode(b64)
                            audioPlayer.enqueueAudioBytes(
                                bytes = bytes,
                                mimeType = event.mimeType ?: "audio/mpeg",
                                speed = context.speed.multiplier
                            )
                        }
                    }
                    "grammar_tip" -> {
                        if (event.hasMistake == true && !event.corrected.isNullOrBlank()) {
                            val type = ErrorType.entries.firstOrNull { it.id == event.errorType }
                                ?: ErrorType.OTHER
                            emit(
                                VoicePipelineEvent.GrammarTip(
                                    original = event.original.orEmpty(),
                                    corrected = event.corrected,
                                    tip = event.tip.orEmpty(),
                                    errorType = type
                                )
                            )
                        }
                    }
                    "done" -> {
                        emit(
                            VoicePipelineEvent.TutorDone(
                                fullReply = event.fullReply ?: textBuilder.toString(),
                                wasFiltered = event.filtered == true
                            )
                        )
                    }
                    "error" -> {
                        emit(
                            VoicePipelineEvent.Failed(
                                VoiceError.Server(event.error ?: "Tutor response failed.")
                            )
                        )
                    }
                }
            }
        } catch (t: Throwable) {
            emit(VoicePipelineEvent.Failed(mapThrowableToVoiceError(t)))
        } finally {
            audioRecorder.cleanupFileIfNotSaved(wavFile, saveAudioOptIn)
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun transcribeOnly(
        wavFile: File,
        saveAudioOptIn: Boolean
    ): Result<SttTranscriptResult> = withContext(Dispatchers.IO) {
        try {
            val audioPart = MultipartBody.Part.createFormData(
                name = "audio",
                filename = wavFile.name,
                body = wavFile.asRequestBody("audio/wav".toMediaType())
            )
            val resp = apiService.transcribeAudio(audioPart)
            if (resp.transcript.isBlank()) {
                Result.failure(IllegalStateException("I couldn't hear that clearly, please try again."))
            } else {
                Result.success(
                    SttTranscriptResult(
                        transcript = resp.transcript,
                        wpm = resp.fluency?.wpm ?: 0,
                        pauseCount = resp.fluency?.pauseCount ?: 0
                    )
                )
            }
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            audioRecorder.cleanupFileIfNotSaved(wavFile, saveAudioOptIn)
        }
    }

    override suspend fun assessPronunciation(
        wavFile: File,
        referenceText: String,
        accent: AccentOption,
        saveAudioOptIn: Boolean
    ): Result<List<PronunciationWordScore>> = withContext(Dispatchers.IO) {
        try {
            val part = MultipartBody.Part.createFormData(
                name = "audio",
                filename = wavFile.name,
                body = wavFile.asRequestBody("audio/wav".toMediaType())
            )
            val refBody = referenceText.toRequestBody("text/plain".toMediaType())
            val accentBody = accent.code.toRequestBody("text/plain".toMediaType())
            val resp = apiService.assessPronunciation(part, refBody, accentBody)
            Result.success(
                resp.words.map { w ->
                    PronunciationWordScore(
                        word = w.word,
                        accuracyScore = w.accuracyScore,
                        phonemes = w.phonemes.map { PhonemeScore(it.phoneme, it.accuracyScore) }
                    )
                }
            )
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            audioRecorder.cleanupFileIfNotSaved(wavFile, saveAudioOptIn)
        }
    }

    override suspend fun speakText(
        text: String,
        accent: AccentOption,
        speed: SpeechSpeedOption
    ): VoiceError? = withContext(Dispatchers.IO) {
        try {
            val body = apiService.synthesizeSpeech(
                TtsRequestDto(
                    text = text,
                    accent = accent.code,
                    speed = speed.multiplier
                )
            )
            val mimeType = body.contentType()?.toString() ?: "audio/mpeg"
            val bytes = body.bytes()
            audioPlayer.playSingle(bytes, mimeType, speed.multiplier)
            null
        } catch (t: Throwable) {
            mapThrowableToVoiceError(t)
        }
    }

    override suspend fun stopPlayback() {
        audioPlayer.stop()
    }

    private fun mapThrowableToVoiceError(t: Throwable): VoiceError {
        return when (t) {
            is HttpException -> {
                val errBody = runCatching { t.response()?.errorBody()?.string() }.getOrNull().orEmpty()
                when {
                    t.code() == 422 || errBody.contains("empty_or_noisy_audio") ->
                        VoiceError.NoisyOrUnclearAudio
                    t.code() == 429 && errBody.contains("daily_limit_reached") ->
                        VoiceError.DailyQuotaReached
                    else -> VoiceError.Server("Server returned ${t.code()}")
                }
            }
            is IOException -> VoiceError.NoInternet
            else -> VoiceError.Server(t.localizedMessage ?: "Unexpected voice error")
        }
    }
}
