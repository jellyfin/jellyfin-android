package org.jellyfin.mobile.player.ui

import io.github.peerless2012.ass.AssTex
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Test

class SubtitleOffsetsTest {
    @Test
    fun clippedOutlineMovesWithTheTextButTheSignStaysInPlace() {
        val sign = AssTex(100, 300, 30, 40, 0)
        val outline = AssTex(100, 1160, 80, 56, 0)
        val text = AssTex(102, 1162, 76, 52, 0)
        val offsets = subtitleOffsets(arrayOf(sign, outline, text), 135, 1215, horizontal = false)
        assertArrayEquals(intArrayOf(0, -1, -1), offsets)
    }

    @Test
    fun dialogueDoesNotMoveASignInAnotherColumn() {
        val sign = AssTex(100, 1140, 100, 40, 0)
        val dialogue = AssTex(900, 1290, 600, 50, 0)
        val offsets = subtitleOffsets(arrayOf(sign, dialogue), 135, 1215, horizontal = false)
        assertArrayEquals(intArrayOf(0, -125), offsets)
    }

    @Test
    fun separateRowsMoveOnlyAsFarAsNeeded() {
        val first = AssTex(5, 100, 120, 40, 0)
        val second = AssTex(20, 200, 80, 40, 0)
        val offsets = subtitleOffsets(arrayOf(first, second), 50, 1050, horizontal = true)
        assertArrayEquals(intArrayOf(45, 30), offsets)
    }
}
