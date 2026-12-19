package com.nigei.chessanalyzer.classify

import kotlin.math.exp

object Epl {
    fun winPercent(cp: Int): Double = 1.0 / (1.0 + exp(-0.00368208 * cp))

    fun epl(beforeCp: Int, afterCp: Int, moverIsWhite: Boolean): Double {
        val moverSign = if (moverIsWhite) 1 else -1
        return winPercent(beforeCp * moverSign) - winPercent(afterCp * moverSign)
    }
}
