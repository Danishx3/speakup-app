package com.speakup.app.data.reminder

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Calendar
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        const val WORK_NAME = "speakup_daily_practice_reminder"

        fun calculateInitialDelayMillis(
            nowCalendar: Calendar,
            targetHour: Int,
            targetMinute: Int
        ): Long {
            val target = (nowCalendar.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, targetHour.coerceIn(0, 23))
                set(Calendar.MINUTE, targetMinute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (!target.after(nowCalendar)) {
                target.add(Calendar.DAY_OF_YEAR, 1)
            }
            return (target.timeInMillis - nowCalendar.timeInMillis).coerceAtLeast(1_000L)
        }
    }

    fun scheduleDailyReminder(hour: Int, minute: Int) {
        val initialDelayMs = calculateInitialDelayMillis(Calendar.getInstance(), hour, minute)
        val request = PeriodicWorkRequestBuilder<DailyReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancelDailyReminder() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}
