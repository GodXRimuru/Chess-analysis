package com.nigei.chessanalyzer.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FenBuilderTest {
    private val fenBuilder = FenBuilder()

    @Test
    fun buildsAndValidatesFenFromA1ToH8Squares() {
        val squares = Array(64) { "empty" }
        squares[4] = "wK"
        squares[60] = "bK"
        squares[0] = "wR"
        squares[63] = "bQ"

        assertEquals(
            "4k2q/8/8/8/8/8/8/R3K3 w - - 0 1",
            fenBuilder.build(squares, "w", "-", "-")
        )
    }

    @Test
    fun rejectsInvalidBoardAndMetadata() {
        val squares = Array(64) { "empty" }
        squares[4] = "wK"
        squares[60] = "bK"
        squares[0] = "wX"

        assertThrows(IllegalArgumentException::class.java) {
            fenBuilder.build(squares, "w", "-", "-")
        }
        assertThrows(IllegalArgumentException::class.java) {
            fenBuilder.build(Array(63) { "empty" }, "w", "-", "-")
        }
        assertThrows(IllegalArgumentException::class.java) {
            fenBuilder.build(Array(64) { "empty" }, "x", "-", "-")
        }
    }
}
