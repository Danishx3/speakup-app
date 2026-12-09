package com.speakup.app.data.local

import android.content.Context
import com.speakup.app.BuildConfig
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.speakup.app.domain.model.AccentOption
import com.speakup.app.domain.model.CefrLevel
import com.speakup.app.domain.model.GoalTrack
import com.speakup.app.domain.model.SpeechSpeedOption
import com.speakup.app.domain.model.UserProfile
import com.speakup.app.domain.service.StreakCalculator
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "speakup_user_prefs")

@Singleton
class UserPreferencesDataSource @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val UID = stringPreferencesKey("uid")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val EMAIL = stringPreferencesKey("email")
        val LEVEL = stringPreferencesKey("level")
        val GOAL_TRACK = stringPreferencesKey("goal_track")
        val STREAK_DAYS = intPreferencesKey("streak_days")
        val TOTAL_XP = intPreferencesKey("total_xp")
        val DAILY_GOAL_MIN = intPreferencesKey("daily_goal_min")
        val TODAY_PRACTICED_SEC = intPreferencesKey("today_practiced_sec")
        val ACCENT = stringPreferencesKey("accent")
        val SPEECH_SPEED = stringPreferencesKey("speech_speed")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val SAVE_RECORDINGS = booleanPreferencesKey("save_recordings")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val PLACEMENT_DONE = booleanPreferencesKey("placement_done")
        val DEMO_SIGNED_IN = booleanPreferencesKey("demo_signed_in")
        val LAST_PRACTICE_DATE = stringPreferencesKey("last_practice_date")
        val BACKEND_URL = stringPreferencesKey("backend_url")
    }

    val userProfile: Flow<UserProfile> = context.userPrefsDataStore.data.map { prefs ->
        UserProfile(
            uid = prefs[Keys.UID] ?: "speakup-user",
            displayName = prefs[Keys.DISPLAY_NAME] ?: "Friend",
            email = prefs[Keys.EMAIL] ?: "",
            currentLevel = CefrLevel.entries.firstOrNull { it.name == prefs[Keys.LEVEL] } ?: CefrLevel.B1,
            goalTrack = GoalTrack.entries.firstOrNull { it.name == prefs[Keys.GOAL_TRACK] } ?: GoalTrack.DAILY,
            streakDays = prefs[Keys.STREAK_DAYS] ?: 6,
            totalXp = prefs[Keys.TOTAL_XP] ?: 420,
            dailyGoalMinutes = prefs[Keys.DAILY_GOAL_MIN] ?: 15,
            todayPracticedSeconds = prefs[Keys.TODAY_PRACTICED_SEC] ?: 360,
            accent = AccentOption.entries.firstOrNull { it.name == prefs[Keys.ACCENT] } ?: AccentOption.AMERICAN,
            speechSpeed = SpeechSpeedOption.entries.firstOrNull { it.name == prefs[Keys.SPEECH_SPEED] }
                ?: SpeechSpeedOption.NORMAL_1_0X,
            reminderHour = prefs[Keys.REMINDER_HOUR] ?: 19,
            reminderMinute = prefs[Keys.REMINDER_MINUTE] ?: 0,
            reminderEnabled = prefs[Keys.REMINDER_ENABLED] ?: true,
            saveAudioRecordings = prefs[Keys.SAVE_RECORDINGS] ?: false,
            hasCompletedOnboarding = prefs[Keys.ONBOARDING_DONE] ?: false,
            hasCompletedPlacement = prefs[Keys.PLACEMENT_DONE] ?: false
        )
    }

    val isDemoSignedIn: Flow<Boolean> = context.userPrefsDataStore.data.map { prefs ->
        prefs[Keys.DEMO_SIGNED_IN] ?: false
    }

    val backendUrl: Flow<String> = context.userPrefsDataStore.data.map { prefs ->
        prefs[Keys.BACKEND_URL] ?: BuildConfig.BACKEND_BASE_URL
    }

    suspend fun updateBackendUrl(url: String) {
        val normalized = url.trim().let { if (it.endsWith("/")) it else "$it/" }
        context.userPrefsDataStore.edit { it[Keys.BACKEND_URL] = normalized }
    }

    suspend fun setDemoSignedIn(signedIn: Boolean, name: String? = null, email: String? = null) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.DEMO_SIGNED_IN] = signedIn
            if (prefs[Keys.UID].isNullOrBlank()) {
                prefs[Keys.UID] = "user-${UUID.randomUUID().toString().take(8)}"
            }
            if (!name.isNullOrBlank()) prefs[Keys.DISPLAY_NAME] = name.trim()
            if (email != null) prefs[Keys.EMAIL] = email
        }
    }

    suspend fun completeOnboarding(goalTrack: GoalTrack) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.GOAL_TRACK] = goalTrack.name
            prefs[Keys.ONBOARDING_DONE] = true
        }
    }

    suspend fun setPlacementLevel(level: CefrLevel) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.LEVEL] = level.name
            prefs[Keys.PLACEMENT_DONE] = true
        }
    }

    suspend fun updateGoalTrack(goalTrack: GoalTrack) {
        context.userPrefsDataStore.edit { it[Keys.GOAL_TRACK] = goalTrack.name }
    }

    suspend fun updateAccent(accent: AccentOption) {
        context.userPrefsDataStore.edit { it[Keys.ACCENT] = accent.name }
    }

    suspend fun updateSpeechSpeed(speed: SpeechSpeedOption) {
        context.userPrefsDataStore.edit { it[Keys.SPEECH_SPEED] = speed.name }
    }

    suspend fun updateDailyGoalMinutes(minutes: Int) {
        context.userPrefsDataStore.edit { it[Keys.DAILY_GOAL_MIN] = minutes }
    }

    suspend fun updateReminder(enabled: Boolean, hour: Int, minute: Int) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.REMINDER_ENABLED] = enabled
            prefs[Keys.REMINDER_HOUR] = hour
            prefs[Keys.REMINDER_MINUTE] = minute
        }
    }

    suspend fun updateSaveAudioRecordings(optIn: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.SAVE_RECORDINGS] = optIn }
    }

    suspend fun addXpAndPracticeTime(xpEarned: Int, practicedSeconds: Int) {
        context.userPrefsDataStore.edit { prefs ->
            val currentXp = prefs[Keys.TOTAL_XP] ?: 420
            val currentToday = prefs[Keys.TODAY_PRACTICED_SEC] ?: 360
            val currentStreak = prefs[Keys.STREAK_DAYS] ?: 6
            val lastDate = prefs[Keys.LAST_PRACTICE_DATE]

            val streakResult = StreakCalculator.updateForPractice(
                lastPracticeDate = lastDate,
                today = LocalDate.now(),
                currentStreakDays = currentStreak,
                currentTodaySeconds = currentToday,
                addedSeconds = practicedSeconds
            )

            prefs[Keys.TOTAL_XP] = currentXp + xpEarned
            prefs[Keys.STREAK_DAYS] = streakResult.newStreakDays
            prefs[Keys.TODAY_PRACTICED_SEC] = streakResult.newTodayPracticedSeconds
            prefs[Keys.LAST_PRACTICE_DATE] = streakResult.updatedPracticeDate
        }
    }

    suspend fun clearAll() {
        context.userPrefsDataStore.edit { it.clear() }
    }
}
