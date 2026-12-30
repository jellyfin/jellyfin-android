package org.jellyfin.mobile.sessionbrowser

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource.HttpDataSourceException
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo

internal data class PlaybackTag(val account: String?, val resuming: Boolean)

internal class LibraryMediaSourceFactory(
    private val defaultFactory: MediaSource.Factory,
) : MediaSource.Factory by defaultFactory {
    private var defaultPolicy: LoadErrorHandlingPolicy = DefaultLoadErrorHandlingPolicy()

    override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: LoadErrorHandlingPolicy) = apply {
        defaultPolicy = loadErrorHandlingPolicy
    }

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val resuming = (mediaItem.localConfiguration?.tag as? PlaybackTag)?.resuming == true
        val policy = if (resuming) ResumptionLoadErrorPolicy(defaultPolicy) else defaultPolicy
        return defaultFactory.setLoadErrorHandlingPolicy(policy).createMediaSource(mediaItem)
    }
}

/** Android Auto can request Play before the phone has switched from home Wi-Fi to mobile data. */
internal class ResumptionLoadErrorPolicy(
    private val delegate: LoadErrorHandlingPolicy,
) : LoadErrorHandlingPolicy by delegate {
    private var starting = true

    override fun getMinimumLoadableRetryCount(dataType: Int): Int {
        val minimum = delegate.getMinimumLoadableRetryCount(dataType)
        return if (starting) maxOf(minimum, STARTUP_RETRIES) else minimum
    }

    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorInfo): Long {
        val delay = delegate.getRetryDelayMsFor(loadErrorInfo)
        val minimum = delegate.getMinimumLoadableRetryCount(loadErrorInfo.mediaLoadData.dataType)
        if (!starting || loadErrorInfo.errorCount <= minimum || delay == C.TIME_UNSET) return delay

        val reason = (loadErrorInfo.exception as? HttpDataSourceException)?.reason
        val connectionError = reason == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            reason == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        val withinWindow = loadErrorInfo.loadEventInfo.loadDurationMs + delay <= STARTUP_WINDOW_MS
        return if (connectionError && withinWindow && loadErrorInfo.errorCount <= STARTUP_RETRIES) {
            delay
        } else {
            C.TIME_UNSET
        }
    }

    override fun onLoadTaskConcluded(loadTaskId: Long) {
        starting = false
        delegate.onLoadTaskConcluded(loadTaskId)
    }

    private companion object {
        const val STARTUP_RETRIES = 7
        const val STARTUP_WINDOW_MS = 25_000L
    }
}
