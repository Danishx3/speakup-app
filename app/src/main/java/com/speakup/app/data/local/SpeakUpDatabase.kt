package com.speakup.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.speakup.app.data.local.dao.LessonUnitDao
import com.speakup.app.data.local.dao.MistakeHistoryDao
import com.speakup.app.data.local.dao.ReviewCardDao
import com.speakup.app.data.local.dao.SessionReportDao
import com.speakup.app.data.local.entity.LessonUnitEntity
import com.speakup.app.data.local.entity.MistakeHistoryEntity
import com.speakup.app.data.local.entity.ReviewCardEntity
import com.speakup.app.data.local.entity.SessionReportEntity

@Database(
    entities = [
        LessonUnitEntity::class,
        ReviewCardEntity::class,
        SessionReportEntity::class,
        MistakeHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SpeakUpDatabase : RoomDatabase() {
    abstract fun lessonUnitDao(): LessonUnitDao
    abstract fun reviewCardDao(): ReviewCardDao
    abstract fun sessionReportDao(): SessionReportDao
    abstract fun mistakeHistoryDao(): MistakeHistoryDao
}
