package com.speakup.app

import com.google.firebase.firestore.FirebaseFirestore
import com.speakup.app.data.local.dao.LessonUnitDao
import com.speakup.app.data.local.dao.MistakeHistoryDao
import com.speakup.app.data.local.dao.SessionReportDao
import com.speakup.app.data.local.entity.LessonUnitEntity
import com.speakup.app.data.remote.DrillCheckResponseDto
import com.speakup.app.data.remote.FeedbackMistakeDto
import com.speakup.app.data.remote.FeedbackPatternUsedDto
import com.speakup.app.data.remote.FeedbackResponseDto
import com.speakup.app.data.remote.FeedbackScoresDto
import com.speakup.app.data.remote.SpeakUpApiService
import com.speakup.app.data.repository.CurriculumRepositoryImpl
import com.speakup.app.data.repository.SessionRepositoryImpl
import com.speakup.app.data.seed.CurriculumSeedData
import com.speakup.app.domain.model.ChatMessage
import com.speakup.app.domain.model.ErrorType
import com.speakup.app.domain.model.UnitStatus
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4SessionAndCurriculumTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun `markUnitCompleted marks unit done and unlocks next locked unit`() = runTest {
        val dao = mockk<LessonUnitDao>(relaxed = true)
        val firestore = mockk<FirebaseFirestore>(relaxed = true)

        val b12 = CurriculumSeedData.seedUnits.first { it.id == "B1-2" }
        val b13 = CurriculumSeedData.seedUnits.first { it.id == "B1-3" }
        val entities = listOf(
            LessonUnitEntity(b12.id, b12.level.name, b12.orderIndex, b12.title, b12.goalTrack.name, json.encodeToString(b12), UnitStatus.UNLOCKED.name),
            LessonUnitEntity(b13.id, b13.level.name, b13.orderIndex, b13.title, b13.goalTrack.name, json.encodeToString(b13), UnitStatus.LOCKED.name)
        )
        every { dao.observeAll() } returns flowOf(entities)

        val repo = CurriculumRepositoryImpl(dao, firestore, json)
        repo.markUnitCompleted("B1-2")

        coVerify { dao.updateStatus("B1-2", UnitStatus.COMPLETED.name) }
        coVerify { dao.updateStatus("B1-3", UnitStatus.UNLOCKED.name) }
    }

    @Test
    fun `checkDrill and generateSessionFeedback call backend and persist report`() = runTest {
        val reportDao = mockk<SessionReportDao>(relaxed = true)
        val mistakeDao = mockk<MistakeHistoryDao>(relaxed = true)
        val api = mockk<SpeakUpApiService>()

        coEvery { api.checkDrill(any()) } returns DrillCheckResponseDto(
            isCorrect = true,
            usedPattern = true,
            correctedSentence = "Have you ever been to Kyoto?",
            tip = "Great use of 'Have you ever'!"
        )
        coEvery { api.generateFeedback(any()) } returns FeedbackResponseDto(
            sessionId = "B1-1-123",
            overallScore = 88,
            scores = FeedbackScoresDto(84, 90, 87, 91),
            strengths = listOf("Natural flow", "Used target pattern twice"),
            topMistakes = listOf(
                FeedbackMistakeDto(
                    original = "I have never went",
                    corrected = "I have never been",
                    errorType = "tense",
                    explanation = "Use 'been' with 'have never'."
                )
            ),
            patternUsed = listOf(FeedbackPatternUsedDto("I've never…", true, "I've never been")),
            newWordsUsed = listOf("memorable"),
            nextStepAdvice = "Keep practicing past participles!",
            wpm = 120,
            pauseCount = 1
        )

        val repo = SessionRepositoryImpl(reportDao, mistakeDao, api, json)
        val drillRes = repo.checkDrill("Have you ever…?", "Ask about travel", "Have you ever been to Kyoto?")
        assertTrue(drillRes.isSuccess)
        assertTrue(drillRes.getOrThrow().isCorrect)

        val unit = CurriculumSeedData.seedUnits.first { it.id == "B1-1" }
        val messages = listOf(
            ChatMessage("1", isLearner = false, text = "Have you ever traveled?", timestampMs = 1L),
            ChatMessage("2", isLearner = true, text = "I have never went to Japan.", timestampMs = 2L)
        )
        val fbRes = repo.generateSessionFeedback(unit, messages, wpm = 120, pauseCount = 1)
        assertTrue(fbRes.isSuccess)
        val report = fbRes.getOrThrow()
        assertEquals(88, report.overallScore)
        assertEquals(ErrorType.TENSE, report.topMistakes.first().errorType)

        coVerify { reportDao.upsert(match { it.sessionId == "B1-1-123" && it.overallScore == 88 }) }
        coVerify { mistakeDao.insertAll(match { it.size == 1 && it.first().errorType == "TENSE" }) }
    }
}
