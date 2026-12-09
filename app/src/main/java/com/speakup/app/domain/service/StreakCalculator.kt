package com.speakup.app.domain.service

import java.time.LocalDate

data class StreakUpdateResult(
    val newStreakDays: Int,
    val newTodayPracticedSeconds: Int,
    val updatedPracticeDate: String
)

object StreakCalculator {

    fun updateForPractice(
        lastPracticeDate: String?,
        today: LocalDate,
        currentStreakDays: Int,
        currentTodaySeconds: Int,
        addedSeconds: Int
    ): StreakUpdateResult {
        val todayStr = today.toString()
        val parsedLast = lastPracticeDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

        return when {
            parsedLast == today -> StreakUpdateResult(
                newStreakDays = currentStreakDays.coerceAtLeast(1),
                newTodayPracticedSeconds = currentTodaySeconds + addedSeconds,
                updatedPracticeDate = todayStr
            )
            parsedLast == today.minusDays(1) -> StreakUpdateResult(
                newStreakDays = currentStreakDays + 1,
                newTodayPracticedSeconds = addedSeconds,
                updatedPracticeDate = todayStr
            )
            else -> StreakUpdateResult(
                newStreakDays = 1,
                newTodayPracticedSeconds = addedSeconds,
                updatedPracticeDate = todayStr
            )
        }
    }
}
