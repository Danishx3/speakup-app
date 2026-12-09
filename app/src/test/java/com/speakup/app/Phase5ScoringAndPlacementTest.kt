package com.speakup.app

import com.google.firebase.firestore.FirebaseFirestore
import com.speakup.app.data.local.dao.LessonUnitDao
import com.speakup.app.data.local.dao.MistakeHistoryDao
import com.speakup.app.data.local.dao.SessionReportDao
import com.speakup.app.data.local.entity.LessonUnitEntity
import com.speakup.app.data.local.entity.MistakeHistoryEntity
import com.speakup.app.data.remote.PlacementResponseDto
import com.speakup.app.data.remote.SpeakUpApiService
import com.speakup.app.data.repository.CurriculumRepositoryImpl
import com.speakup.app.data.repository.SessionRepositoryImpl
import com.speakup.app.data.seed.CurriculumSeedData
import com.speakup.app.domain.model.CefrLevel
import com.speakup.app.domain.model.ErrorType
import com.speakup.app.domain.model.UnitStatus
import com.speakup.app.domain.service.ExtraDrillGenerator
import com.speakup.app.domain.service.FluencyScorer
import com.speakup.app.domain.service.TimedWord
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

class Phase5ScoringAndPlacementTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun `FluencyScorer computes wpm, pauses over 2s, and multi-word fillers`() {
        val words = listOf(
            TimedWord("Um", 0.0, 0.4),
            TimedWord("I", 0.5, 0.7),
            TimedWord("you", 3.1, 3.3), // 2.4s pause
            TimedWord("know", 3.35, 3.6),
            TimedWord("like", 3.7, 4.0),
            TimedWord("hiking", 4.1, 4.7)
        )
        val summary = FluencyScorer.calculate(words, durationSeconds = 6.0)
        assertEquals(60, summary.wpm)
        assertEquals(1, summary.pauseCount)
        assertEquals(1, summary.fillers["um"])
        assertEquals(1, summary.fillers["you know"])
        assertEquals(1, summary.fillers["like"])
        assertEquals(3, summary.totalFillerCount)
    }

    @Test
    fun `ExtraDrillGenerator triggers extra drills only when errorType appears in 3+ sessions`() {
        val mistakes = listOf(
            MistakeHistoryEntity("1", "s1", ErrorType.TENSE.name, "a", "b", 1L),
            MistakeHistoryEntity("2", "s2", ErrorType.TENSE.name, "a", "b", 2L),
            MistakeHistoryEntity("3", "s3", ErrorType.TENSE.name, "a", "b", 3L),
            MistakeHistoryEntity("4", "s1", ErrorType.ARTICLE.name, "a", "b", 4L),
            MistakeHistoryEntity("5", "s1", ErrorType.ARTICLE.name, "a", "b", 5L) // same session!
        )

        val recurring = ExtraDrillGenerator.findRecurringErrorTypes(mistakes)
        assertEquals(setOf(ErrorType.TENSE), recurring)

        val drills = ExtraDrillGenerator.drillsForErrorTypes(recurring)
        assertEquals(1, drills.size)
        assertEquals("extra-tense", drills.first().id)
    }

    @Test
    fun `submitPlacementTest maps backend response to CefrLevel`() = runTest {
        val reportDao = mockk<SessionReportDao>(relaxed = true)
        val mistakeDao = mockk<MistakeHistoryDao>(relaxed = true)
        val api = mockk<SpeakUpApiService>()

        coEvery { api.assessPlacement(any()) } returns PlacementResponseDto(
            level = "B2",
            confidence = 0.91f,
            reason = "Strong range of vocabulary and complex clauses.",
            weakAreas = listOf("Prepositions")
        )

        val repo = SessionRepositoryImpl(reportDao, mistakeDao, api, json)
        val res = repo.submitPlacementTest(listOf("Q1"), listOf("Answer 1"), "130 WPM")
        assertTrue(res.isSuccess)
        assertEquals(CefrLevel.B2, res.getOrThrow().level)
    }

    @Test
    fun `unlockUpToLevel unlocks placed level and completes prior locked units`() = runTest {
        val dao = mockk<LessonUnitDao>(relaxed = true)
        val firestore = mockk<FirebaseFirestore>()
        every { firestore.collection("curriculum") } throws IllegalStateException("Offline in unit test")

        val a1 = CurriculumSeedData.seedUnits.first { it.id == "A1-1" }
        val b1 = CurriculumSeedData.seedUnits.first { it.id == "B1-1" }
        val b2 = CurriculumSeedData.seedUnits.first { it.id == "B2-1" }
        coEvery { dao.count() } returns 3
        every { dao.observeAll() } returns flowOf(
            listOf(
                LessonUnitEntity(a1.id, a1.level.name, a1.orderIndex, a1.title, a1.goalTrack.name, json.encodeToString(a1), UnitStatus.LOCKED.name),
                LessonUnitEntity(b1.id, b1.level.name, b1.orderIndex, b1.title, b1.goalTrack.name, json.encodeToString(b1), UnitStatus.LOCKED.name),
                LessonUnitEntity(b2.id, b2.level.name, b2.orderIndex, b2.title, b2.goalTrack.name, json.encodeToString(b2), UnitStatus.LOCKED.name)
            )
        )

        val repo = CurriculumRepositoryImpl(dao, firestore, json)
        repo.unlockUpToLevel(CefrLevel.B1)

        coVerify { dao.updateStatus("A1-1", UnitStatus.COMPLETED.name) }
        coVerify { dao.updateStatus("B1-1", UnitStatus.UNLOCKED.name) }
        coVerify(exactly = 0) { dao.updateStatus("B2-1", any()) }
    }
}
