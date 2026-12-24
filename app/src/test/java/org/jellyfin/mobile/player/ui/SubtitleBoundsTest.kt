package org.jellyfin.mobile.player.ui

import androidx.compose.ui.geometry.Rect
import io.github.peerless2012.ass.AssTex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SubtitleBoundsTest {
    @Test
    fun clippedOutlineMovesWithTheTextButTheSignStaysInPlace() {
        val sign = AssTex(100, 300, 30, 40, 0)
        val outline = AssTex(100, 1160, 80, 56, 0)
        val text = AssTex(102, 1162, 76, 52, 0)
        val bounds = subtitleBounds(arrayOf(sign, outline, text), Rect(0f, 135f, 2400f, 1215f))
        assertEquals(listOf(300f, 1159f, 1161f), bounds.map { it.top })
    }

    @Test
    fun dialogueDoesNotMoveASignInAnotherColumn() {
        val sign = AssTex(100, 1140, 100, 40, 0)
        val dialogue = AssTex(900, 1290, 600, 50, 0)
        val bounds = subtitleBounds(arrayOf(sign, dialogue), Rect(0f, 135f, 2400f, 1215f))
        assertEquals(listOf(1140f, 1165f), bounds.map { it.top })
    }

    @Test
    fun separateRowsMoveOnlyAsFarAsNeeded() {
        val first = AssTex(5, 100, 120, 40, 0)
        val second = AssTex(20, 200, 80, 40, 0)
        val bounds = subtitleBounds(arrayOf(first, second), Rect(50f, 0f, 1050f, 600f))
        assertEquals(listOf(50f, 50f), bounds.map { it.left })
    }

    @Test
    fun wideDialogueScalesWithItsOutlineWithoutMovingTheSign() {
        val sign = AssTex(600, 100, 300, 80, 0)
        val outline = AssTex(60, 950, 1800, 100, 0)
        val text = AssTex(70, 960, 1780, 80, 0)
        val bounds = subtitleBounds(arrayOf(sign, outline, text), Rect(240f, 0f, 1680f, 1080f))
        assertEquals(Rect(600f, 100f, 900f, 180f), bounds[0])
        assertEquals(Rect(240f, 960f, 1680f, 1040f), bounds[1])
        assertEquals(Rect(248f, 968f, 1672f, 1032f), bounds[2])
    }

    @Test
    fun twoRowsBelowTheScreenKeepTheirSpacing() {
        val first = AssTex(300, 1230, 900, 40, 0)
        val second = AssTex(300, 1290, 900, 40, 0)
        val bounds = subtitleBounds(arrayOf(first, second), Rect(0f, 135f, 2400f, 1215f))
        assertEquals(listOf(1115f, 1175f), bounds.map { it.top })
    }

    @Test
    fun movingTheMiddleRowAlsoMovesTheTopRow() {
        val rows = Array(3) { AssTex(0, 3 + it * 10, 100, 9, 0) }
        val bounds = subtitleBounds(rows, Rect(0f, 0f, 100f, 30f))
        assertEquals(listOf(1f, 11f, 21f), bounds.map { it.top })
    }

    @Test
    fun dialogueDoesNotMoveASignOutsideBothRowsPaths() {
        val bottom = AssTex(100, 1220, 500, 60, 0)
        val upper = AssTex(500, 1115, 1300, 50, 0)
        val sign = AssTex(1500, 1180, 200, 30, 0)
        val bounds = subtitleBounds(arrayOf(bottom, upper, sign), Rect(0f, 135f, 2400f, 1215f))
        assertEquals(1155f, bounds[0].top)
        assertEquals(1050f, bounds[1].top)
        assertEquals(1180f, bounds[2].top)
    }

    @Test
    fun reorderingNonOverlappingSubtitlesDoesNotMoveThem() {
        val left = AssTex(100, 1160, 300, 80, 0)
        val right = AssTex(600, 1150, 400, 100, 0)
        val upper = AssTex(300, 1060, 400, 70, 0)
        val viewport = Rect(0f, 135f, 2400f, 1215f)
        val leftFirst = subtitleBounds(arrayOf(left, right, upper), viewport)
        val rightFirst = subtitleBounds(arrayOf(right, left, upper), viewport)
        assertEquals(leftFirst, listOf(rightFirst[1], rightFirst[0], rightFirst[2]))
    }
}
