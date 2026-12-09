package com.speakup.app.domain.repository

import com.speakup.app.domain.model.AccentOption
import com.speakup.app.domain.model.CefrLevel
import com.speakup.app.domain.model.ChatMessage
import com.speakup.app.domain.model.DrillFeedback
import com.speakup.app.domain.model.ErrorType
import com.speakup.app.domain.model.FeedbackReport
import com.speakup.app.domain.model.GoalTrack
import com.speakup.app.domain.model.LessonUnit
import com.speakup.app.domain.model.PlacementResult
import com.speakup.app.domain.model.ReviewCard
import com.speakup.app.domain.model.SpeechSpeedOption
import com.speakup.app.domain.model.UserProfile
import com.speakup.app.domain.model.UserProgressStats
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val currentUser: Flow<UserProfile?>
    val isSignedIn: Flow<Boolean>

    suspend fun signInWithEmail(email: String, password: String): Result<UserProfile>
    suspend fun signUpWithEmail(name: String, email: String, password: String): Result<UserProfile>
    suspend fun signInWithGoogleIdToken(idToken: String): Result<UserProfile>
    suspend fun signInDemoMode(name: String = "Alex"): Result<UserProfile>
    suspend fun signOut()
    suspend fun deleteAccount(): Result<Unit>
}

interface CurriculumRepository {
    fun observeUnitsByLevel(level: CefrLevel): Flow<List<LessonUnit>>
    fun observeAllUnits(): Flow<List<LessonUnit>>
    suspend fun getUnitById(unitId: String): LessonUnit?
    suspend fun ensureSeeded()
    suspend fun markUnitCompleted(unitId: String)
    suspend fun unlockUpToLevel(level: CefrLevel)
}

interface SessionRepository {
    fun observeRecentReports(): Flow<List<FeedbackReport>>
    suspend fun getLatestReportForUnit(unitId: String): FeedbackReport?
    suspend fun getReportById(sessionId: String): FeedbackReport?
    suspend fun saveReport(report: FeedbackReport)
    suspend fun getRecurringErrorTypes(): Set<ErrorType>
    suspend fun checkDrill(pattern: String, drillPrompt: String, transcript: String): Result<DrillFeedback>
    suspend fun generateSessionFeedback(
        unit: LessonUnit,
        rolePlayMessages: List<ChatMessage>,
        wpm: Int,
        pauseCount: Int,
        fillers: List<String> = emptyList()
    ): Result<FeedbackReport>
    suspend fun submitPlacementTest(
        questions: List<String>,
        answers: List<String>,
        fluencyData: String
    ): Result<PlacementResult>
}

interface ReviewRepository {
    fun observeDueCards(nowMs: Long = System.currentTimeMillis()): Flow<List<ReviewCard>>
    fun observeDueCount(nowMs: Long = System.currentTimeMillis()): Flow<Int>
    suspend fun saveCards(cards: List<ReviewCard>)
    suspend fun recordAttempt(cardId: String, isCorrect: Boolean)
    suspend fun ensureFakeSeeded()
}

interface ProgressRepository {
    fun observeProgressStats(): Flow<UserProgressStats>
}

interface UserPreferencesRepository {
    val userProfile: Flow<UserProfile>
    val backendUrl: Flow<String>
    suspend fun completeOnboarding(goalTrack: GoalTrack)
    suspend fun setPlacementResult(level: CefrLevel)
    suspend fun updateGoalTrack(goalTrack: GoalTrack)
    suspend fun updateAccent(accent: AccentOption)
    suspend fun updateSpeechSpeed(speed: SpeechSpeedOption)
    suspend fun updateDailyGoalMinutes(minutes: Int)
    suspend fun updateReminder(enabled: Boolean, hour: Int, minute: Int)
    suspend fun updateSaveAudioRecordings(optIn: Boolean)
    suspend fun recordSessionCompletion(xpEarned: Int, practicedSeconds: Int)
    suspend fun updateBackendUrl(url: String)
    suspend fun testBackendConnection(url: String): Result<String>
}
