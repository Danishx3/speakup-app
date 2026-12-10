package com.speakup.app.data.remote

import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Streaming

@Serializable
data class WordTimestampDto(
    val word: String,
    val start: Double,
    val end: Double,
    val confidence: Double = 1.0
)

@Serializable
data class FluencyMetricsDto(
    val wpm: Int = 0,
    val pauseCount: Int = 0,
    val totalFillerCount: Int = 0,
    val speakingSeconds: Double = 0.0
)

@Serializable
data class SttResponseDto(
    val transcript: String,
    val words: List<WordTimestampDto> = emptyList(),
    val durationSeconds: Double = 0.0,
    val fluency: FluencyMetricsDto? = null
)

@Serializable
data class ChatTurnDto(
    val role: String,
    val content: String
)

@Serializable
data class ChatRequestDto(
    val transcript: String,
    val history: List<ChatTurnDto>,
    val level: String,
    val patterns: List<String>,
    val character: String,
    val characterPersonality: String,
    val situation: String,
    val learnerGoal: String,
    val maxTurns: Int = 8,
    val accent: String = "en-US",
    val speed: Float = 1.0f,
    val mode: String = "roleplay"
)

@Serializable
data class ChatStreamEventDto(
    val type: String,
    val text: String? = null,
    val index: Int? = null,
    val sentence: String? = null,
    val mimeType: String? = null,
    val audioBase64: String? = null,
    val fullReply: String? = null,
    val filtered: Boolean? = null,
    val hasMistake: Boolean? = null,
    val original: String? = null,
    val corrected: String? = null,
    val tip: String? = null,
    val errorType: String? = null,
    val error: String? = null
)

@Serializable
data class TtsRequestDto(
    val text: String,
    val accent: String = "en-US",
    val speed: Float = 1.0f,
    val mode: String = "roleplay"
)

@Serializable
data class DrillCheckRequestDto(
    val pattern: String,
    val drillPrompt: String,
    val transcript: String
)

@Serializable
data class DrillCheckResponseDto(
    val isCorrect: Boolean,
    val usedPattern: Boolean,
    val correctedSentence: String,
    val tip: String
)

@Serializable
data class FeedbackRequestDto(
    val sessionId: String? = null,
    val level: String,
    val patterns: List<String>,
    val vocabulary: List<String>,
    val transcript: String,
    val words: List<WordTimestampDto>? = null,
    val wpm: Int? = null,
    val pauseCount: Int? = null,
    val fillers: List<String>? = null
)

@Serializable
data class FeedbackScoresDto(
    val grammar: Int,
    val vocabulary: Int,
    val fluency: Int,
    val patternUsage: Int
)

@Serializable
data class FeedbackMistakeDto(
    val original: String,
    val corrected: String,
    val errorType: String,
    val explanation: String
)

@Serializable
data class FeedbackPatternUsedDto(
    val pattern: String,
    val usedCorrectly: Boolean,
    val example: String? = null
)

@Serializable
data class FeedbackResponseDto(
    val sessionId: String? = null,
    val overallScore: Int,
    val scores: FeedbackScoresDto,
    val strengths: List<String> = emptyList(),
    val topMistakes: List<FeedbackMistakeDto> = emptyList(),
    val patternUsed: List<FeedbackPatternUsedDto> = emptyList(),
    val newWordsUsed: List<String> = emptyList(),
    val nextStepAdvice: String,
    val wpm: Int = 110,
    val pauseCount: Int = 0,
    val extraDrillsTriggered: List<String> = emptyList()
)

@Serializable
data class PronunciationPhonemeDto(
    val phoneme: String,
    val accuracyScore: Int
)

@Serializable
data class PronunciationWordDto(
    val word: String,
    val accuracyScore: Int,
    val needsAttention: Boolean = false,
    val phonemes: List<PronunciationPhonemeDto> = emptyList()
)

@Serializable
data class PronunciationResponseDto(
    val overallScore: Int,
    val accuracyScore: Int,
    val fluencyScore: Int,
    val words: List<PronunciationWordDto> = emptyList()
)

@Serializable
data class PlacementRequestDto(
    val questions: List<String>,
    val answers: List<String>,
    val fluencyData: String = "Average pace"
)

@Serializable
data class PlacementResponseDto(
    val level: String,
    val confidence: Float,
    val reason: String,
    val weakAreas: List<String> = emptyList()
)

@Serializable
data class HealthProvidersDto(
    val stt: String = "",
    val llm: String = "",
    val tts: String = "",
    val pronunciation: String = ""
)

@Serializable
data class HealthResponseDto(
    val status: String = "ok",
    val providers: HealthProvidersDto = HealthProvidersDto()
)

interface SpeakUpApiService {
    @GET("health")
    suspend fun checkHealth(): HealthResponseDto
    @Multipart
    @POST("stt")
    suspend fun transcribeAudio(
        @Part audio: MultipartBody.Part,
        @Part("language") language: RequestBody? = null
    ): SttResponseDto

    @Streaming
    @POST("chat")
    suspend fun chatStream(@Body request: ChatRequestDto): ResponseBody

    @Streaming
    @POST("tts")
    suspend fun synthesizeSpeech(@Body request: TtsRequestDto): ResponseBody

    @POST("drill-check")
    suspend fun checkDrill(@Body request: DrillCheckRequestDto): DrillCheckResponseDto

    @POST("feedback")
    suspend fun generateFeedback(@Body request: FeedbackRequestDto): FeedbackResponseDto

    @Multipart
    @POST("pronunciation")
    suspend fun assessPronunciation(
        @Part audio: MultipartBody.Part,
        @Part("referenceText") referenceText: RequestBody,
        @Part("accent") accent: RequestBody? = null
    ): PronunciationResponseDto

    @POST("placement")
    suspend fun assessPlacement(@Body request: PlacementRequestDto): PlacementResponseDto
}
