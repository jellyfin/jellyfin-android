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
}
