package com.speakup.app

import com.speakup.app.data.audio.VoiceAudioPlayer
import com.speakup.app.data.audio.VoiceAudioRecorder
import com.speakup.app.data.remote.FluencyMetricsDto
import com.speakup.app.data.remote.PronunciationResponseDto
import com.speakup.app.data.remote.SpeakUpApiService
import com.speakup.app.data.remote.SttResponseDto
import com.speakup.app.data.remote.VoicePipelineRepositoryImpl
import com.speakup.app.domain.model.CefrLevel
import com.speakup.app.domain.model.ConversationContext
import com.speakup.app.domain.model.VoiceError
import com.speakup.app.domain.model.VoicePipelineEvent
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.Base64

class VoicePipelineRepositoryImplTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun testContext() = ConversationContext(
        level = CefrLevel.B1,
        patterns = listOf("I've never…"),
        character = "Sam",
        characterPersonality = "Friendly",
        situation = "Dinner",
        learnerGoal = "Ask a question"
    )

    @Test
    fun `runVoiceTurn streams text deltas, queues audio chunks in order, and cleans up temp file`() = runTest {
        val api = mockk<SpeakUpApiService>()
        val player = mockk<VoiceAudioPlayer>(relaxed = true)
        val recorder = mockk<VoiceAudioRecorder>(relaxed = true)

        val tempWav = File.createTempFile("test_voice", ".wav").apply {
            writeBytes(ByteArray(100))
        }

        coEvery { api.transcribeAudio(any(), any()) } returns SttResponseDto(
            transcript = "I have never been to Tokyo.",
            durationSeconds = 2.4,
            fluency = FluencyMetricsDto(wpm = 125, pauseCount = 0)
        )
        coEvery { api.assessPronunciation(any(), any(), any()) } returns PronunciationResponseDto(
            overallScore = 90,
            accuracyScore = 90,
            fluencyScore = 90
        )

        val chunk0 = Base64.getEncoder().encodeToString("AUDIO_0".toByteArray())
        val chunk1 = Base64.getEncoder().encodeToString("AUDIO_1".toByteArray())
        val ndjson = listOf(
            """{"type":"text_delta","text":"Oh nice! "}""",
            """{"type":"audio_chunk","index":0,"sentence":"Oh nice!","mimeType":"audio/mpeg","audioBase64":"$chunk0"}""",
            """{"type":"text_delta","text":"Have you ever tried ramen?"}""",
            """{"type":"audio_chunk","index":1,"sentence":"Have you ever tried ramen?","mimeType":"audio/mpeg","audioBase64":"$chunk1"}""",
            """{"type":"grammar_tip","hasMistake":true,"original":"I never went","corrected":"I have never been","tip":"Use been after have never.","errorType":"tense"}""",
            """{"type":"done","fullReply":"Oh nice! Have you ever tried ramen?","filtered":false}"""
        ).joinToString("\n")

        coEvery { api.chatStream(any()) } returns ndjson.toResponseBody("application/x-ndjson".toMediaType())

        val repo = VoicePipelineRepositoryImpl(api, player, recorder, json)
        val events = repo.runVoiceTurn(
            wavFile = tempWav,
            history = emptyList(),
            context = testContext(),
            saveAudioOptIn = false
        ).toList()

        assertTrue(events.any { it is VoicePipelineEvent.Transcribed && it.transcript.contains("Tokyo") })
        assertTrue(events.any { it is VoicePipelineEvent.GrammarTip && it.corrected == "I have never been" })
        assertTrue(events.any { it is VoicePipelineEvent.TutorDone && it.fullReply.contains("ramen") })

        coVerify(exactly = 1) { player.resetQueue() }
        coVerify(exactly = 1) { player.enqueueAudioBytes(match { String(it) == "AUDIO_0" }, "audio/mpeg") }
        coVerify(exactly = 1) { player.enqueueAudioBytes(match { String(it) == "AUDIO_1" }, "audio/mpeg") }
        coVerify(exactly = 1) { recorder.cleanupFileIfNotSaved(tempWav, false) }

        tempWav.delete()
    }

    @Test
    fun `runVoiceTurn maps IOException to NoInternet error`() = runTest {
        val api = mockk<SpeakUpApiService>()
        val player = mockk<VoiceAudioPlayer>(relaxed = true)
        val recorder = mockk<VoiceAudioRecorder>(relaxed = true)
        val tempWav = File.createTempFile("test_offline", ".wav")

        coEvery { api.transcribeAudio(any(), any()) } throws IOException("Network down")

        val repo = VoicePipelineRepositoryImpl(api, player, recorder, json)
        val events = repo.runVoiceTurn(
            wavFile = tempWav,
            history = emptyList(),
            context = testContext(),
            saveAudioOptIn = false
        ).toList()

        assertEquals(1, events.size)
        assertEquals(VoicePipelineEvent.Failed(VoiceError.NoInternet), events.first())
        tempWav.delete()
    }
}
