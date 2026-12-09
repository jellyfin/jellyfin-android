package org.jellyfin.mobile.player.queue

import androidx.media3.common.MimeTypes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class HttpMediaSourceMimeTypeTest {
    @Test
    fun `uses MPEG-TS for a raw ts URL`() {
        assertEquals(MimeTypes.VIDEO_MP2T, httpMediaSourceMimeType("http://server/stream.ts", null))
    }

    @Test
    fun `uses MPEG-TS container when URL has no extension`() {
        assertEquals(MimeTypes.VIDEO_MP2T, httpMediaSourceMimeType("http://server/stream", "ts"))
    }

    @Test
    fun `uses HLS for a playlist URL with query parameters`() {
        assertEquals(MimeTypes.APPLICATION_M3U8, httpMediaSourceMimeType("http://server/live.m3u8?token=abc", "ts"))
    }

    @Test
    fun `uses HLS when the container identifies a playlist`() {
        assertEquals(MimeTypes.APPLICATION_M3U8, httpMediaSourceMimeType("http://server/live", "m3u8"))
    }

    @Test
    fun `leaves other URLs to Media3 content inference`() {
        assertNull(httpMediaSourceMimeType("http://server/video.mp4", "mp4"))
    }
}
