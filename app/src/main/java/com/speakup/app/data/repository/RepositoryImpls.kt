package com.speakup.app.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.speakup.app.data.local.UserPreferencesDataSource
import com.speakup.app.data.local.dao.LessonUnitDao
import com.speakup.app.data.local.dao.MistakeHistoryDao
import com.speakup.app.data.local.dao.ReviewCardDao
import com.speakup.app.data.local.dao.SessionReportDao
import com.speakup.app.data.local.entity.LessonUnitEntity
import com.speakup.app.data.local.entity.MistakeHistoryEntity
import com.speakup.app.data.local.entity.ReviewCardEntity
import com.speakup.app.data.local.entity.SessionReportEntity
import com.speakup.app.data.remote.DrillCheckRequestDto
import com.speakup.app.data.remote.DynamicBackendUrlInterceptor
import com.speakup.app.data.remote.FeedbackRequestDto
import com.speakup.app.data.remote.FirebaseAuthDataSource
import com.speakup.app.data.remote.PlacementRequestDto
import com.speakup.app.data.remote.SpeakUpApiService
import com.speakup.app.domain.service.ExtraDrillGenerator
import com.speakup.app.data.seed.FakeSpeakUpData
import com.speakup.app.domain.model.AccentOption
import com.speakup.app.domain.model.CefrLevel
import com.speakup.app.domain.model.ChatMessage
import com.speakup.app.domain.model.DrillFeedback
import com.speakup.app.domain.model.ErrorType
import com.speakup.app.domain.model.ErrorTypeStat
import com.speakup.app.domain.model.FeedbackReport
import com.speakup.app.domain.model.FeedbackScores
import com.speakup.app.domain.model.GoalTrack
import com.speakup.app.domain.model.LessonUnit
import com.speakup.app.domain.model.MistakeItem
import com.speakup.app.domain.model.PatternUsage
import com.speakup.app.domain.model.PlacementResult
import com.speakup.app.domain.model.ProgressPoint
import com.speakup.app.domain.model.ReviewCard
import com.speakup.app.domain.model.SpeechSpeedOption
import com.speakup.app.domain.model.UnitStatus
import com.speakup.app.domain.model.UserProfile
import com.speakup.app.domain.model.UserProgressStats
import com.speakup.app.domain.repository.AuthRepository
import com.speakup.app.domain.repository.CurriculumRepository
import com.speakup.app.domain.repository.ProgressRepository
import com.speakup.app.domain.repository.ReviewRepository
import com.speakup.app.domain.repository.SessionRepository
import com.speakup.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val firebaseAuth: FirebaseAuthDataSource,
    private val preferences: UserPreferencesDataSource
) : AuthRepository {

    override val currentUser: Flow<UserProfile?> = combine(
        firebaseAuth.authStateFlow,
        preferences.isDemoSignedIn,
        preferences.userProfile
    ) { fbUser, demoSignedIn, profile ->
        when {
            fbUser != null -> profile.copy(
                uid = fbUser.uid,
                displayName = fbUser.displayName?.takeIf { it.isNotBlank() } ?: profile.displayName,
                email = fbUser.email?.takeIf { it.isNotBlank() } ?: profile.email
            )
            demoSignedIn -> profile
            else -> null
        }
    }

    override val isSignedIn: Flow<Boolean> = currentUser.map { it != null }

    override suspend fun signInWithEmail(email: String, password: String): Result<UserProfile> {
        return runCatching {
            val fbUser = firebaseAuth.signInWithEmail(email.trim(), password)
            val profile = preferences.userProfile.first()
            profile.copy(
                uid = fbUser.uid,
                displayName = fbUser.displayName ?: email.substringBefore("@"),
                email = fbUser.email ?: email
            )
        }
    }

    override suspend fun signUpWithEmail(name: String, email: String, password: String): Result<UserProfile> {
        return runCatching {
            val fbUser = firebaseAuth.signUpWithEmail(name.trim(), email.trim(), password)
            val profile = preferences.userProfile.first()
            profile.copy(
                uid = fbUser.uid,
                displayName = name.trim().ifBlank { email.substringBefore("@") },
                email = fbUser.email ?: email
            )
        }
    }

    override suspend fun signInWithGoogleIdToken(idToken: String): Result<UserProfile> {
        return runCatching {
            val fbUser = firebaseAuth.signInWithGoogleIdToken(idToken)
            val profile = preferences.userProfile.first()
            profile.copy(
                uid = fbUser.uid,
                displayName = fbUser.displayName ?: profile.displayName,
                email = fbUser.email ?: profile.email
            )
        }
    }

    override suspend fun signInDemoMode(name: String): Result<UserProfile> {
        return runCatching {
            preferences.setDemoSignedIn(true, name = name, email = "${name.lowercase()}@speakup.demo")
            preferences.userProfile.first()
        }
    }

    override suspend fun signOut() {
        firebaseAuth.signOut()
        preferences.setDemoSignedIn(false)
    }

    override suspend fun deleteAccount(): Result<Unit> {
        return runCatching {
            runCatching { firebaseAuth.deleteAccount() }
            preferences.clearAll()
        }
    }
}

@Singleton
class CurriculumRepositoryImpl @Inject constructor(
    private val dao: LessonUnitDao,
    private val firestore: FirebaseFirestore,
    private val json: Json
) : CurriculumRepository {

    override fun observeUnitsByLevel(level: CefrLevel): Flow<List<LessonUnit>> {
        return dao.observeByLevel(level.name).map { list ->
            list.map { it.toDomain() }
        }
    }

    override fun observeAllUnits(): Flow<List<LessonUnit>> {
        return dao.observeAll().map { list ->
            list.map { it.toDomain() }
        }
    }

    override suspend fun getUnitById(unitId: String): LessonUnit? {
        ensureSeeded()
        return dao.getById(unitId)?.toDomain()
    }

    override suspend fun ensureSeeded() {
        if (dao.count() == 0) {
            val entities = FakeSpeakUpData.seedUnits.map { unit ->
                LessonUnitEntity(
                    id = unit.id,
                    level = unit.level.name,
                    orderIndex = unit.orderIndex,
                    title = unit.title,
                    goalTrack = unit.goalTrack.name,
                    payloadJson = json.encodeToString(unit),
                    status = unit.status.name
                )
            }
            dao.upsertAll(entities)
        }
        // Best-effort Firestore curriculum refresh (silently skips when offline or unconfigured)
        runCatching {
            withTimeoutOrNull(4_000L) {
                val snap = firestore.collection("curriculum").get().await()
                val remoteUnits = snap.documents.mapNotNull { doc ->
                    val rawJson = doc.getString("payloadJson") ?: return@mapNotNull null
                    runCatching { json.decodeFromString<LessonUnit>(rawJson) }.getOrNull()
                }
                if (remoteUnits.isNotEmpty()) {
                    val merged = remoteUnits.map { unit ->
                        val existingStatus = dao.getById(unit.id)?.status ?: unit.status.name
                        LessonUnitEntity(
                            id = unit.id,
                            level = unit.level.name,
                            orderIndex = unit.orderIndex,
                            title = unit.title,
                            goalTrack = unit.goalTrack.name,
                            payloadJson = json.encodeToString(unit),
                            status = existingStatus
                        )
                    }
                    dao.upsertAll(merged)
                }
            }
        }
    }

    override suspend fun markUnitCompleted(unitId: String) {
        dao.updateStatus(unitId, UnitStatus.COMPLETED.name)
        val all = dao.observeAll().first()
        val currentIdx = all.indexOfFirst { it.id == unitId }
        if (currentIdx >= 0 && currentIdx + 1 < all.size) {
            val next = all[currentIdx + 1]
            if (next.status == UnitStatus.LOCKED.name) {
                dao.updateStatus(next.id, UnitStatus.UNLOCKED.name)
            }
        }
    }

    override suspend fun unlockUpToLevel(level: CefrLevel) {
        ensureSeeded()
        val all = dao.observeAll().first()
        all.forEach { entity ->
            val unitLevel = CefrLevel.entries.firstOrNull { it.name == entity.level } ?: CefrLevel.B1
            if (unitLevel.ordinal < level.ordinal && entity.status == UnitStatus.LOCKED.name) {
                dao.updateStatus(entity.id, UnitStatus.COMPLETED.name)
            } else if (unitLevel == level && entity.orderIndex == 1 && entity.status == UnitStatus.LOCKED.name) {
                dao.updateStatus(entity.id, UnitStatus.UNLOCKED.name)
            }
        }
    }

    private fun LessonUnitEntity.toDomain(): LessonUnit {
        val decoded = json.decodeFromString<LessonUnit>(payloadJson)
        val currentStatus = UnitStatus.entries.firstOrNull { it.name == status } ?: decoded.status
        return decoded.copy(status = currentStatus)
    }
}

@Singleton
class SessionRepositoryImpl @Inject constructor(
    private val reportDao: SessionReportDao,
    private val mistakeDao: MistakeHistoryDao,
    private val apiService: SpeakUpApiService,
    private val json: Json
) : SessionRepository {

    override fun observeRecentReports(): Flow<List<FeedbackReport>> {
        return reportDao.observeAll().map { entities ->
            entities.map { json.decodeFromString<FeedbackReport>(it.payloadJson) }
        }
    }

    override suspend fun getLatestReportForUnit(unitId: String): FeedbackReport? {
        val entity = reportDao.getLatestForUnit(unitId)
        return entity?.let { json.decodeFromString<FeedbackReport>(it.payloadJson) }
            ?: FakeSpeakUpData.fakeFeedbackReport(unitId = unitId)
    }

    override suspend fun getReportById(sessionId: String): FeedbackReport? {
        val entity = reportDao.getById(sessionId)
        return entity?.let { json.decodeFromString<FeedbackReport>(it.payloadJson) }
            ?: FakeSpeakUpData.fakeFeedbackReport()
    }

    override suspend fun saveReport(report: FeedbackReport) {
        reportDao.upsert(
            SessionReportEntity(
                sessionId = report.sessionId,
                unitId = report.unitId,
                unitTitle = report.unitTitle,
                overallScore = report.overallScore,
                grammarScore = report.scores.grammar,
                vocabularyScore = report.scores.vocabulary,
                fluencyScore = report.scores.fluency,
                patternUsageScore = report.scores.patternUsage,
                pronunciationScore = report.pronunciationScore,
                wpm = report.wpm,
                pauseCount = report.pauseCount,
                payloadJson = json.encodeToString(report),
                createdAtMs = report.createdAtMs
            )
        )
        val mistakeEntities = report.topMistakes.mapIndexed { index, mistake ->
            MistakeHistoryEntity(
                id = "${report.sessionId}-m-$index",
                sessionId = report.sessionId,
                errorType = mistake.errorType.name,
                originalSentence = mistake.original,
                correctedSentence = mistake.corrected,
                createdAtMs = report.createdAtMs
            )
        }
        if (mistakeEntities.isNotEmpty()) {
            mistakeDao.insertAll(mistakeEntities)
        }
    }

    override suspend fun checkDrill(
        pattern: String,
        drillPrompt: String,
        transcript: String
    ): Result<DrillFeedback> = runCatching {
        val resp = apiService.checkDrill(
            DrillCheckRequestDto(
                pattern = pattern,
                drillPrompt = drillPrompt,
                transcript = transcript
            )
        )
        DrillFeedback(
            isCorrect = resp.isCorrect,
            usedPattern = resp.usedPattern,
            correctedSentence = resp.correctedSentence,
            tip = resp.tip
        )
    }

    override suspend fun generateSessionFeedback(
        unit: LessonUnit,
        rolePlayMessages: List<ChatMessage>,
        wpm: Int,
        pauseCount: Int,
        fillers: List<String>
    ): Result<FeedbackReport> = runCatching {
        val sessionId = "${unit.id}-${System.currentTimeMillis()}"
        val formattedTranscript = rolePlayMessages
            .filter { !it.isHint }
            .joinToString("\n") { msg ->
                val speaker = if (msg.isLearner) "LEARNER" else "TUTOR"
                "$speaker: ${msg.text}"
            }

        val resp = apiService.generateFeedback(
            FeedbackRequestDto(
                sessionId = sessionId,
                level = unit.level.code,
                patterns = unit.patterns.map { it.pattern },
                vocabulary = unit.vocabulary.map { it.word },
                transcript = formattedTranscript,
                wpm = wpm,
                pauseCount = pauseCount,
                fillers = fillers
            )
        )

        val wordScores = rolePlayMessages
            .filter { it.isLearner }
            .flatMap { it.wordScores }
        val avgPron = if (wordScores.isNotEmpty()) {
            wordScores.map { it.accuracyScore }.average().roundToInt()
        } else {
            84
        }

        val report = FeedbackReport(
            sessionId = resp.sessionId ?: sessionId,
            unitId = unit.id,
            unitTitle = unit.title,
            overallScore = resp.overallScore,
            scores = FeedbackScores(
                grammar = resp.scores.grammar,
                vocabulary = resp.scores.vocabulary,
                fluency = resp.scores.fluency,
                patternUsage = resp.scores.patternUsage
            ),
            strengths = resp.strengths,
            topMistakes = resp.topMistakes.mapIndexed { idx, m ->
                MistakeItem(
                    id = "${resp.sessionId ?: sessionId}-m-$idx",
                    original = m.original,
                    corrected = m.corrected,
                    errorType = ErrorType.entries.firstOrNull { it.id == m.errorType } ?: ErrorType.OTHER,
                    explanation = m.explanation
                )
            },
            patternUsed = resp.patternUsed.map { p ->
                PatternUsage(
                    pattern = p.pattern,
                    usedCorrectly = p.usedCorrectly,
                    example = p.example
                )
            },
            newWordsUsed = resp.newWordsUsed,
            nextStepAdvice = resp.nextStepAdvice,
            wpm = resp.wpm,
            pauseCount = resp.pauseCount,
            pronunciationScore = avgPron
        )
        saveReport(report)
        report
    }

    override suspend fun getRecurringErrorTypes(): Set<ErrorType> {
        val allMistakes = mistakeDao.observeAll().first()
        return ExtraDrillGenerator.findRecurringErrorTypes(allMistakes, minDistinctSessions = 3)
    }

    override suspend fun submitPlacementTest(
        questions: List<String>,
        answers: List<String>,
        fluencyData: String
    ): Result<PlacementResult> = runCatching {
        val resp = apiService.assessPlacement(
            PlacementRequestDto(
                questions = questions,
                answers = answers,
                fluencyData = fluencyData
            )
        )
        PlacementResult(
            level = CefrLevel.entries.firstOrNull { it.code == resp.level } ?: CefrLevel.B1,
            confidence = resp.confidence,
            reason = resp.reason,
            weakAreas = resp.weakAreas
        )
    }
}

@Singleton
class ReviewRepositoryImpl @Inject constructor(
    private val dao: ReviewCardDao
) : ReviewRepository {

    private val intervals = listOf(1, 3, 7, 14, 30)

    override fun observeDueCards(nowMs: Long): Flow<List<ReviewCard>> {
        return dao.observeDueCards(nowMs).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeDueCount(nowMs: Long): Flow<Int> = dao.observeDueCount(nowMs)

    override suspend fun saveCards(cards: List<ReviewCard>) {
        dao.upsertAll(cards.map { it.toEntity() })
    }

    override suspend fun recordAttempt(cardId: String, isCorrect: Boolean) {
        val current = dao.getById(cardId) ?: return
        val nextInterval = if (isCorrect) {
            val idx = intervals.indexOf(current.intervalDays)
            if (idx in 0 until intervals.lastIndex) intervals[idx + 1] else intervals.last()
        } else {
            intervals.first()
        }
        val nextReviewMs = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(nextInterval.toLong())
        dao.upsert(
            current.copy(
                intervalDays = nextInterval,
                nextReviewAtMs = nextReviewMs,
                timesReviewed = current.timesReviewed + 1,
                lastResultCorrect = isCorrect
            )
        )
    }

    override suspend fun ensureFakeSeeded() {
        if (dao.count() == 0) {
            saveCards(FakeSpeakUpData.fakeReviewCards())
        }
    }

    private fun ReviewCardEntity.toDomain(): ReviewCard = ReviewCard(
        id = id,
        originalSentence = originalSentence,
        correctedSentence = correctedSentence,
        explanation = explanation,
        errorType = ErrorType.entries.firstOrNull { it.name == errorType } ?: ErrorType.OTHER,
        intervalDays = intervalDays,
        nextReviewAtMs = nextReviewAtMs,
        timesReviewed = timesReviewed,
        lastResultCorrect = lastResultCorrect
    )

    private fun ReviewCard.toEntity(): ReviewCardEntity = ReviewCardEntity(
        id = id,
        originalSentence = originalSentence,
        correctedSentence = correctedSentence,
        explanation = explanation,
        errorType = errorType.name,
        intervalDays = intervalDays,
        nextReviewAtMs = nextReviewAtMs,
        timesReviewed = timesReviewed,
        lastResultCorrect = lastResultCorrect
    )
}

@Singleton
class ProgressRepositoryImpl @Inject constructor(
    private val reportDao: SessionReportDao,
    private val mistakeDao: MistakeHistoryDao,
    private val preferences: UserPreferencesDataSource
) : ProgressRepository {

    override fun observeProgressStats(): Flow<UserProgressStats> {
        return combine(
            reportDao.observeAll(),
            mistakeDao.observeAll(),
            preferences.userProfile
        ) { reports, mistakes, profile ->
            if (reports.isEmpty()) {
                FakeSpeakUpData.fakeProgressStats.copy(
                    streakDays = profile.streakDays,
                    totalXp = profile.totalXp
                )
            } else {
                val dateFormat = SimpleDateFormat("MMM d", Locale.US)
                val history = reports.sortedBy { it.createdAtMs }.takeLast(7).map {
                    ProgressPoint(
                        dateLabel = dateFormat.format(Date(it.createdAtMs)),
                        fluency = it.fluencyScore,
                        grammar = it.grammarScore,
                        pronunciation = it.pronunciationScore
                    )
                }
                val errorStats = mistakes.groupBy {
                    ErrorType.entries.firstOrNull { type -> type.name == it.errorType } ?: ErrorType.OTHER
                }.map { (type, items) ->
                    val distinctSessions = items.map { it.sessionId }.distinct().size
                    ErrorTypeStat(
                        errorType = type,
                        count = items.size,
                        extraDrillTriggered = distinctSessions >= 3
                    )
                }.sortedByDescending { it.count }

                UserProgressStats(
                    streakDays = profile.streakDays,
                    totalXp = profile.totalXp,
                    completedSessions = reports.size,
                    totalSpeakingMinutes = reports.size * 18,
                    history = history,
                    commonErrors = errorStats
                )
            }
        }
    }
}

@Singleton
class UserPreferencesRepositoryImpl @Inject constructor(
    private val dataSource: UserPreferencesDataSource,
    private val urlInterceptor: DynamicBackendUrlInterceptor,
    private val apiService: SpeakUpApiService
) : UserPreferencesRepository {
    override val userProfile: Flow<UserProfile> = dataSource.userProfile
    override val backendUrl: Flow<String> = dataSource.backendUrl

    override suspend fun completeOnboarding(goalTrack: GoalTrack) =
        dataSource.completeOnboarding(goalTrack)

    override suspend fun setPlacementResult(level: CefrLevel) =
        dataSource.setPlacementLevel(level)

    override suspend fun updateGoalTrack(goalTrack: GoalTrack) =
        dataSource.updateGoalTrack(goalTrack)

    override suspend fun updateAccent(accent: AccentOption) =
        dataSource.updateAccent(accent)

    override suspend fun updateSpeechSpeed(speed: SpeechSpeedOption) =
        dataSource.updateSpeechSpeed(speed)

    override suspend fun updateDailyGoalMinutes(minutes: Int) =
        dataSource.updateDailyGoalMinutes(minutes)

    override suspend fun updateReminder(enabled: Boolean, hour: Int, minute: Int) =
        dataSource.updateReminder(enabled, hour, minute)

    override suspend fun updateSaveAudioRecordings(optIn: Boolean) =
        dataSource.updateSaveAudioRecordings(optIn)

    override suspend fun recordSessionCompletion(xpEarned: Int, practicedSeconds: Int) =
        dataSource.addXpAndPracticeTime(xpEarned, practicedSeconds)

    override suspend fun updateBackendUrl(url: String) {
        val normalized = url.trim().let { if (it.endsWith("/")) it else "$it/" }
        urlInterceptor.activeBaseUrl = normalized
        dataSource.updateBackendUrl(normalized)
    }

    override suspend fun testBackendConnection(url: String): Result<String> = runCatching {
        updateBackendUrl(url)
        val health = apiService.checkHealth()
        "${health.providers.stt} + ${health.providers.llm} + ${health.providers.tts}"
    }
}
