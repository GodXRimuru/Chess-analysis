package com.nigei.chessanalyzer.classify

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.move.Move

data class PvLine(
    val moves: List<String>,
    val cp: Int
)

data class AnalysisResult(
    val bestMove: String,
    val bestCp: Int,
    val pvLines: List<PvLine>,
    val depth: Int,
    val previousMoveClassification: Classification? = null,
    val cpBeforePreviousMove: Int? = null
)

object MoveClassifier {
    fun classify(
        move: Move,
        beforeFen: String,
        afterFen: String,
        engine: AnalysisResult,
        history: List<Move>,
        bookLookup: BookLookup = NoopBookLookup
    ): Classification {
        val moverIsWhite = sideToMoveIsWhite(beforeFen)
        val moveUci = move.toUci()
        val afterCp = engine.pvLines
            .firstOrNull { it.moves.firstOrNull()?.equals(moveUci, ignoreCase = true) == true }
            ?.cp ?: engine.bestCp
        val moveEpl = Epl.epl(engine.bestCp, afterCp, moverIsWhite)
        val bestMove = engine.bestMove.equals(moveUci, ignoreCase = true)

        if (bestMove) return Classification.BEST
        if (bookLookup.containsPositionPrefix(beforeFen, history)) return Classification.BOOK
        if (BrilliantDetector.isBrilliant(move, beforeFen, afterFen, moveEpl, afterCp, moverIsWhite)) {
            return Classification.BRILLIANT
        }
        if (moveEpl <= EXCELLENT_EPL && isGreat(engine, afterCp, moverIsWhite)) {
            return Classification.GREAT
        }
        if (
            MissDetector.isMiss(
                history = history,
                previousMoveClassification = engine.previousMoveClassification,
                afterCp = afterCp,
                moverIsWhite = moverIsWhite,
                cpBeforePreviousMove = engine.cpBeforePreviousMove
            )
        ) {
            return Classification.MISS
        }
        if (
            !bestMove && moveEpl <= GOOD_EPL &&
            engine.pvLines.count { line ->
                absCpDifference(line.cp, engine.bestCp) <= PV_TIE_CP
            } >= 2
        ) {
            return Classification.TRICKY
        }

        return when {
            moveEpl <= EXCELLENT_EPL -> Classification.EXCELLENT
            moveEpl <= GOOD_EPL -> Classification.GOOD
            moveEpl <= INACCURACY_EPL -> Classification.INACCURACY
            moveEpl <= MISTAKE_EPL -> Classification.MISTAKE
            else -> Classification.BLUNDER
        }
    }

    private fun isGreat(engine: AnalysisResult, afterCp: Int, moverIsWhite: Boolean): Boolean {
        val moverSign = if (moverIsWhite) 1 else -1
        val secondBestCp = engine.pvLines
            .filterNot {
                it.moves.firstOrNull()?.equals(engine.bestMove, ignoreCase = true) == true
            }
            .maxOfOrNull { it.cp * moverSign }
        val onlyMove = secondBestCp != null &&
            engine.bestCp * moverSign - secondBestCp > ONLY_MOVE_CP
        val convertsEqualToAdvantage =
            kotlin.math.abs(engine.bestCp) <= EQUAL_POSITION_CP &&
                afterCp * moverSign >= ADVANTAGE_CP
        return onlyMove || convertsEqualToAdvantage
    }

    private fun sideToMoveIsWhite(fen: String): Boolean {
        val board = Board()
        board.loadFromFen(fen)
        return board.sideToMove.toString() == "WHITE"
    }

    private fun absCpDifference(first: Int, second: Int): Int =
        kotlin.math.abs(first.toLong() - second.toLong()).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    private fun Move.toUci(): String {
        val promotion = promotion.toString().lowercase().takeUnless { it == "none" }.orEmpty()
        return "${from.toString().lowercase()}${to.toString().lowercase()}$promotion"
    }

    private const val EXCELLENT_EPL = 0.02
    private const val GOOD_EPL = 0.05
    private const val INACCURACY_EPL = 0.10
    private const val MISTAKE_EPL = 0.20
    private const val PV_TIE_CP = 30
    private const val ONLY_MOVE_CP = 50
    private const val EQUAL_POSITION_CP = 20
    private const val ADVANTAGE_CP = 20
}
