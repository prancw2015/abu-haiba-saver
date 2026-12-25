package com.abuhaiba.saver.library

import android.media.MediaPlayer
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

class AudioPlayerController {

    private var player: MediaPlayer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(AudioPlayerState())
    val state: StateFlow<AudioPlayerState> = _state.asStateFlow()

    fun playTrack(path: String, queue: List<String> = listOf(path)) {
        val file = File(path)
        if (!file.exists()) return
        releasePlayer()

        val index = queue.indexOf(path).takeIf { it >= 0 } ?: 0
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(path)
                setOnPreparedListener {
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
                setOnCompletionListener {
                    playNext()
                }
                prepareAsync()
            }
            player = mp
        }
    }

    fun togglePlayPause() {
        val mp = player ?: return
        if (mp.isPlaying) {
            mp.pause()
            _state.update { it.copy(isPlaying = false) }
        } else {
            mp.start()
            _state.update { it.copy(isPlaying = true) }
            startProgressTicker()
        }
    }

    fun seekTo(positionMs: Int) {
        val mp = player ?: return
        runCatching { mp.seekTo(positionMs.coerceIn(0, _state.value.durationMs)) }
        _state.update { it.copy(positionMs = positionMs) }
    }

    fun playNext() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val next = (s.queueIndex + 1) % s.queue.size
        playTrack(s.queue[next], s.queue)
    }

    fun playPrevious() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val prev = if (s.queueIndex - 1 < 0) s.queue.lastIndex else s.queueIndex - 1
        playTrack(s.queue[prev], s.queue)
    }

    fun stop() {
        releasePlayer()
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
