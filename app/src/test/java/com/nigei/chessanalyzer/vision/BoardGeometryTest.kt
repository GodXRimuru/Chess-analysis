package com.nigei.chessanalyzer.vision

import org.junit.Assert.assertEquals
import org.junit.Test
import org.opencv.core.Point
import org.opencv.core.Rect

class BoardGeometryTest {
    @Test
    fun ordersCornersFromTopLeftClockwise() {
        val ordered = BoardDetector().orderCorners(
            listOf(
                Point(20.0, 30.0),
                Point(220.0, 20.0),
                Point(230.0, 230.0),
                Point(10.0, 240.0)
            )
        )

        assertEquals(Point(20.0, 30.0), ordered[0])
        assertEquals(Point(220.0, 20.0), ordered[1])
        assertEquals(Point(230.0, 230.0), ordered[2])
        assertEquals(Point(10.0, 240.0), ordered[3])
    }

    @Test
    fun squareIndicesMapA1ToH8AcrossTheRectifiedBoard() {
        val extractor = SquareExtractor()
        assertEquals(0, extractor.squareRect(0).x)
        assertEquals(560, extractor.squareRect(0).y)
        assertEquals(560, extractor.squareRect(7).x)
        assertEquals(0, extractor.squareRect(63).y)
    }

    @Test
    fun rotatesPerspectiveInputWhenBlackIsAtTheBottom() {
        val corners = listOf(
            Point(0.0, 0.0),
            Point(640.0, 0.0),
            Point(640.0, 640.0),
            Point(0.0, 640.0)
        )
        val board = BoardQuad(corners, Rect(0, 0, 640, 640), BoardOrientation.BLACK_AT_BOTTOM)

        assertEquals(
            listOf(corners[2], corners[3], corners[0], corners[1]),
            SquareExtractor().canonicalSourceCorners(board)
        )
    }
}
