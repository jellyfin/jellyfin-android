package org.jellyfin.mobile.player.ui

import android.view.ContextThemeWrapper
import android.view.View.MeasureSpec
import androidx.core.view.children
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.test.platform.app.InstrumentationRegistry
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.type.AssRenderType
import io.github.peerless2012.ass.media.widget.AssSubtitleTextureView
import org.jellyfin.mobile.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.FutureTask

class PlayerSubtitlesTest {
    @Test
    fun zoomFitsSubtitlesWithoutStretchingBitmaps() = withPlayer { player ->
        val subtitles = requireNotNull(player.subtitleView)
        val frame = subtitles.parent as AspectRatioFrameLayout
        player.setupSubtitles(null)

        frame.setAspectRatio(16f / 9)
        player.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        player.layoutAt(2400, 1080)
        assertTrue(frame.height > player.height)
        assertEquals(frame.width, subtitles.width)
        assertEquals(player.height.toFloat(), subtitles.height * subtitles.scaleY, 1f)
        assertEquals(subtitles.scaleX, subtitles.scaleY, 0f)

        player.setPadding(0, 0, 0, 144)
        player.layoutAt(2400, 1080)
        assertEquals(936f, subtitles.height * subtitles.scaleY, 1f)

        player.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        player.layoutAt(2400, 1080)
        assertEquals(1f, subtitles.scaleY, 0f)
    }

    @Test
    fun zoomAndTrackChangesWhilePaused() = withPlayer { player ->
        val frame = requireNotNull(player.subtitleView).parent as AspectRatioFrameLayout
        val handler = AssHandler(AssRenderType.OVERLAY_OPEN_GL)
        player.setupSubtitles(handler)
        frame.setAspectRatio(16f / 9)
        player.layoutAt(1920, 1080)
        val overlay = frame.children.filterIsInstance<AssOverlay>().single()
        assertEquals(0, overlay.childCount)

        val format = Format.Builder().setId("1").setSampleMimeType(MimeTypes.TEXT_SSA).build()
        val group = Tracks.Group(TrackGroup(format), false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(true))
        val tracks = Tracks(listOf(group))

        fun select(selection: Tracks) {
            handler.onTracksChanged(selection)
            overlay.onTracksChanged(selection)
        }

        handler.createTrack(format)
        handler.videoTime = 0
        select(tracks)
        player.layoutAt(1920, 1080)
        val assView = overlay.getChildAt(0)
        assertTrue(assView is AssSubtitleTextureView)

        player.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        player.layoutAt(1920, 1080)
        assertSame(assView, overlay.getChildAt(0))

        player.setPadding(0, 0, 0, 144)
        player.layoutAt(1920, 1080)
        assertTrue(overlay.getChildAt(0) is ZoomedAssView)

        player.setPadding(0, 0, 0, 0)
        player.layoutAt(2400, 1080)
        val zoomed = overlay.getChildAt(0)
        assertTrue(zoomed is ZoomedAssView)
        assertEquals(frame.height, zoomed.height)

        select(Tracks.EMPTY)
        assertTrue(overlay.isInvisible)

        select(tracks)
        assertTrue(overlay.isVisible)
        assertSame(zoomed, overlay.getChildAt(0))

        player.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        player.layoutAt(2400, 1080)
        assertSame(assView, overlay.getChildAt(0))
        handler.release()
    }

    private fun withPlayer(block: (PlayerView) -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val check = FutureTask<Unit> {
            block(PlayerView(ContextThemeWrapper(instrumentation.targetContext, R.style.AppTheme)))
        }
        instrumentation.runOnMainSync(check)
        check.get()
    }

    private fun PlayerView.layoutAt(width: Int, height: Int) {
        fun exact(size: Int) = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)
        measure(exact(width), exact(height))
        layout(0, 0, width, height)
    }
}
