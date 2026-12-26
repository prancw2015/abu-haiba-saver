package com.abuhaiba.saver.library

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class AudioPlayerState(
    val currentPath: String? = null,
    val currentTitle: String = "",
    val queue: List<String> = emptyList(),
    val queueIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0
)

class AudioPlayerController(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var player: MediaPlayer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var progressJob: Job? = null
    private var consecutiveFailures = 0

    private val _state = MutableStateFlow(AudioPlayerState())
    val state: StateFlow<AudioPlayerState> = _state.asStateFlow()

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                runCatching { player?.pause() }
                _state.update { it.copy(isPlaying = false) }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                runCatching { player?.pause() }
                _state.update { it.copy(isPlaying = false) }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                runCatching { player?.setVolume(0.25f, 0.25f) }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                runCatching { player?.setVolume(1.0f, 1.0f) }
            }
        }
    }

    private fun requestAudioFocus(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
                .also { focusRequest = it }
            audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(focusChangeListener)
            }
        }
    }

    fun playTrack(path: String, queue: List<String> = listOf(path)) {
        val file = File(path)
        if (!file.exists()) {
            consecutiveFailures++
            if (consecutiveFailures < queue.size && queue.size > 1) {
                playNext(queue, queue.indexOf(path).takeIf { it >= 0 } ?: 0)
            } else {
                stop()
            }
            return
        }
        releasePlayer()
        requestAudioFocus()

        val index = queue.indexOf(path).takeIf { it >= 0 } ?: 0
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(path)
                setOnPreparedListener {
                    consecutiveFailures = 0
                    it.start()
                    _state.value = AudioPlayerState(
                        currentPath = path,
                        currentTitle = file.nameWithoutExtension,
                        queue = queue,
                        queueIndex = index,
                        isPlaying = true,
                        positionMs = 0,
                        durationMs = it.duration.coerceAtLeast(0)
                    )
                    startProgressTicker()
                }
                setOnErrorListener { _, _, _ ->
                    consecutiveFailures++
                    if (consecutiveFailures < queue.size && queue.size > 1) {
                        playNext(queue, index)
                    } else {
                        stop()
                    }
                    true
                }
                setOnCompletionListener {
                    playNext()
                }
                prepareAsync()
            }
            player = mp
        }.onFailure {
            consecutiveFailures++
            if (consecutiveFailures < queue.size && queue.size > 1) {
                playNext(queue, index)
            } else {
                stop()
            }
        }
    }

    fun togglePlayPause() {
        val mp = player ?: return
        if (mp.isPlaying) {
            mp.pause()
            _state.update { it.copy(isPlaying = false) }
        } else {
            if (requestAudioFocus()) {
                mp.start()
                _state.update { it.copy(isPlaying = true) }
                startProgressTicker()
            }
        }
    }

    fun seekTo(positionMs: Int) {
        val mp = player ?: return
        runCatching { mp.seekTo(positionMs.coerceIn(0, _state.value.durationMs)) }
        _state.update { it.copy(positionMs = positionMs) }
    }

    fun playNext() {
        val s = _state.value
        playNext(s.queue, s.queueIndex)
    }

    private fun playNext(queue: List<String>, fromIndex: Int) {
        if (queue.isEmpty()) return
        val next = (fromIndex + 1) % queue.size
        playTrack(queue[next], queue)
    }

    fun playPrevious() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val prev = if (s.queueIndex - 1 < 0) s.queue.lastIndex else s.queueIndex - 1
        playTrack(s.queue[prev], s.queue)
    }

    fun stop() {
        consecutiveFailures = 0
        releasePlayer()
        abandonAudioFocus()
        _state.value = AudioPlayerState()
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (player?.isPlaying == true) {
                val pos = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)
                _state.update { it.copy(positionMs = pos) }
                delay(450L)
            }
        }
    }

    private fun releasePlayer() {
        progressJob?.cancel()
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
    }
}
