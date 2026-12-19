package com.nigei.chessanalyzer.classify

import com.github.bhlangonijr.chesslib.move.Move

object MissDetector {
    fun isMiss(
        history: List<Move>,
        previousMoveClassification: Classification?,
        afterCp: Int,
        moverIsWhite: Boolean,
        cpBeforePreviousMove: Int?
    ): Boolean {
        if (history.isEmpty() ||
            previousMoveClassification !in setOf(Classification.MISTAKE, Classification.BLUNDER)
        ) {
            return false
        }

        val moverSign = if (moverIsWhite) 1 else -1
        val afterMoverCp = afterCp * moverSign
        val previousMoverCp = cpBeforePreviousMove?.times(moverSign)
        return afterMoverCp < 0 || (previousMoverCp != null && afterMoverCp < previousMoverCp)
    }
}
