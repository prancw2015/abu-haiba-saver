package com.abuhaiba.saver.engine

import android.content.Context
import com.abuhaiba.saver.data.AppRepository
import com.abuhaiba.saver.data.DownloadStatus
import com.abuhaiba.saver.data.DownloadTask
import com.abuhaiba.saver.data.FormatUtils
import com.abuhaiba.saver.data.HistoryItem
import com.abuhaiba.saver.service.DownloadForegroundService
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

class DownloadCoordinator(
    private val context: Context,
    private val repository: AppRepository,
    val engine: YtDlpEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()
    private val forcedStartIds = ConcurrentHashMap.newKeySet<String>()
    private val semaphore = Semaphore(2)

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    val activeCount: Int
        get() = _tasks.value.count {
            it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.SCHEDULED ||
                it.status == DownloadStatus.WAITING_WIFI ||
                it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.MERGING
        }

    fun enqueue(task: DownloadTask) {
        cancelledIds.remove(task.id)
        forcedStartIds.remove(task.id)
        _tasks.update { current -> listOf(task) + current }
        repository.addRecentLink(task.url)
        if (task.scheduledAtMillis == null || task.scheduledAtMillis <= System.currentTimeMillis()) {
            startServiceIfNeeded(task.title)
        }
        launchTask(task.id)
    }

    fun enqueueAll(newTasks: List<DownloadTask>) {
        if (newTasks.isEmpty()) return
        newTasks.forEach {
            cancelledIds.remove(it.id)
            forcedStartIds.remove(it.id)
        }
        _tasks.update { current -> newTasks.reversed() + current }
        newTasks.firstOrNull()?.let { startServiceIfNeeded(it.title) }
        newTasks.forEach { launchTask(it.id) }
    }

    fun startNow(taskId: String) {
        forcedStartIds.add(taskId)
        val existing = _tasks.value.firstOrNull { it.id == taskId } ?: return
        activeJobs[taskId]?.cancel()
        activeJobs.remove(taskId)
        updateTask(taskId) {
            it.copy(
                status = DownloadStatus.QUEUED,
                scheduledAtMillis = null,
                statusDetail = "جاري البدء الفوري..."
            )
        }
        startServiceIfNeeded(existing.title)
        launchTask(taskId)
    }

    private fun launchTask(taskId: String) {
        val job = scope.launch {
            val initialTask = _tasks.value.firstOrNull { it.id == taskId } ?: return@launch

            // 1. Handle scheduled start time
            val scheduleTime = initialTask.scheduledAtMillis
            if (scheduleTime != null && scheduleTime > System.currentTimeMillis() && !forcedStartIds.contains(taskId)) {
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.SCHEDULED,
                        statusDetail = "مجدول: ${FormatUtils.formatDateTime(scheduleTime)}"
                    )
                }
                while (System.currentTimeMillis() < scheduleTime) {
                    if (cancelledIds.contains(taskId)) {
                        updateTask(taskId) {
                            it.copy(status = DownloadStatus.CANCELLED, statusDetail = "تم إلغاء الجدولة")
                        }
                        return@launch
                    }
                    if (forcedStartIds.contains(taskId)) break
                    delay(1500L)
                }
            }

            // 2. Handle Wi-Fi Only constraint
            if (repository.settings.value.wifiOnly && !forcedStartIds.contains(taskId)) {
                while (!NetworkMonitor.isWifiConnected(context)) {
                    if (cancelledIds.contains(taskId)) {
                        updateTask(taskId) {
                            it.copy(status = DownloadStatus.CANCELLED, statusDetail = "تم الإلغاء")
                        }
                        return@launch
                    }
                    if (forcedStartIds.contains(taskId)) break
                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.WAITING_WIFI,
                            statusDetail = "بانتظار الاتصال بشبكة Wi-Fi..."
                        )
                    }
                    delay(3000L)
                }
            }

            semaphore.withPermit {
                val task = _tasks.value.firstOrNull { it.id == taskId } ?: return@withPermit
                if (cancelledIds.contains(taskId)) {
                    updateTask(taskId) {
                        it.copy(status = DownloadStatus.CANCELLED, statusDetail = "تم الإلغاء")
                    }
                    return@withPermit
                }

                startServiceIfNeeded(task.title)
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.DOWNLOADING,
                        progress = 0f,
                        statusDetail = "جاري بدء التنزيل..."
                    )
                }

                val result = engine.downloadTask(
                    task = task,
                    useCookies = repository.settings.value.useCookies
                ) { progress, eta, detail ->
                    if (cancelledIds.contains(taskId)) return@downloadTask
                    val status = if (detail.contains("دمج") || detail.contains("تحويل") ||
                        detail.contains("تضمين") || detail.contains("SponsorBlock")
                    ) {
                        DownloadStatus.MERGING
                    } else {
                        DownloadStatus.DOWNLOADING
                    }
                    updateTask(taskId) {
                        it.copy(
                            status = status,
                            progress = progress,
                            etaSeconds = eta,
                            statusDetail = detail
                        )
                    }
                    DownloadForegroundService.updateNotification(
                        context = context,
                        title = task.title,
                        detail = detail,
                        progress = progress.toInt(),
                        activeCount = activeCount
                    )
                }

                if (cancelledIds.contains(taskId)) {
                    updateTask(taskId) {
                        it.copy(status = DownloadStatus.CANCELLED, statusDetail = "تم إلغاء التنزيل")
                    }
                    return@withPermit
                }

                result.onSuccess { downloadResult ->
                    val path = downloadResult.outputFile?.absolutePath.orEmpty()
                    val size = downloadResult.fileSizeBytes
                    val doneLabel = if (task.saveToVault) {
                        "اكتمل الحفظ في الخزنة السرية"
                    } else {
                        "اكتمل الحفظ في Download/AbuHaibaSaver"
                    }
                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.COMPLETED,
                            progress = 100f,
                            etaSeconds = 0L,
                            statusDetail = doneLabel,
                            outputPath = path.ifBlank { null },
                            fileSizeBytes = size
                        )
                    }
                    repository.addHistoryItem(
                        HistoryItem(
                            id = task.id,
                            url = task.url,
                            title = task.title,
                            thumbnailUrl = task.thumbnailUrl,
                            platform = task.platform,
                            mode = task.mode,
                            qualityBadge = task.qualityBadge,
                            filePath = path,
                            fileSizeBytes = size,
                            inVault = task.saveToVault
                        )
                    )
                }.onFailure { err ->
                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.FAILED,
                            statusDetail = "فشل التنزيل",
                            errorMessage = err.localizedMessage ?: "خطأ غير معروف"
                        )
                    }
                }
            }
            activeJobs.remove(taskId)
            if (activeCount == 0) {
                DownloadForegroundService.stop(context)
            }
        }
        activeJobs[taskId] = job
    }

    fun cancel(taskId: String) {
        cancelledIds.add(taskId)
        engine.cancelDownload(taskId)
        activeJobs[taskId]?.cancel()
        activeJobs.remove(taskId)
        updateTask(taskId) {
            it.copy(status = DownloadStatus.CANCELLED, statusDetail = "تم إلغاء التنزيل")
        }
        if (activeCount == 0) {
            DownloadForegroundService.stop(context)
        }
    }

    fun retry(taskId: String) {
        val existing = _tasks.value.firstOrNull { it.id == taskId } ?: return
        cancelledIds.remove(taskId)
        forcedStartIds.add(taskId)
        updateTask(taskId) {
            it.copy(
                status = DownloadStatus.QUEUED,
                progress = 0f,
                etaSeconds = -1L,
                statusDetail = "في قائمة الانتظار...",
                errorMessage = null
            )
        }
        startServiceIfNeeded(existing.title)
        launchTask(taskId)
    }

    fun removeTask(taskId: String) {
        if (activeJobs.containsKey(taskId)) {
            cancel(taskId)
        }
        _tasks.update { list -> list.filterNot { it.id == taskId } }
    }

    fun clearFinished() {
        _tasks.update { list ->
            list.filter {
                it.status == DownloadStatus.QUEUED ||
                    it.status == DownloadStatus.SCHEDULED ||
                    it.status == DownloadStatus.WAITING_WIFI ||
                    it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.MERGING
            }
        }
    }

    private fun updateTask(id: String, transform: (DownloadTask) -> DownloadTask) {
        _tasks.update { list ->
            list.map { if (it.id == id) transform(it) else it }
        }
    }

    private fun startServiceIfNeeded(title: String) {
        DownloadForegroundService.start(
            context = context,
            title = title,
            activeCount = activeCount.coerceAtLeast(1)
        )
    }
}
