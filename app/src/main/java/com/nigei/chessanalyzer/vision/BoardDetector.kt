package com.nigei.chessanalyzer.vision

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.hypot

enum class BoardOrientation {
    WHITE_AT_BOTTOM,
    BLACK_AT_BOTTOM
}

data class BoardQuad(
    val corners: List<Point>,
    val rect: Rect,
    val orientation: BoardOrientation
) {
    init {
        require(corners.size == 4) { "A board quadrilateral must have four corners" }
    }
}

class BoardDetector {
    fun detect(bitmap: Bitmap): BoardQuad? {
        require(bitmap.width > 0 && bitmap.height > 0) { "Bitmap must not be empty" }

        val rgba = Mat()
        val gray = Mat()
        try {
            Utils.bitmapToMat(bitmap, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            val detected = detectByContours(gray) ?: detectByProjection(gray) ?: return null
            return detected.copy(orientation = inferOrientation(gray, detected.corners))
        } finally {
            rgba.release()
            gray.release()
        }
    }

    private fun detectByContours(gray: Mat): BoardQuad? {
        val threshold = Mat()
        val hierarchy = Mat()
        val contours = ArrayList<MatOfPoint>()
        try {
            Imgproc.adaptiveThreshold(
                gray,
                threshold,
                255.0,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY,
                11,
                2.0
            )
            Imgproc.findContours(
                threshold,
                contours,
                hierarchy,
                Imgproc.RETR_LIST,
                Imgproc.CHAIN_APPROX_SIMPLE
            )

            return contours.asSequence().mapNotNull { contour ->
                val points = MatOfPoint2f(*contour.toArray())
                try {
                    val perimeter = Imgproc.arcLength(points, true)
                    val approximation = MatOfPoint2f()
                    try {
                        Imgproc.approxPolyDP(points, approximation, perimeter * 0.02, true)
                        val vertices = approximation.toArray()
                        if (vertices.size != 4) return@mapNotNull null

                        val ordered = orderCorners(vertices.toList())
                        val polygon = MatOfPoint(*vertices)
                        val rect = try {
                            Imgproc.boundingRect(polygon)
                        } finally {
                            polygon.release()
                        }
                        if (rect.height == 0) return@mapNotNull null
                        val width = (distance(ordered[0], ordered[1]) + distance(ordered[3], ordered[2])) / 2
                        val height = (distance(ordered[0], ordered[3]) + distance(ordered[1], ordered[2])) / 2
                        val ratio = width / height
                        if (ratio !in MIN_BOARD_ASPECT..MAX_BOARD_ASPECT) return@mapNotNull null

                        val area = abs(Imgproc.contourArea(contour))
                        BoardQuad(ordered, rect, BoardOrientation.WHITE_AT_BOTTOM) to area
                    } finally {
                        approximation.release()
                    }
                } finally {
                    points.release()
                }
            }.maxByOrNull { it.second }?.first
        } finally {
            contours.forEach(Mat::release)
            threshold.release()
            hierarchy.release()
        }
    }

    private fun detectByProjection(gray: Mat): BoardQuad? {
        if (gray.rows() < 72 || gray.cols() < 72) return null
        val pixels = ByteArray(gray.rows() * gray.cols())
        gray.get(0, 0, pixels)

        val horizontalEdges = DoubleArray(gray.cols())
        val verticalEdges = DoubleArray(gray.rows())
        for (y in 0 until gray.rows()) {
            val rowOffset = y * gray.cols()
            for (x in 1 until gray.cols()) {
                horizontalEdges[x] = horizontalEdges[x] + abs(
                    (pixels[rowOffset + x].toInt() and 0xff) -
                        (pixels[rowOffset + x - 1].toInt() and 0xff)
                )
            }
        }
        for (y in 1 until gray.rows()) {
            val rowOffset = y * gray.cols()
            val previousOffset = rowOffset - gray.cols()
            for (x in 0 until gray.cols()) {
                verticalEdges[y] = verticalEdges[y] + abs(
                    (pixels[rowOffset + x].toInt() and 0xff) -
                        (pixels[previousOffset + x].toInt() and 0xff)
                )
            }
        }

        val periodX = bestPeriod(horizontalEdges) ?: return null
        val periodY = bestPeriod(verticalEdges) ?: return null
        val startX = strongestGridStart(horizontalEdges, periodX) ?: return null
        val startY = strongestGridStart(verticalEdges, periodY) ?: return null
        val endX = startX + periodX * 8
        val endY = startY + periodY * 8
        if (endX >= gray.cols() || endY >= gray.rows()) return null

        val corners = listOf(
            Point(startX.toDouble(), startY.toDouble()),
            Point(endX.toDouble(), startY.toDouble()),
            Point(endX.toDouble(), endY.toDouble()),
            Point(startX.toDouble(), endY.toDouble())
        )
        val width = endX - startX
        val height = endY - startY
        val ratio = width.toDouble() / height
        if (ratio !in MIN_BOARD_ASPECT..MAX_BOARD_ASPECT) return null

        return BoardQuad(
            corners,
            Rect(startX, startY, width, height),
            BoardOrientation.WHITE_AT_BOTTOM
        )
    }

    private fun bestPeriod(projection: DoubleArray): Int? {
        val minPeriod = 6
        val maxPeriod = projection.size / 9
        if (maxPeriod < minPeriod) return null

        val mean = projection.average()
        var bestLag = 0
        var bestScore = Double.NEGATIVE_INFINITY
        for (lag in minPeriod..maxPeriod) {
            var covariance = 0.0
            var leftEnergy = 0.0
            var rightEnergy = 0.0
            for (index in 0 until projection.size - lag) {
                val left = projection[index] - mean
                val right = projection[index + lag] - mean
                covariance += left * right
                leftEnergy += left * left
                rightEnergy += right * right
            }
            val score = covariance / kotlin.math.sqrt(leftEnergy * rightEnergy + 1e-9)
            if (score > bestScore) {
                bestScore = score
                bestLag = lag
            }
        }
        return bestLag.takeIf { it > 0 && bestScore > 0.12 }
    }

    private fun strongestGridStart(projection: DoubleArray, period: Int): Int? {
        val lastStart = projection.size - period * 8 - 1
        if (lastStart < 0) return null
        var strongestStart = 0
        var strongestScore = Double.NEGATIVE_INFINITY
        for (start in 0..lastStart) {
            var score = 0.0
            for (line in 0..8) score += projection[start + line * period]
            if (score > strongestScore) {
                strongestScore = score
                strongestStart = start
            }
        }
        return strongestStart
    }

    private fun inferOrientation(gray: Mat, corners: List<Point>): BoardOrientation {
        val topRank = rankLuminance(gray, corners, rowFromTop = 0)
        val bottomRank = rankLuminance(gray, corners, rowFromTop = 7)
        if (abs(bottomRank - topRank) > 5.0) {
            return if (bottomRank > topRank) {
                BoardOrientation.WHITE_AT_BOTTOM
            } else {
                BoardOrientation.BLACK_AT_BOTTOM
            }
        }

        val topLeft = sample(gray, interpolate(corners, 0.5 / 8, 0.5 / 8))
        val topAdjacent = sample(gray, interpolate(corners, 1.5 / 8, 0.5 / 8))
        return if (topLeft >= topAdjacent) {
            BoardOrientation.WHITE_AT_BOTTOM
        } else {
            BoardOrientation.BLACK_AT_BOTTOM
        }
    }

    private fun rankLuminance(gray: Mat, corners: List<Point>, rowFromTop: Int): Double =
        (0 until 8).map { file ->
            sample(gray, interpolate(corners, (file + 0.5) / 8, (rowFromTop + 0.5) / 8))
        }.average()

    private fun sample(gray: Mat, point: Point): Double {
        val x = point.x.toInt().coerceIn(0, gray.cols() - 1)
        val y = point.y.toInt().coerceIn(0, gray.rows() - 1)
        return gray.get(y, x)[0]
    }

    private fun interpolate(corners: List<Point>, u: Double, v: Double): Point {
        val top = lerp(corners[0], corners[1], u)
        val bottom = lerp(corners[3], corners[2], u)
        return lerp(top, bottom, v)
    }

    private fun lerp(start: Point, end: Point, amount: Double) = Point(
        start.x + (end.x - start.x) * amount,
        start.y + (end.y - start.y) * amount
    )

    private fun distance(start: Point, end: Point): Double =
        hypot(end.x - start.x, end.y - start.y)

    internal fun orderCorners(points: List<Point>): List<Point> {
        require(points.size == 4) { "A board quadrilateral must have four corners" }
        val ordered = points.sortedBy { it.x + it.y }
        val topLeft = ordered[0]
        val bottomRight = ordered[3]
        val other = listOf(ordered[1], ordered[2])
        val topRight = other.maxBy { it.x - it.y }
        val bottomLeft = other.minBy { it.x - it.y }
        return listOf(topLeft, topRight, bottomRight, bottomLeft)
    }

    private companion object {
        const val MIN_BOARD_ASPECT = 0.8
        const val MAX_BOARD_ASPECT = 1.25
    }
}
