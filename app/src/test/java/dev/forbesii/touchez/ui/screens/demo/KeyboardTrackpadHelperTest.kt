package dev.forbesii.touchez.ui.screens.demo

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyboardTrackpadHelperTest {

    @Test
    fun softWrappedIntermediateLineStopsBeforeNextVisualLine() {
        // Simulates a wrapped line where index 80 is the start of the wrapped continuation ("trackpad.")
        val maxOffset = maxCursorOffsetForVisualLine(
            textLength = 140,
            lineIndex = 1,
            lineCount = 5,
            lineStart = 50,
            rawLineEnd = 80
        )
        assertEquals(79, maxOffset)
    }

    @Test
    fun hardNewlineLineStopsBeforeNewlineCharacter() {
        val maxOffset = maxCursorOffsetForVisualLine(
            textLength = 140,
            lineIndex = 0,
            lineCount = 5,
            lineStart = 0,
            rawLineEnd = 50
        )
        assertEquals(49, maxOffset)
    }

    @Test
    fun emptyIntermediateLineClampsToLineStart() {
        val maxOffset = maxCursorOffsetForVisualLine(
            textLength = 100,
            lineIndex = 2,
            lineCount = 4,
            lineStart = 40,
            rawLineEnd = 40
        )
        assertEquals(40, maxOffset)
    }

    @Test
    fun lastVisualLineAllowsEndOfText() {
        val maxOffset = maxCursorOffsetForVisualLine(
            textLength = 140,
            lineIndex = 4,
            lineCount = 5,
            lineStart = 120,
            rawLineEnd = 140
        )
        assertEquals(140, maxOffset)
    }
}
