package com.abuhaiba.saver

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import com.abuhaiba.saver.data.AppRepository
import com.abuhaiba.saver.engine.DownloadCoordinator
import com.abuhaiba.saver.engine.YtDlpEngine
import com.abuhaiba.saver.library.AudioPlayerController
import com.abuhaiba.saver.library.MediaLibraryManager
import com.abuhaiba.saver.service.DownloadForegroundService

class AbuHaibaApp : Application(), ImageLoaderFactory {

    lateinit var repository: AppRepository
        private set
    lateinit var engine: YtDlpEngine
        private set
    lateinit var downloadCoordinator: DownloadCoordinator
        private set
    lateinit var libraryManager: MediaLibraryManager
        private set
    lateinit var audioPlayer: AudioPlayerController
        private set

    override fun onCreate() {
        super.onCreate()
        repository = AppRepository(this)
        engine = YtDlpEngine(this)
        downloadCoordinator = DownloadCoordinator(this, repository, engine)
        libraryManager = MediaLibraryManager(this)
        audioPlayer = AudioPlayerController(this)
        DownloadForegroundService.ensureChannel(this)
    }

    override fun onTerminate() {
        audioPlayer.stop()
        super.onTerminate()
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .crossfade(true)
            .build()
    }
}
