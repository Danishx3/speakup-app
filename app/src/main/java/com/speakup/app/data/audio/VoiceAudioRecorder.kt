package com.speakup.app.data.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton

sealed interface RecordingResult {
    data class Success(val wavFile: File, val durationMs: Long) : RecordingResult
    data object PermissionDenied : RecordingResult
    data object EmptyOrTooShort : RecordingResult
    data class Error(val message: String) : RecordingResult
}

@Singleton
class VoiceAudioRecorder @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        const val SAMPLE_RATE_HZ = 16_000
        private const val MIN_VALID_DURATION_MS = 350L
        private const val SPEECH_ONSET_THRESHOLD = 0.06f
        private const val SILENCE_THRESHOLD = 0.025f
        private const val AUTO_STOP_SILENCE_MS = 1_600L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L
    private var totalPcmBytes: Long = 0L

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun startRecording(
        autoSilenceDetect: Boolean = false,
        onSilenceDetected: (() -> Unit)? = null
    ): Boolean {
        if (!hasMicPermission()) return false
        if (_isRecording.value) return true

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(SAMPLE_RATE_HZ / 2)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2
        )

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }

        val dir = File(context.cacheDir, "recordings").apply { mkdirs() }
        val file = File(dir, "rec_${System.currentTimeMillis()}.wav")
        file.outputStream().use { it.write(WavHeaderHelper.buildHeader(0L, SAMPLE_RATE_HZ)) }

        outputFile = file
        audioRecord = recorder
        totalPcmBytes = 0L
        startedAtMs = System.currentTimeMillis()
        _isRecording.value = true
        _amplitude.value = 0f

        recorder.startRecording()

        recordingJob = scope.launch {
            val shortBuf = ShortArray(1024)
            val byteBuf = ByteBuffer.allocate(shortBuf.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            var speechDetected = false
            var silenceStartedAtMs: Long? = null

            FileOutputStream(file, true).use { fos ->
                while (isActive && _isRecording.value) {
                    val read = recorder.read(shortBuf, 0, shortBuf.size)
                    if (read > 0) {
                        byteBuf.clear()
                        for (i in 0 until read) {
                            byteBuf.putShort(shortBuf[i])
                        }
                        fos.write(byteBuf.array(), 0, read * 2)
                        totalPcmBytes += (read * 2).toLong()

                        val level = WavHeaderHelper.calculateNormalizedRms(shortBuf, read)
                        _amplitude.value = level

                        if (autoSilenceDetect) {
                            val now = System.currentTimeMillis()
                            if (level >= SPEECH_ONSET_THRESHOLD) {
                                speechDetected = true
                                silenceStartedAtMs = null
                            } else if (speechDetected && level < SILENCE_THRESHOLD) {
                                val silenceStart = silenceStartedAtMs ?: now.also { silenceStartedAtMs = it }
                                if (now - silenceStart >= AUTO_STOP_SILENCE_MS) {
                                    withContext(Dispatchers.Main) {
                                        onSilenceDetected?.invoke()
                                    }
                                    break
                                }
                            }
                        }
                    }
                }
            }
        }
        return true
    }

    suspend fun stopRecording(): RecordingResult = withContext(Dispatchers.IO) {
        if (!hasMicPermission()) return@withContext RecordingResult.PermissionDenied
        if (!_isRecording.value) {
            return@withContext RecordingResult.EmptyOrTooShort
        }

        _isRecording.value = false
        _amplitude.value = 0f

        try {
            recordingJob?.cancel()
            recordingJob = null
            audioRecord?.apply {
                if (recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    stop()
                }
                release()
            }
            audioRecord = null

            val file = outputFile ?: return@withContext RecordingResult.EmptyOrTooShort
            val durationMs = System.currentTimeMillis() - startedAtMs
            if (durationMs < MIN_VALID_DURATION_MS || totalPcmBytes < 3_200L) {
                file.delete()
                return@withContext RecordingResult.EmptyOrTooShort
            }

            WavHeaderHelper.writeHeaderToFile(file, totalPcmBytes, SAMPLE_RATE_HZ)
            RecordingResult.Success(wavFile = file, durationMs = durationMs)
        } catch (e: Exception) {
            outputFile?.delete()
            RecordingResult.Error(e.localizedMessage ?: "Audio recording error")
        } finally {
            outputFile = null
        }
    }

    fun cleanupFileIfNotSaved(file: File, saveOptIn: Boolean) {
        if (!saveOptIn && file.exists()) {
            file.delete()
        }
    }
}
