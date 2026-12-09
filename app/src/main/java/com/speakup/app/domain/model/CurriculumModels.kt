package com.speakup.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class CefrLevel(val code: String, val label: String) {
    A1("A1", "Beginner"),
    A2("A2", "Elementary"),
    B1("B1", "Intermediate"),
    B2("B2", "Upper-Intermediate"),
    C1("C1", "Advanced")
}

@Serializable
enum class GoalTrack(val id: String, val displayTitle: String) {
    DAILY("daily", "Daily Conversation"),
    OFFICE("office", "Workplace & Office"),
    INTERVIEW("interview", "Job Interviews"),
    TRAVEL("travel", "Travel & Dining"),
    IELTS("ielts", "IELTS Speaking")
}

@Serializable
enum class TaskType {
    REPEAT_AFTER_ME,
    SENTENCE_TRANSFORM,
    QUICK_QA,
    PICTURE_DESCRIBE,
    ROLE_PLAY,
    STORYTELLING,
    DEBATE,
    ONE_MINUTE_CHALLENGE,
    FIX_THE_MISTAKE
}

@Serializable
enum class UnitStatus {
    LOCKED,
    UNLOCKED,
    COMPLETED
}

@Serializable
data class PatternItem(
    val id: String,
    val pattern: String,
    val meaning: String,
    val examples: List<String>,
    val audioUrls: List<String> = emptyList()
)

@Serializable
data class VocabularyItem(
    val word: String,
    val meaning: String,
    val exampleSentence: String
)

@Serializable
data class DrillItem(
    val id: String,
    val taskType: TaskType,
    val targetPattern: String,
    val prompt: String,
    val hint: String = "",
    val wrongSentence: String? = null,
    val picturePromptCaption: String? = null,
    val sampleAnswer: String = ""
)

@Serializable
data class RolePlayConfig(
    val character: String,
    val characterPersonality: String,
    val situation: String,
    val learnerGoal: String,
    val maxTurns: Int = 8,
    val openingLine: String = ""
)

@Serializable
data class FinalTask(
    val description: String,
    val successCriteria: List<String>
)

@Serializable
data class LessonUnit(
    val id: String,
    val level: CefrLevel,
    val orderIndex: Int,
    val title: String,
    val goalTrack: GoalTrack,
    val patterns: List<PatternItem>,
    val vocabulary: List<VocabularyItem>,
    val situation: String,
    val warmUpQuestion: String,
    val drills: List<DrillItem>,
    val rolePlay: RolePlayConfig,
    val finalTask: FinalTask,
    val status: UnitStatus = UnitStatus.UNLOCKED,
    val estimatedMinutes: Int = 18
)
