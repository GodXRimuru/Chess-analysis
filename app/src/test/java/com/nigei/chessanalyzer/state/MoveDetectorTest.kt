package com.nigei.chessanalyzer.state

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MoveDetectorTest {
    private val detector = MoveDetector()

    @Test
    fun detectsNormalMoveAndCapture() {
        assertMove(
            STARTING_FEN,
            "E2",
            "E4"
        )
        assertMove(
            "4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1",
            "E4",
            "D5"
        )
    }

    @Test
    fun detectsBothCastlingSides() {
        val castlingPosition = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"
        assertMove(castlingPosition, "E1", "G1")
        assertMove(castlingPosition, "E1", "C1")
    }

    @Test
    fun detectsEnPassant() {
        assertMove(
            "4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1",
            "E5",
            "D6"
        )
    }

    @Test
    fun detectsEveryPromotionPiece() {
        val promotionPosition = "4k3/P7/8/8/8/8/8/4K3 w - - 0 1"
        listOf("QUEEN", "ROOK", "BISHOP", "KNIGHT").forEach { piece ->
            assertMove(promotionPosition, "A7", "A8", piece)
        }
    }

    @Test
    fun rejectsInvalidFen() {
        assertThrows(IllegalArgumentException::class.java) {
            detector.findMoves("not a FEN", STARTING_FEN)
        }
    }

    private fun assertMove(
        position: String,
        from: String,
        to: String,
        promotion: String? = null
    ) {
        val (nextFen, expected) = afterMove(position, from, to, promotion)
        val matches = detector.findMoves(position, nextFen)
        assertEquals(1, matches.size)
        assertMoveIdentity(expected, matches.single())
        assertMoveIdentity(expected, detector.findMove(position, nextFen)!!)
    }

    private fun afterMove(
        position: String,
        from: String,
        to: String,
        promotion: String? = null
    ): Pair<String, Move> {
        val board = Board()
        board.loadFromFen(position)
        val move = MoveGenerator.generateLegalMoves(board).single {
            it.from.toString() == from &&
                it.to.toString() == to &&
                (promotion == null || it.promotion.toString().contains(promotion, ignoreCase = true))
        }
        board.doMove(move)
        return board.fen to move
    }

    private fun assertMoveIdentity(expected: Move, actual: Move) {
        assertEquals(expected.from, actual.from)
        assertEquals(expected.to, actual.to)
        assertEquals(expected.promotion, actual.promotion)
    }

    private companion object {
        const val STARTING_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
    }
}
