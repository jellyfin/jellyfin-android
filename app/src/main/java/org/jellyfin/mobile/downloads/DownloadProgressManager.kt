package org.jellyfin.mobile.downloads

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Keeps track of download progress for running downloads so the UI can display it.
 */
class DownloadProgressManager {
    private val _progress = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val progress: StateFlow<Map<Long, Int>> = _progress.asStateFlow()

    fun setProgress(downloadId: Long, progress: Int) {
        _progress.update { current ->
            current + (downloadId to progress.coerceIn(0, 100))
        }
    }

    fun clearProgress(downloadId: Long) {
        _progress.update { current -> current - downloadId }
    }
}
