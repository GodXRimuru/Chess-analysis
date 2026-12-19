package com.nigei.chessanalyzer.state

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import com.nigei.chessanalyzer.vision.validateFen

class MoveDetector {
    fun findMoves(previousFen: String, nextFen: String): List<Move> {
        val previous = validateFen(previousFen)
        val next = validateFen(nextFen)
        if (previous == next) return emptyList()

        val position = Board()
        position.loadFromFen(previous)
        return MoveGenerator.generateLegalMoves(position).filter { move ->
            val result = Board()
            result.loadFromFen(previous)
            result.doMove(move)
            result.fen == next
        }
    }

    fun findMove(previousFen: String, nextFen: String): Move? =
        findMoves(previousFen, nextFen).singleOrNull()
}
