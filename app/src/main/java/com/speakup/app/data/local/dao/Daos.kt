package com.speakup.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.speakup.app.data.local.entity.LessonUnitEntity
import com.speakup.app.data.local.entity.MistakeHistoryEntity
import com.speakup.app.data.local.entity.ReviewCardEntity
import com.speakup.app.data.local.entity.SessionReportEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LessonUnitDao {
    @Query("SELECT * FROM lesson_units WHERE level = :level ORDER BY orderIndex ASC")
    fun observeByLevel(level: String): Flow<List<LessonUnitEntity>>

    @Query("SELECT * FROM lesson_units ORDER BY level ASC, orderIndex ASC")
    fun observeAll(): Flow<List<LessonUnitEntity>>

    @Query("SELECT * FROM lesson_units WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): LessonUnitEntity?

    @Query("SELECT COUNT(*) FROM lesson_units")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(units: List<LessonUnitEntity>)

    @Query("UPDATE lesson_units SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)
}

@Dao
interface ReviewCardDao {
    @Query("SELECT * FROM review_cards WHERE nextReviewAtMs <= :nowMs ORDER BY nextReviewAtMs ASC")
    fun observeDueCards(nowMs: Long): Flow<List<ReviewCardEntity>>

    @Query("SELECT COUNT(*) FROM review_cards WHERE nextReviewAtMs <= :nowMs")
    fun observeDueCount(nowMs: Long): Flow<Int>

    @Query("SELECT * FROM review_cards WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ReviewCardEntity?

    @Query("SELECT COUNT(*) FROM review_cards")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(cards: List<ReviewCardEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(card: ReviewCardEntity)
}

@Dao
interface SessionReportDao {
    @Query("SELECT * FROM session_reports ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<SessionReportEntity>>

    @Query("SELECT * FROM session_reports WHERE unitId = :unitId ORDER BY createdAtMs DESC LIMIT 1")
    suspend fun getLatestForUnit(unitId: String): SessionReportEntity?

    @Query("SELECT * FROM session_reports WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getById(sessionId: String): SessionReportEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(report: SessionReportEntity)
}

@Dao
interface MistakeHistoryDao {
    @Query("SELECT * FROM mistake_history ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<MistakeHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(mistakes: List<MistakeHistoryEntity>)
}
