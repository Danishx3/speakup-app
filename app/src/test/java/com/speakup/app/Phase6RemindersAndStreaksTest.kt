package com.speakup.app

import com.speakup.app.data.reminder.ReminderScheduler
import com.speakup.app.domain.model.UserProfile
import com.speakup.app.domain.repository.AuthRepository
import com.speakup.app.domain.repository.UserPreferencesRepository
import com.speakup.app.domain.service.StreakCalculator
import com.speakup.app.ui.screens.settings.ProfileSettingsViewModel
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class Phase6RemindersAndStreaksTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `calculateInitialDelayMillis schedules later today or rolls to tomorrow`() {
        val now = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.DECEMBER, 10, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

        // Same day 19:00 -> 5 hours later
        val sameDayDelay = ReminderScheduler.calculateInitialDelayMillis(now, targetHour = 19, targetMinute = 0)
        assertEquals(TimeUnit.HOURS.toMillis(5), sameDayDelay)

        // Past 09:00 -> next day 09:00 (19 hours later)
        val nextDayDelay = ReminderScheduler.calculateInitialDelayMillis(now, targetHour = 9, targetMinute = 0)
        assertEquals(TimeUnit.HOURS.toMillis(19), nextDayDelay)
    }

    @Test
    fun `StreakCalculator handles same day, consecutive day, and broken streak`() {
        val today = LocalDate.of(2026, 12, 10)

        // Same day: streak stays 5, seconds accumulate
        val sameDay = StreakCalculator.updateForPractice(
            lastPracticeDate = "2026-12-10",
            today = today,
            currentStreakDays = 5,
            currentTodaySeconds = 300,
            addedSeconds = 180
        )
        assertEquals(5, sameDay.newStreakDays)
        assertEquals(480, sameDay.newTodayPracticedSeconds)

        // Consecutive day (yesterday): streak increments to 6, daily seconds reset to addedSeconds
        val consecutive = StreakCalculator.updateForPractice(
            lastPracticeDate = "2026-12-09",
            today = today,
            currentStreakDays = 5,
            currentTodaySeconds = 900,
            addedSeconds = 240
        )
        assertEquals(6, consecutive.newStreakDays)
        assertEquals(240, consecutive.newTodayPracticedSeconds)

        // Missed 2+ days: streak resets to 1
        val broken = StreakCalculator.updateForPractice(
            lastPracticeDate = "2026-12-05",
            today = today,
            currentStreakDays = 5,
            currentTodaySeconds = 900,
            addedSeconds = 120
        )
        assertEquals(1, broken.newStreakDays)
        assertEquals(120, broken.newTodayPracticedSeconds)
    }

    @Test
    fun `ProfileSettingsViewModel schedules and cancels daily reminder`() = runTest {
        val prefsRepo = mockk<UserPreferencesRepository>(relaxed = true)
        val authRepo = mockk<AuthRepository>(relaxed = true)
        val scheduler = mockk<ReminderScheduler>(relaxed = true)
        every { prefsRepo.userProfile } returns flowOf(UserProfile(uid = "u1", displayName = "Alex", email = ""))

        val vm = ProfileSettingsViewModel(prefsRepo, authRepo, scheduler)
        vm.updateReminder(enabled = true, hour = 20, minute = 30)
        advanceUntilIdle()
        verify(exactly = 1) { scheduler.scheduleDailyReminder(20, 30) }

        vm.updateReminder(enabled = false, hour = 20, minute = 30)
        advanceUntilIdle()
        verify(exactly = 1) { scheduler.cancelDailyReminder() }
    }
}
