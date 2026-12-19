package com.nigei.chessanalyzer.classify

import com.github.bhlangonijr.chesslib.move.Move

fun interface BookLookup {
    fun containsPositionPrefix(fen: String, history: List<Move>): Boolean
}

object NoopBookLookup : BookLookup {
    override fun containsPositionPrefix(fen: String, history: List<Move>): Boolean = false
}
