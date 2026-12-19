package com.nigei.chessanalyzer.classify

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator

object BrilliantDetector {
    fun isBrilliant(
        move: Move,
        beforeFen: String,
        afterFen: String,
        epl: Double,
        afterCp: Int,
        moverIsWhite: Boolean
    ): Boolean {
        val afterMoverCp = afterCp * (if (moverIsWhite) 1 else -1)
        if (epl > EXCELLENT_EPL || afterMoverCp < 0) return false
        return staticMaterialDelta(move, beforeFen, afterFen, moverIsWhite) <= -PAWN_VALUE
    }

    private fun staticMaterialDelta(
        move: Move,
        beforeFen: String,
        afterFen: String,
        moverIsWhite: Boolean
    ): Int {
        val beforeBalance = materialBalance(beforeFen, moverIsWhite)
        val afterBalance = materialBalance(afterFen, moverIsWhite)
        val immediateDelta = afterBalance - beforeBalance

        val afterBoard = Board()
        afterBoard.loadFromFen(afterFen)
        val opponentCaptures = MoveGenerator.generateLegalMoves(afterBoard)
            .filter { it.to == move.to && afterBoard.getPiece(it.to).toString() != "NONE" }
        if (opponentCaptures.isEmpty()) return immediateDelta

        return opponentCaptures.minOf { capture ->
            val responseBoard = Board()
            responseBoard.loadFromFen(afterFen)
            responseBoard.doMove(capture)
            val afterCapture = materialBalance(responseBoard.fen, moverIsWhite)

            val recaptures = MoveGenerator.generateLegalMoves(responseBoard)
                .filter { it.to == move.to && responseBoard.getPiece(it.to).toString() != "NONE" }
            val bestRecapture = recaptures.maxOfOrNull { recapture ->
                val recaptureBoard = Board()
                recaptureBoard.loadFromFen(responseBoard.fen)
                recaptureBoard.doMove(recapture)
                materialBalance(recaptureBoard.fen, moverIsWhite) - beforeBalance
            }
            bestRecapture ?: afterCapture - beforeBalance
        }
    }

    private fun materialBalance(fen: String, moverIsWhite: Boolean): Int {
        var white = 0
        var black = 0
        fen.substringBefore(' ').forEach { piece ->
            val value = when (piece.lowercaseChar()) {
                'p' -> PAWN_VALUE
                'n', 'b' -> 300
                'r' -> 500
                'q' -> 900
                else -> 0
            }
            if (piece.isUpperCase()) white += value else if (piece.isLowerCase()) black += value
        }
        return if (moverIsWhite) white - black else black - white
    }

    private const val PAWN_VALUE = 100
    private const val EXCELLENT_EPL = 0.02
}
