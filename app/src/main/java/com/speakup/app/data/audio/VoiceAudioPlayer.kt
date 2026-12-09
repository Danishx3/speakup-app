package com.speakup.app.data.audio

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoiceAudioPlayer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var exoPlayer: ExoPlayer? = null
    private val tempFiles = mutableListOf<File>()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private fun ensurePlayerOnMain(): ExoPlayer {
        val existing = exoPlayer
        if (existing != null) return existing

        return ExoPlayer.Builder(context).build().apply {
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    _isPlaying.value = isPlaying
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                        _isPlaying.value = false
                    }
                }
            })
            exoPlayer = this
        }
    }

    suspend fun resetQueue() = withContext(Dispatchers.Main) {
        exoPlayer?.stop()
        exoPlayer?.clearMediaItems()
        _isPlaying.value = false
        deleteTempFiles()
    }

    suspend fun enqueueAudioBytes(bytes: ByteArray, mimeType: String, speed: Float = 1.0f) {
        if (bytes.isEmpty()) return
        val file = withContext(Dispatchers.IO) {
            val ext = if (mimeType.contains("wav")) "wav" else "mp3"
            val dir = File(context.cacheDir, "tts_chunks").apply { mkdirs() }
            File(dir, "chunk_${System.nanoTime()}.$ext").apply {
                writeBytes(bytes)
            }
        }
        withContext(Dispatchers.Main) {
            tempFiles.add(file)
            val player = ensurePlayerOnMain()
            player.setPlaybackSpeed(speed.coerceIn(0.6f, 1.5f))
            player.addMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                player.prepare()
            }
            if (!player.playWhenReady) {
                player.playWhenReady = true
            }
            if (!player.isPlaying) {
                player.play()
            }
        }
    }

    suspend fun playSingle(bytes: ByteArray, mimeType: String, speed: Float = 1.0f) {
        resetQueue()
        enqueueAudioBytes(bytes, mimeType, speed)
    }

    suspend fun stop() = withContext(Dispatchers.Main) {
        exoPlayer?.stop()
        exoPlayer?.clearMediaItems()
        _isPlaying.value = false
        deleteTempFiles()
    }

    private fun deleteTempFiles() {
        val iter = tempFiles.iterator()
        while (iter.hasNext()) {
            val file = iter.next()
            if (file.exists()) {
                file.delete()
            }
            iter.remove()
        }
    }
}
