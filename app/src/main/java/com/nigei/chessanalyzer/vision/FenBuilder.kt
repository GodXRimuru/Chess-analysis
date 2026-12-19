package com.nigei.chessanalyzer.vision

import com.github.bhlangonijr.chesslib.Board

class FenBuilder {
    fun build(
        squarePieces: Array<String>,
        sideToMove: String,
        castling: String,
        enPassant: String
    ): String {
        require(squarePieces.size == 64) { "Exactly 64 square values are required" }
        require(sideToMove == "w" || sideToMove == "b") { "Side to move must be 'w' or 'b'" }

        val ranks = (7 downTo 0).map { rank ->
            val fenRank = StringBuilder()
            var emptyCount = 0
            for (file in 0 until 8) {
                val piece = squarePieces[rank * 8 + file]
                if (piece == EMPTY) {
                    emptyCount++
                } else {
                    if (emptyCount > 0) {
                        fenRank.append(emptyCount)
                        emptyCount = 0
                    }
                    fenRank.append(pieceToFen(piece))
                }
            }
            if (emptyCount > 0) fenRank.append(emptyCount)
            fenRank.toString()
        }

        val fen = "${ranks.joinToString("/")} $sideToMove $castling $enPassant 0 1"
        return validateFen(fen)
    }

    private fun pieceToFen(piece: String): Char {
        require(piece.length == 2 && piece[0] in "wb" && piece[1] in "KQRBNP") {
            "Square values must be 'empty' or a piece code from wK..bP"
        }
        return if (piece[0] == 'w') piece[1] else piece[1].lowercaseChar()
    }

    private companion object {
        const val EMPTY = "empty"
    }
}

internal fun validateFen(fen: String): String {
    val fields = fen.trim().split(Regex("\\s+"))
    require(fields.size == 6) { "FEN must contain six fields" }
    val ranks = fields[0].split("/")
    require(ranks.size == 8) { "FEN board must contain eight ranks" }
    var whiteKings = 0
    var blackKings = 0
    ranks.forEach { rank ->
        var files = 0
        rank.forEach { square ->
            when {
                square in '1'..'8' -> files += square.digitToInt()
                square in "KQRBNPkqrbnp" -> {
                    files++
                    if (square == 'K') whiteKings++
                    if (square == 'k') blackKings++
                }
                else -> throw IllegalArgumentException("Invalid FEN piece placement")
            }
        }
        require(files == 8) { "Each FEN rank must contain eight squares" }
    }
    require(whiteKings == 1 && blackKings == 1) { "FEN must contain one king per side" }
    require(fields[1] == "w" || fields[1] == "b") { "FEN side to move must be 'w' or 'b'" }
    require(
        fields[2] == "-" ||
            (fields[2].all { it in "KQkq" } && fields[2].toSet().size == fields[2].length)
    ) { "Invalid FEN castling rights" }
    require(
        fields[3] == "-" ||
            (fields[3].matches(Regex("[a-h][36]")) &&
                ((fields[1] == "w" && fields[3][1] == '6') ||
                    (fields[1] == "b" && fields[3][1] == '3')))
    ) { "Invalid FEN en-passant square" }
    require(fields[4].matches(Regex("[0-9]+"))) { "Invalid FEN halfmove clock" }
    require(fields[5].matches(Regex("[0-9]+")) && fields[5].toIntOrNull()?.let { it > 0 } == true) {
        "Invalid FEN fullmove number"
    }

    val normalizedInput = fields.joinToString(" ")
    val board = Board()
    try {
        board.loadFromFen(normalizedInput)
        return board.getFen()
    } catch (exception: RuntimeException) {
        throw IllegalArgumentException("Invalid FEN: $fen", exception)
    }
}
