package org.jellyfin.mobile.player.ui

import android.view.ContextThemeWrapper
import android.view.View.MeasureSpec
import androidx.core.view.children
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.test.platform.app.InstrumentationRegistry
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.type.AssRenderType
import io.github.peerless2012.ass.media.widget.AssSubtitleView
import org.jellyfin.mobile.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.FutureTask

class PlayerZoomControllerTest {
    @Test
    fun zoomFitsSubtitlesWithoutStretchingBitmaps() = withPlayer { player ->
        val subtitles = requireNotNull(player.subtitleView)
        val frame = subtitles.parent as AspectRatioFrameLayout
        val controller = PlayerZoomController(player)

        frame.setAspectRatio(16f / 9)
        controller.setZoomEnabled(true)
        player.layoutAt(2400, 1080)
        assertTrue(frame.height > player.height)
        assertEquals(frame.width, subtitles.width)
        assertEquals(player.height.toFloat(), subtitles.height * subtitles.scaleY, 1f)
        assertEquals(subtitles.scaleX, subtitles.scaleY, 0f)

        controller.setZoomEnabled(false)
        player.layoutAt(2400, 1080)
        assertEquals(1f, subtitles.scaleY, 0f)
    }

    @Test
    fun zoomKeepsTheAssViewWhenTheVideoAlreadyFits() = withPlayer { player ->
        val frame = requireNotNull(player.subtitleView).parent as AspectRatioFrameLayout
        val controller = PlayerZoomController(player, AssHandler(AssRenderType.OVERLAY_OPEN_GL))
        frame.setAspectRatio(16f / 9)
        player.layoutAt(1920, 1080)
        val assView = frame.children.filterIsInstance<AssSubtitleView>().single()

        controller.setZoomEnabled(true)
        player.layoutAt(1920, 1080)
        assertSame(frame, assView.parent)
        controller.setZoomEnabled(false)
        player.layoutAt(1920, 1080)
        assertSame(frame, assView.parent)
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
