package com.speakup.app.ui.screens.levelmap

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.speakup.app.R
import com.speakup.app.domain.model.CefrLevel
import com.speakup.app.domain.model.LessonUnit
import com.speakup.app.domain.model.UnitStatus
import com.speakup.app.domain.repository.CurriculumRepository
import com.speakup.app.ui.screens.onboarding.goalTrackLabelRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LevelMapViewModel @Inject constructor(
    private val curriculumRepository: CurriculumRepository
) : ViewModel() {

    private val _selectedLevel = MutableStateFlow(CefrLevel.B1)
    val selectedLevel: StateFlow<CefrLevel> = _selectedLevel.asStateFlow()

    init {
        viewModelScope.launch { curriculumRepository.ensureSeeded() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val units: StateFlow<List<LessonUnit>> = _selectedLevel
        .flatMapLatest { level -> curriculumRepository.observeUnitsByLevel(level) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectLevel(level: CefrLevel) {
        _selectedLevel.value = level
    }
}

@Composable
fun LevelMapScreen(
    onStartUnit: (String) -> Unit,
    viewModel: LevelMapViewModel = hiltViewModel()
) {
    val selectedLevel by viewModel.selectedLevel.collectAsStateWithLifecycle()
    val units by viewModel.units.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        Text(
            text = stringResource(R.string.level_map_title),
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.level_map_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CefrLevel.entries.forEach { level ->
                FilterChip(
                    selected = selectedLevel == level,
                    onClick = { viewModel.selectLevel(level) },
                    label = { Text("${level.code} • ${level.label}") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(units, key = { _, unit -> unit.id }) { index, unit ->
                UnitPathNodeCard(
                    unit = unit,
                    showConnectorAbove = index > 0,
                    onStartUnit = { onStartUnit(unit.id) }
                )
            }
        }
    }
}

@Composable
private fun UnitPathNodeCard(
    unit: LessonUnit,
    showConnectorAbove: Boolean,
    onStartUnit: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (showConnectorAbove) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(16.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
        }
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (unit.status == UnitStatus.LOCKED) {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                } else {
                    MaterialTheme.colorScheme.surface
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val badgeColor = when (unit.status) {
                            UnitStatus.COMPLETED -> MaterialTheme.colorScheme.secondary
                            UnitStatus.UNLOCKED -> MaterialTheme.colorScheme.primary
                            UnitStatus.LOCKED -> MaterialTheme.colorScheme.outline
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(badgeColor)
                        ) {
                            Icon(
                                imageVector = when (unit.status) {
                                    UnitStatus.COMPLETED -> Icons.Rounded.Check
                                    UnitStatus.UNLOCKED -> Icons.Rounded.PlayArrow
                                    UnitStatus.LOCKED -> Icons.Rounded.Lock
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "${unit.id} • ${unit.title}",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${stringResource(goalTrackLabelRes(unit.goalTrack))} • ${
                                    stringResource(R.string.unit_minutes, unit.estimatedMinutes)
                                }",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val statusLabelRes = when (unit.status) {
                        UnitStatus.COMPLETED -> R.string.unit_status_completed
                        UnitStatus.UNLOCKED -> R.string.unit_status_unlocked
                        UnitStatus.LOCKED -> R.string.unit_status_locked
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = stringResource(statusLabelRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = unit.situation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (unit.status != UnitStatus.LOCKED) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = onStartUnit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(text = stringResource(R.string.unit_start))
                    }
                }
            }
        }
    }
}
