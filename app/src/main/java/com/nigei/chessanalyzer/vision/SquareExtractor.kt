package com.nigei.chessanalyzer.vision

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

class SquareExtractor {
    fun extract(bitmap: Bitmap, board: BoardQuad): Array<Bitmap> {
        require(bitmap.width > 0 && bitmap.height > 0) { "Bitmap must not be empty" }
        val rgba = Mat()
        val warped = Mat()
        val sourceCorners = canonicalSourceCorners(board)
        val source = MatOfPoint2f(*sourceCorners.toTypedArray())
        val destination = MatOfPoint2f(
            Point(0.0, 0.0),
            Point(BOARD_SIZE.toDouble(), 0.0),
            Point(BOARD_SIZE.toDouble(), BOARD_SIZE.toDouble()),
            Point(0.0, BOARD_SIZE.toDouble())
        )
        val transform = Imgproc.getPerspectiveTransform(source, destination)
        try {
            Utils.bitmapToMat(bitmap, rgba)
            Imgproc.warpPerspective(rgba, warped, transform, Size(BOARD_SIZE.toDouble(), BOARD_SIZE.toDouble()))
            return Array(64) { index ->
                val square = warped.submat(squareRect(index))
                try {
                    val cell = square.clone()
                    try {
                        Bitmap.createBitmap(SQUARE_SIZE, SQUARE_SIZE, Bitmap.Config.ARGB_8888).also {
                            Utils.matToBitmap(cell, it)
                        }
                    } finally {
                        cell.release()
                    }
                } finally {
                    square.release()
                }
            }
        } finally {
            rgba.release()
            warped.release()
            source.release()
            destination.release()
            transform.release()
        }
    }

    internal fun canonicalSourceCorners(board: BoardQuad): List<Point> =
        if (board.orientation == BoardOrientation.WHITE_AT_BOTTOM) {
            board.corners
        } else {
            listOf(
                board.corners[2],
                board.corners[3],
                board.corners[0],
                board.corners[1]
            )
        }

    internal fun squareRect(index: Int): Rect {
        require(index in 0 until 64) { "Square index must be between 0 and 63" }
        val rank = index / 8
        val file = index % 8
        return Rect(file * SQUARE_SIZE, (7 - rank) * SQUARE_SIZE, SQUARE_SIZE, SQUARE_SIZE)
    }

    private companion object {
        const val SQUARE_SIZE = 80
        const val BOARD_SIZE = SQUARE_SIZE * 8
    }
}
