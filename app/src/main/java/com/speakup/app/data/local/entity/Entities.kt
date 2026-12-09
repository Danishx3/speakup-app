package com.speakup.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "lesson_units")
data class LessonUnitEntity(
    @PrimaryKey val id: String,
    val level: String,
    val orderIndex: Int,
    val title: String,
    val goalTrack: String,
    val payloadJson: String,
    val status: String
)

@Entity(tableName = "review_cards")
data class ReviewCardEntity(
    @PrimaryKey val id: String,
    val originalSentence: String,
    val correctedSentence: String,
    val explanation: String,
    val errorType: String,
    val intervalDays: Int,
    val nextReviewAtMs: Long,
    val timesReviewed: Int,
    val lastResultCorrect: Boolean?
)

@Entity(tableName = "session_reports")
data class SessionReportEntity(
    @PrimaryKey val sessionId: String,
    val unitId: String,
    val unitTitle: String,
    val overallScore: Int,
    val grammarScore: Int,
    val vocabularyScore: Int,
    val fluencyScore: Int,
    val patternUsageScore: Int,
    val pronunciationScore: Int,
    val wpm: Int,
    val pauseCount: Int,
    val payloadJson: String,
    val createdAtMs: Long
)

@Entity(tableName = "mistake_history")
data class MistakeHistoryEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val errorType: String,
    val originalSentence: String,
    val correctedSentence: String,
    val createdAtMs: Long
)
