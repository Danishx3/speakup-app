package com.speakup.app

import androidx.lifecycle.SavedStateHandle
import com.speakup.app.data.audio.VoiceAudioRecorder
import com.speakup.app.data.seed.CurriculumSeedData
import com.speakup.app.domain.model.SessionStep
import com.speakup.app.domain.repository.CurriculumRepository
import com.speakup.app.domain.repository.ReviewRepository
import com.speakup.app.domain.repository.SessionRepository
import com.speakup.app.domain.repository.UserPreferencesRepository
import com.speakup.app.domain.repository.VoicePipelineRepository
import com.speakup.app.ui.screens.session.LessonSessionViewModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LessonSessionViewModelTest {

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
    fun `session viewmodel persists step index in SavedStateHandle`() = runTest {
        val curriculumRepo = mockk<CurriculumRepository>()
        val sessionRepo = mockk<SessionRepository>(relaxed = true)
        val reviewRepo = mockk<ReviewRepository>(relaxed = true)
        val audioRecorder = mockk<VoiceAudioRecorder>(relaxed = true)
        val voicePipeline = mockk<VoicePipelineRepository>(relaxed = true)
        val prefsRepo = mockk<UserPreferencesRepository>(relaxed = true)

        every { audioRecorder.amplitude } returns MutableStateFlow(0f)
        coEvery { curriculumRepo.getUnitById("B1-1") } returns CurriculumSeedData.seedUnits.first { it.id == "B1-1" }

        val savedState = SavedStateHandle(mapOf("unitId" to "B1-1"))
        val viewModel = LessonSessionViewModel(
            savedState,
            curriculumRepo,
            sessionRepo,
            reviewRepo,
            audioRecorder,
            voicePipeline,
            prefsRepo
        )
        advanceUntilIdle()

        assertEquals(SessionStep.WARM_UP, viewModel.uiState.value.currentStep)

        viewModel.goToStep(SessionStep.CONTROLLED_DRILL)
        assertEquals(SessionStep.CONTROLLED_DRILL, viewModel.uiState.value.currentStep)
        assertEquals(SessionStep.CONTROLLED_DRILL.ordinal, savedState.get<Int>("stepIdx"))
    }
}
