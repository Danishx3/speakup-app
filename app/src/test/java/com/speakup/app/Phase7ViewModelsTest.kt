package com.speakup.app

import app.cash.turbine.test
import com.speakup.app.data.audio.VoiceAudioRecorder
import com.speakup.app.data.remote.DynamicBackendUrlInterceptor
import com.speakup.app.data.seed.CurriculumSeedData
import com.speakup.app.domain.model.CefrLevel
import com.speakup.app.domain.model.GoalTrack
import com.speakup.app.domain.model.PlacementResult
import com.speakup.app.domain.model.UserProfile
import com.speakup.app.domain.repository.AuthRepository
import com.speakup.app.domain.repository.CurriculumRepository
import com.speakup.app.domain.repository.ReviewRepository
import com.speakup.app.domain.repository.SessionRepository
import com.speakup.app.domain.repository.UserPreferencesRepository
import com.speakup.app.domain.repository.VoicePipelineRepository
import com.speakup.app.ui.screens.auth.AuthError
import com.speakup.app.ui.screens.auth.AuthViewModel
import com.speakup.app.ui.screens.freetalk.FreeTalkViewModel
import com.speakup.app.ui.screens.home.HomeViewModel
import com.speakup.app.ui.screens.placement.PlacementViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Phase7ViewModelsTest {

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
    fun `AuthViewModel validates empty name and saves user name without login`() = runTest {
        val authRepo = mockk<AuthRepository>()
        val localUser = UserProfile(uid = "user-1", displayName = "Danish", email = "")
        coEvery { authRepo.signInDemoMode("Danish") } returns Result.success(localUser)

        val vm = AuthViewModel(authRepo)
        var navigated = false
        vm.saveNameAndContinue("   ") { navigated = true }
        assertEquals(AuthError.EmptyName, vm.uiState.value.error)
        assertEquals(false, navigated)

        vm.saveNameAndContinue("Danish") { navigated = true }
        advanceUntilIdle()
        assertTrue(navigated)
    }

    @Test
    fun `HomeViewModel exposes todays unlocked unit and due review count`() = runTest {
        val curriculumRepo = mockk<CurriculumRepository>(relaxed = true)
        val reviewRepo = mockk<ReviewRepository>(relaxed = true)
        val prefsRepo = mockk<UserPreferencesRepository>(relaxed = true)

        val profile = UserProfile(
            uid = "u1",
            displayName = "Samira",
            email = "s@example.com",
            currentLevel = CefrLevel.B1,
            goalTrack = GoalTrack.DAILY
        )
        every { prefsRepo.userProfile } returns flowOf(profile)
        every { curriculumRepo.observeAllUnits() } returns flowOf(CurriculumSeedData.seedUnits)
        every { reviewRepo.observeDueCount(any()) } returns flowOf(3)

        val vm = HomeViewModel(curriculumRepo, reviewRepo, prefsRepo)
        vm.uiState.test {
            skipItems(1) // initial value
            val state = awaitItem()
            assertEquals("Samira", state.profile.displayName)
            assertEquals("B1-1", state.todaysUnit?.id)
            assertEquals(3, state.dueReviewCount)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `PlacementViewModel evaluates placement via backend and unlocks curriculum`() = runTest {
        val sessionRepo = mockk<SessionRepository>(relaxed = true)
        val curriculumRepo = mockk<CurriculumRepository>(relaxed = true)
        val prefsRepo = mockk<UserPreferencesRepository>(relaxed = true)
        val recorder = mockk<VoiceAudioRecorder>(relaxed = true)
        val pipeline = mockk<VoicePipelineRepository>(relaxed = true)
        every { recorder.amplitude } returns MutableStateFlow(0f)
        coEvery { sessionRepo.submitPlacementTest(any(), any(), any()) } returns Result.success(
            PlacementResult(
                level = CefrLevel.B2,
                confidence = 0.88f,
                reason = "Clear expression.",
                weakAreas = listOf("Articles")
            )
        )

        val vm = PlacementViewModel(sessionRepo, curriculumRepo, prefsRepo, recorder, pipeline)
        vm.evaluatePlacement()
        advanceUntilIdle()

        assertEquals(CefrLevel.B2, vm.uiState.value.result?.level)
        coVerify { prefsRepo.setPlacementResult(CefrLevel.B2) }
        coVerify { curriculumRepo.unlockUpToLevel(CefrLevel.B2) }
    }

    @Test
    fun `FreeTalkViewModel sets custom topic and inserts hint bubbles`() = runTest {
        val recorder = mockk<VoiceAudioRecorder>(relaxed = true)
        val pipeline = mockk<VoicePipelineRepository>(relaxed = true)
        val prefsRepo = mockk<UserPreferencesRepository>(relaxed = true)
        val reviewRepo = mockk<ReviewRepository>(relaxed = true)
        every { recorder.amplitude } returns MutableStateFlow(0f)

        val vm = FreeTalkViewModel(recorder, pipeline, prefsRepo, reviewRepo)
        vm.startCustomTopic("Preparing for an international conference")
        assertEquals("Preparing for an international conference", vm.uiState.value.customTopic)
        assertTrue(vm.uiState.value.messages.first().text.contains("Preparing for an international conference"))

        val beforeSize = vm.uiState.value.messages.size
        vm.requestHint()
        assertEquals(beforeSize + 1, vm.uiState.value.messages.size)
        assertTrue(vm.uiState.value.messages.last().isHint)
    }

    @Test
    fun `DynamicBackendUrlInterceptor rewrites host and base path cleanly`() {
        val interceptor = DynamicBackendUrlInterceptor().apply {
            activeBaseUrl = "https://us-central1-demo.cloudfunctions.net/api/"
        }
        val origRequest = okhttp3.Request.Builder()
            .url("http://10.0.2.2:5001/chat")
            .build()
        var capturedUrl = ""
        val chain = mockk<okhttp3.Interceptor.Chain>()
        every { chain.request() } returns origRequest
        every { chain.proceed(any()) } answers {
            val req = firstArg<okhttp3.Request>()
            capturedUrl = req.url.toString()
            okhttp3.Response.Builder()
                .request(req)
                .protocol(okhttp3.Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .build()
        }

        interceptor.intercept(chain)
        assertEquals("https://us-central1-demo.cloudfunctions.net/api/chat", capturedUrl)
    }
}
