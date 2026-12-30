package org.jellyfin.mobile.player.queue

import androidx.media3.common.MimeTypes

internal fun httpMediaSourceMimeType(path: String, container: String?): String? {
    val extension = path.substringBefore('?')
        .substringBefore('#')
        .substringAfterLast('/')
        .substringAfterLast('.', "")
        .lowercase()
    val containerName = container?.lowercase()

    return when {
        extension == "m3u8" || extension == "m3u" ||
            containerName == "m3u8" || containerName == "hls" -> MimeTypes.APPLICATION_M3U8
        extension == "ts" || extension == "mpegts" ||
            containerName == "ts" || containerName == "mpegts" -> MimeTypes.VIDEO_MP2T
        else -> null
    }
}
