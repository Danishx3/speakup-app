package com.speakup.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class AccentOption(val code: String, val label: String) {
    AMERICAN("en-US", "American English"),
    BRITISH("en-GB", "British English")
}

@Serializable
enum class SpeechSpeedOption(val multiplier: Float, val label: String) {
    SLOW_0_8X(0.8f, "0.8x (Slower)"),
    NORMAL_1_0X(1.0f, "1.0x (Natural)")
}

@Serializable
data class UserProfile(
    val uid: String,
    val displayName: String,
    val email: String,
    val currentLevel: CefrLevel = CefrLevel.B1,
    val goalTrack: GoalTrack = GoalTrack.DAILY,
    val streakDays: Int = 0,
    val totalXp: Int = 0,
    val dailyGoalMinutes: Int = 15,
    val todayPracticedSeconds: Int = 0,
    val accent: AccentOption = AccentOption.AMERICAN,
    val speechSpeed: SpeechSpeedOption = SpeechSpeedOption.NORMAL_1_0X,
    val reminderHour: Int = 19,
    val reminderMinute: Int = 0,
    val reminderEnabled: Boolean = true,
    val saveAudioRecordings: Boolean = false,
    val hasCompletedOnboarding: Boolean = false,
    val hasCompletedPlacement: Boolean = false
)

@Serializable
data class ProgressPoint(
    val dateLabel: String,
    val fluency: Int,
    val grammar: Int,
    val pronunciation: Int
)

@Serializable
data class ErrorTypeStat(
    val errorType: ErrorType,
    val count: Int,
    val extraDrillTriggered: Boolean
)

@Serializable
data class UserProgressStats(
    val streakDays: Int,
    val totalXp: Int,
    val completedSessions: Int,
    val totalSpeakingMinutes: Int,
    val history: List<ProgressPoint>,
    val commonErrors: List<ErrorTypeStat>
)
