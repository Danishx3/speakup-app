package com.speakup.app.domain.service

import com.speakup.app.data.local.entity.MistakeHistoryEntity
import com.speakup.app.domain.model.DrillItem
import com.speakup.app.domain.model.ErrorType
import com.speakup.app.domain.model.TaskType

object ExtraDrillGenerator {

    fun findRecurringErrorTypes(
        mistakes: List<MistakeHistoryEntity>,
        minDistinctSessions: Int = 3
    ): Set<ErrorType> {
        return mistakes
            .groupBy { entity ->
                ErrorType.entries.firstOrNull { it.name == entity.errorType } ?: ErrorType.OTHER
            }
            .filterValues { entries ->
                entries.map { it.sessionId }.distinct().size >= minDistinctSessions
            }
            .keys
    }

    fun drillsForErrorTypes(errorTypes: Set<ErrorType>): List<DrillItem> {
        return errorTypes.mapNotNull { type ->
            when (type) {
                ErrorType.TENSE -> DrillItem(
                    id = "extra-tense",
                    taskType = TaskType.FIX_THE_MISTAKE,
                    targetPattern = "Extra Practice • Verb Tense",
                    prompt = "Fix the verb tense aloud:",
                    wrongSentence = "She has never saw the ocean before.",
                    hint = "Use the past participle 'seen' after 'has never'.",
                    sampleAnswer = "She has never seen the ocean before."
                )
                ErrorType.ARTICLE -> DrillItem(
                    id = "extra-article",
                    taskType = TaskType.FIX_THE_MISTAKE,
                    targetPattern = "Extra Practice • Articles (a/an/the)",
                    prompt = "Add the missing article aloud:",
                    wrongSentence = "That was best coffee I have ever had.",
                    hint = "Use 'the' before superlatives like 'best'.",
                    sampleAnswer = "That was the best coffee I have ever had."
                )
                ErrorType.PREPOSITION -> DrillItem(
                    id = "extra-preposition",
                    taskType = TaskType.FIX_THE_MISTAKE,
                    targetPattern = "Extra Practice • Prepositions",
                    prompt = "Correct the preposition aloud:",
                    wrongSentence = "I arrived to the airport two hours early.",
                    hint = "Use 'at' for arrival at a specific building or place.",
                    sampleAnswer = "I arrived at the airport two hours early."
                )
                ErrorType.AGREEMENT -> DrillItem(
                    id = "extra-agreement",
                    taskType = TaskType.FIX_THE_MISTAKE,
                    targetPattern = "Extra Practice • Subject-Verb Agreement",
                    prompt = "Fix the subject-verb agreement aloud:",
                    wrongSentence = "Everyone in the office have been very helpful.",
                    hint = "'Everyone' takes a singular verb ('has').",
                    sampleAnswer = "Everyone in the office has been very helpful."
                )
                ErrorType.WORD_CHOICE -> DrillItem(
                    id = "extra-word-choice",
                    taskType = TaskType.FIX_THE_MISTAKE,
                    targetPattern = "Extra Practice • Word Choice",
                    prompt = "Choose the right word form aloud:",
                    wrongSentence = "I felt very boring during the long flight.",
                    hint = "Use '-ed' ('bored') for how you feel.",
                    sampleAnswer = "I felt very bored during the long flight."
                )
                ErrorType.WORD_ORDER -> DrillItem(
                    id = "extra-word-order",
                    taskType = TaskType.FIX_THE_MISTAKE,
                    targetPattern = "Extra Practice • Word Order",
                    prompt = "Put the words in natural English order aloud:",
                    wrongSentence = "I have visited never Canada before.",
                    hint = "Place 'never' between 'have' and 'visited'.",
                    sampleAnswer = "I have never visited Canada before."
                )
                ErrorType.OTHER -> null
            }
        }
    }
}
