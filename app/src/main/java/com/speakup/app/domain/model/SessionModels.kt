package com.speakup.app.domain.model

import kotlinx.serialization.Serializable

enum class SessionStep(val stepNumber: Int, val title: String) {
    WARM_UP(1, "Warm-up"),
    PATTERN_INTRO(2, "Pattern Intro"),
    CONTROLLED_DRILL(3, "Controlled Drill"),
    ROLE_PLAY(4, "Role-Play"),
    FEEDBACK_REPORT(5, "Feedback Report"),
    REVIEW(6, "Review")
}

@Serializable
enum class ErrorType(val id: String, val displayLabel: String) {
    TENSE("tense", "Verb Tense"),
    ARTICLE("article", "Articles (a/an/the)"),
    PREPOSITION("preposition", "Prepositions"),
    AGREEMENT("agreement", "Subject-Verb Agreement"),
    WORD_CHOICE("word_choice", "Word Choice"),
    WORD_ORDER("word_order", "Word Order"),
    OTHER("other", "Other")
}

@Serializable
data class PronunciationWordScore(
    val word: String,
    val accuracyScore: Int,
    val phonemes: List<PhonemeScore> = emptyList()
) {
    val needsAttention: Boolean get() = accuracyScore < 60
}

@Serializable
data class PhonemeScore(
    val phoneme: String,
    val accuracyScore: Int
)

@Serializable
data class ChatMessage(
    val id: String,
    val isLearner: Boolean,
    val text: String,
    val timestampMs: Long,
    val wordScores: List<PronunciationWordScore> = emptyList(),
    val isHint: Boolean = false
)

@Serializable
data class DrillFeedback(
    val isCorrect: Boolean,
    val usedPattern: Boolean,
    val correctedSentence: String,
    val tip: String
)

@Serializable
data class FeedbackScores(
    val grammar: Int,
    val vocabulary: Int,
    val fluency: Int,
    val patternUsage: Int
)

@Serializable
data class MistakeItem(
    val id: String = "",
    val original: String,
    val corrected: String,
    val errorType: ErrorType,
    val explanation: String
)

@Serializable
data class PatternUsage(
    val pattern: String,
    val usedCorrectly: Boolean,
    val example: String?
)

@Serializable
data class FeedbackReport(
    val sessionId: String,
    val unitId: String,
    val unitTitle: String,
    val overallScore: Int,
    val scores: FeedbackScores,
    val strengths: List<String>,
    val topMistakes: List<MistakeItem>,
    val patternUsed: List<PatternUsage>,
    val newWordsUsed: List<String>,
    val nextStepAdvice: String,
    val wpm: Int = 112,
    val pauseCount: Int = 2,
    val pronunciationScore: Int = 82,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Serializable
data class ReviewCard(
    val id: String,
    val originalSentence: String,
    val correctedSentence: String,
    val explanation: String,
    val errorType: ErrorType,
    val intervalDays: Int = 1,
    val nextReviewAtMs: Long,
    val timesReviewed: Int = 0,
    val lastResultCorrect: Boolean? = null
)

@Serializable
data class PlacementResult(
    val level: CefrLevel,
    val confidence: Float,
    val reason: String,
    val weakAreas: List<String>
)
