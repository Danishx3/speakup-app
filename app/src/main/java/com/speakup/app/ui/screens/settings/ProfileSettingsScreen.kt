package com.speakup.app.ui.screens.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.speakup.app.BuildConfig
import com.speakup.app.R
import com.speakup.app.data.reminder.ReminderScheduler
import com.speakup.app.domain.model.AccentOption
import com.speakup.app.domain.model.GoalTrack
import com.speakup.app.domain.model.SpeechSpeedOption
import com.speakup.app.domain.model.UserProfile
import com.speakup.app.domain.repository.AuthRepository
import com.speakup.app.domain.repository.UserPreferencesRepository
import com.speakup.app.ui.screens.onboarding.goalTrackLabelRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileSettingsViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val authRepository: AuthRepository,
    private val reminderScheduler: ReminderScheduler
) : ViewModel() {

    val profile: StateFlow<UserProfile> = preferencesRepository.userProfile
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserProfile(uid = "demo", displayName = "Alex", email = "alex@speakup.demo")
        )

    val backendUrl: StateFlow<String> = preferencesRepository.backendUrl
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = BuildConfig.BACKEND_BASE_URL
        )

    private val _connectionResult = MutableStateFlow<Result<String>?>(null)
    val connectionResult: StateFlow<Result<String>?> = _connectionResult.asStateFlow()

    fun saveAndTestBackendUrl(url: String) {
        viewModelScope.launch {
            _connectionResult.value = preferencesRepository.testBackendConnection(url)
        }
    }

    fun selectGoalTrack(goalTrack: GoalTrack) {
        viewModelScope.launch { preferencesRepository.updateGoalTrack(goalTrack) }
    }

    fun selectAccent(accent: AccentOption) {
        viewModelScope.launch { preferencesRepository.updateAccent(accent) }
    }

    fun selectSpeed(speed: SpeechSpeedOption) {
        viewModelScope.launch { preferencesRepository.updateSpeechSpeed(speed) }
    }

    fun selectDailyGoal(minutes: Int) {
        viewModelScope.launch { preferencesRepository.updateDailyGoalMinutes(minutes) }
    }

    fun updateReminder(enabled: Boolean, hour: Int, minute: Int) {
        viewModelScope.launch {
            preferencesRepository.updateReminder(enabled, hour, minute)
            if (enabled) {
                reminderScheduler.scheduleDailyReminder(hour, minute)
            } else {
                reminderScheduler.cancelDailyReminder()
            }
        }
    }

    fun toggleSaveAudio(optIn: Boolean) {
        viewModelScope.launch { preferencesRepository.updateSaveAudioRecordings(optIn) }
    }

    fun signOut(onSignedOut: () -> Unit) {
        viewModelScope.launch {
            authRepository.signOut()
            onSignedOut()
        }
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        viewModelScope.launch {
            reminderScheduler.cancelDailyReminder()
            authRepository.deleteAccount()
            onDeleted()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSettingsScreen(
    onSignedOut: () -> Unit,
    viewModel: ProfileSettingsViewModel = hiltViewModel()
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val savedBackendUrl by viewModel.backendUrl.collectAsStateWithLifecycle()
    val connectionResult by viewModel.connectionResult.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showTimePickerDialog by remember { mutableStateOf(false) }
    var urlDraft by remember(savedBackendUrl) { mutableStateOf(savedBackendUrl) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.updateReminder(true, profile.reminderHour, profile.reminderMinute)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineMedium
        )

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = profile.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                if (profile.email.isNotBlank()) {
                    Text(
                        text = profile.email,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.settings_plan_limit),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Goal Track
        Text(text = stringResource(R.string.settings_goal_track), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GoalTrack.entries.forEach { track ->
                FilterChip(
                    selected = profile.goalTrack == track,
                    onClick = { viewModel.selectGoalTrack(track) },
                    label = { Text(stringResource(goalTrackLabelRes(track))) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        // Accent
        Text(text = stringResource(R.string.settings_accent), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccentOption.entries.forEach { accent ->
                FilterChip(
                    selected = profile.accent == accent,
                    onClick = { viewModel.selectAccent(accent) },
                    label = { Text(accent.label) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        // Speech Speed
        Text(text = stringResource(R.string.settings_speed), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SpeechSpeedOption.entries.forEach { speed ->
                FilterChip(
                    selected = profile.speechSpeed == speed,
                    onClick = { viewModel.selectSpeed(speed) },
                    label = { Text(speed.label) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        // Daily Goal
        Text(text = stringResource(R.string.settings_daily_goal), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(10, 15, 20, 30).forEach { min ->
                FilterChip(
                    selected = profile.dailyGoalMinutes == min,
                    onClick = { viewModel.selectDailyGoal(min) },
                    label = { Text(stringResource(R.string.settings_goal_minutes, min)) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        // Reminder
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = stringResource(R.string.settings_reminder), style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = stringResource(R.string.settings_reminder_time, profile.reminderHour, profile.reminderMinute),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = profile.reminderEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.updateReminder(enabled, profile.reminderHour, profile.reminderMinute)
                            }
                        }
                    )
                }
                TextButton(
                    onClick = { showTimePickerDialog = true },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.settings_change_time))
                }
            }
        }

        // AI Tutor Server URL
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = stringResource(R.string.settings_server_title), style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = urlDraft.contains("onrender.com"),
                        onClick = { urlDraft = BuildConfig.BACKEND_BASE_URL },
                        label = { Text(stringResource(R.string.settings_server_preset_cloud)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = urlDraft.contains("10.0.2.2"),
                        onClick = { urlDraft = "http://10.0.2.2:5001/" },
                        label = { Text(stringResource(R.string.settings_server_preset_emulator)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = urlDraft.contains("127.0.0.1"),
                        onClick = { urlDraft = "http://127.0.0.1:5001/" },
                        label = { Text(stringResource(R.string.settings_server_preset_usb)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                OutlinedTextField(
                    value = urlDraft,
                    onValueChange = { urlDraft = it },
                    label = { Text(stringResource(R.string.settings_server_url_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FilledTonalButton(
                    onClick = { viewModel.saveAndTestBackendUrl(urlDraft) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.settings_server_test))
                }
                connectionResult?.let { res ->
                    val statusText = res.fold(
                        onSuccess = { providers -> stringResource(R.string.settings_server_connected, providers) },
                        onFailure = { stringResource(R.string.settings_server_failed) }
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (res.isSuccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        // Privacy
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = stringResource(R.string.settings_privacy_section), style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_save_audio),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = profile.saveAudioRecordings,
                        onCheckedChange = viewModel::toggleSaveAudio
                    )
                }
                Text(
                    text = stringResource(R.string.settings_privacy_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = { showPrivacyDialog = true },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.settings_view_privacy))
                }
            }
        }

        OutlinedButton(
            onClick = { viewModel.signOut(onSignedOut) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
        ) {
            Text(stringResource(R.string.settings_logout))
        }

        TextButton(
            onClick = { showDeleteDialog = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_delete_account),
                color = MaterialTheme.colorScheme.error
            )
        }
    }

    if (showTimePickerDialog) {
        val timePickerState = rememberTimePickerState(
            initialHour = profile.reminderHour,
            initialMinute = profile.reminderMinute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePickerDialog = false },
            title = { Text(stringResource(R.string.settings_pick_reminder_time)) },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showTimePickerDialog = false
                        viewModel.updateReminder(true, timePickerState.hour, timePickerState.minute)
                    }
                ) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePickerDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text(stringResource(R.string.settings_privacy_section)) },
            text = { Text(stringResource(R.string.settings_privacy_note)) },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text(stringResource(R.string.done_label))
                }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.settings_delete_confirm_title)) },
            text = { Text(stringResource(R.string.settings_delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteAccount(onSignedOut)
                    }
                ) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
