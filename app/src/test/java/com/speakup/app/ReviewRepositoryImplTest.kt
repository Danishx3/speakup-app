package com.speakup.app

import com.speakup.app.data.local.dao.ReviewCardDao
import com.speakup.app.data.local.entity.ReviewCardEntity
import com.speakup.app.data.repository.ReviewRepositoryImpl
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ReviewRepositoryImplTest {

    @Test
    fun `correct answer advances spaced repetition interval`() = runTest {
        val dao = mockk<ReviewCardDao>(relaxed = true)
        val card = ReviewCardEntity(
            id = "c1",
            originalSentence = "I have never went",
            correctedSentence = "I have never been",
            explanation = "Use past participle",
            errorType = "TENSE",
            intervalDays = 3,
            nextReviewAtMs = 0L,
            timesReviewed = 1,
            lastResultCorrect = true
        )
        coEvery { dao.getById("c1") } returns card

        val repo = ReviewRepositoryImpl(dao)
        repo.recordAttempt("c1", isCorrect = true)

        coVerify {
            dao.upsert(match { it.id == "c1" && it.intervalDays == 7 && it.timesReviewed == 2 && it.lastResultCorrect == true })
        }
    }

    @Test
    fun `wrong answer resets interval to 1 day`() = runTest {
        val dao = mockk<ReviewCardDao>(relaxed = true)
        val card = ReviewCardEntity(
            id = "c2",
            originalSentence = "If I am you",
            correctedSentence = "If I were you",
            explanation = "Hypothetical conditional",
            errorType = "TENSE",
            intervalDays = 14,
            nextReviewAtMs = 0L,
            timesReviewed = 3,
            lastResultCorrect = true
        )
        coEvery { dao.getById("c2") } returns card

        val repo = ReviewRepositoryImpl(dao)
        repo.recordAttempt("c2", isCorrect = false)

        coVerify {
            dao.upsert(match { it.id == "c2" && it.intervalDays == 1 && it.timesReviewed == 4 && it.lastResultCorrect == false })
        }
    }
}
