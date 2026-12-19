package com.nigei.chessanalyzer.classify

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveClassifierTest {
    @Test
    fun classifiesAtLeastThreeValidatedFixturesForEveryCategory() {
        val fixtures = Classification.values().flatMap { category ->
            (0 until 4).map { index -> fixture(category, index) }
        }

        assertTrue("Expected at least 40 fixtures", fixtures.size >= 40)
        assertEquals(fixtures.size, fixtures.map { it.beforeFen }.toSet().size)
        fixtures.forEach { fixture ->
            val before = Board()
            before.loadFromFen(fixture.beforeFen)
            val parsedMove = MoveGenerator.generateLegalMoves(before)
                .single { it.toUci() == fixture.moveUci }
            val after = Board()
            after.loadFromFen(fixture.afterFen)
            val replay = Board()
            replay.loadFromFen(fixture.beforeFen)
            replay.doMove(parsedMove)
            assertEquals(fixture.afterFen, replay.fen)

            assertEquals(
                fixture.expected,
                MoveClassifier.classify(
                    parsedMove,
                    fixture.beforeFen,
                    fixture.afterFen,
                    fixture.engine,
                    fixture.history,
                    fixture.bookLookup
                )
            )
        }
        Classification.values().forEach { category ->
            assertEquals(4, fixtures.count { it.expected == category })
        }
    }

    @Test
    fun eplUsesWhitePerspectiveAndTheSpecifiedZeroToOneWinProbability() {
        assertEquals(0.5, Epl.winPercent(0), 0.0)
        assertTrue(Epl.winPercent(300) in 0.74..0.76)
        assertTrue(Epl.epl(0, 100, moverIsWhite = true) < 0.0)
        assertTrue(Epl.epl(0, 100, moverIsWhite = false) > 0.0)
        assertEquals(0.06, Epl.epl(0, -65, moverIsWhite = true), 0.001)
    }

    @Test
    fun brilliantDetectorRecognizesAQuietPromotionSacrifice() {
        val fixture = fixture(Classification.BRILLIANT, 0)
        val move = findMove(fixture.beforeFen, fixture.moveUci)
        assertTrue(
            BrilliantDetector.isBrilliant(
                move,
                fixture.beforeFen,
                fixture.afterFen,
                0.0,
                0,
                moverIsWhite = true
            )
        )
    }

    @Test
    fun mateInOneIsClassifiedBest() {
        val fixture = fixture(Classification.BEST, 0)
        val after = Board()
        after.loadFromFen(fixture.afterFen)
        assertTrue(MoveGenerator.generateLegalMoves(after).isEmpty())
        assertEquals(
            Classification.BEST,
            MoveClassifier.classify(
                findMove(fixture.beforeFen, fixture.moveUci),
                fixture.beforeFen,
                fixture.afterFen,
                fixture.engine,
                fixture.history
            )
        )
    }

    @Test
    fun stalemateAvoidanceKeepsLegalRepliesAvailable() {
        val beforeFen = "k7/8/2K5/1Q6/8/8/8/8 w - - 0 1"
        val avoidingMove = findMove(beforeFen, "b5c5")
        val afterAvoiding = Board().apply { loadFromFen(beforeFen); doMove(avoidingMove) }
        assertTrue(MoveGenerator.generateLegalMoves(afterAvoiding).isNotEmpty())

        val drawingMove = findMove(beforeFen, "b5b6")
        val afterStalemate = Board().apply { loadFromFen(beforeFen); doMove(drawingMove) }
        assertTrue(MoveGenerator.generateLegalMoves(afterStalemate).isEmpty())
    }

    @Test
    fun tacticalMissLeavesAQueenAvailableToCapture() {
        val fixture = fixture(Classification.MISS, 0)
        assertTrue(MoveGenerator.generateLegalMoves(Board().apply {
            loadFromFen(fixture.beforeFen)
        }).any { it.toUci() == "d3e4" })
        assertEquals(
            Classification.MISS,
            MoveClassifier.classify(
                findMove(fixture.beforeFen, fixture.moveUci),
                fixture.beforeFen,
                fixture.afterFen,
                fixture.engine,
                fixture.history
            )
        )
    }

    @Test
    fun missDetectorRequiresAPreviousMistakeAndAnUnrestoredAdvantage() {
        val history = listOf(Move(Square.E2, Square.E4))
        assertTrue(
            MissDetector.isMiss(
                history,
                Classification.MISTAKE,
                afterCp = -10,
                moverIsWhite = true,
                cpBeforePreviousMove = 100
            )
        )
        assertFalse(
            MissDetector.isMiss(
                history,
                Classification.GOOD,
                afterCp = -10,
                moverIsWhite = true,
                cpBeforePreviousMove = 100
            )
        )
    }

    @Test
    fun noopBookLookupNeverFindsAnOpeningPosition() {
        assertFalse(NoopBookLookup.containsPositionPrefix(START_FEN, emptyList()))
    }

    @Test
    fun classificationGlyphsAreUniqueAndDescriptionsArePresent() {
        assertEquals(11, Classification.values().size)
        assertEquals(11, Classification.values().map { it.glyph }.toSet().size)
        assertTrue(Classification.values().all { it.description.isNotBlank() })
    }

    private fun fixture(category: Classification, index: Int): Fixture {
        val (baseFen, requestedMove) = when {
            category == Classification.BRILLIANT ->
                "8/1k6/P7/8/8/8/8/4K3 w - - 0 1" to "a7a8q"
            category == Classification.BEST && index == 0 ->
                "7k/8/5KQ1/8/8/8/8/8 w - - 0 1" to "g6g7"
            category == Classification.GREAT && index == 0 ->
                "k7/8/2K5/1Q6/8/8/8/8 w - - 0 1" to "b5c5"
            category == Classification.MISS && index == 0 ->
                "4k3/8/8/8/4q3/3P4/8/4K3 w - - 0 1" to "e1f1"
            else -> genericPosition(category.ordinal * 4 + index)
        }
        val beforeFen = baseFen.withFullmove(category.ordinal * 4 + index + 1)
        val move = findMove(beforeFen, requestedMove)
        val moveUci = move.toUci()
        val afterBoard = Board()
        afterBoard.loadFromFen(beforeFen)
        afterBoard.doMove(move)
        val afterFen = afterBoard.fen
        val alternatives = MoveGenerator.generateLegalMoves(Board().apply { loadFromFen(beforeFen) })
            .filter { it.toUci() != moveUci }
        val bestMove = alternatives.first().toUci()
        val history = if (category == Classification.MISS) {
            listOf(Move(Square.D4, Square.E4))
        } else {
            emptyList()
        }

        val beforeCp: Int
        val playedCp: Int
        var lines = emptyList<PvLine>()
        var previousClass: Classification? = null
        var cpBeforePrevious: Int? = null
        var bookLookup: BookLookup = NoopBookLookup

        when (category) {
            Classification.BRILLIANT -> {
                beforeCp = 0
                playedCp = 0
                lines = listOf(PvLine(listOf(moveUci), playedCp))
            }
            Classification.GREAT -> {
                beforeCp = 0
                playedCp = 20
                lines = listOf(PvLine(listOf(bestMove), 0), PvLine(listOf(moveUci), playedCp))
            }
            Classification.BEST -> {
                beforeCp = 0
                playedCp = 0
                lines = listOf(PvLine(listOf(moveUci), playedCp))
            }
            Classification.BOOK -> {
                beforeCp = 0
                playedCp = 300
                lines = listOf(PvLine(listOf(moveUci), playedCp))
                bookLookup = BookLookup { _, _ -> true }
            }
            Classification.TRICKY -> {
                beforeCp = 0
                playedCp = -20
                lines = listOf(
                    PvLine(listOf(bestMove), 0),
                    PvLine(listOf(moveUci), playedCp),
                    PvLine(listOf(alternatives[1].toUci()), -5)
                )
            }
            Classification.MISS -> {
                beforeCp = 0
                playedCp = -300
                previousClass = Classification.BLUNDER
                cpBeforePrevious = 100
                lines = listOf(PvLine(listOf(moveUci), playedCp))
            }
            Classification.EXCELLENT -> {
                beforeCp = 0
                playedCp = 0
                lines = listOf(PvLine(listOf(moveUci), playedCp))
            }
            Classification.GOOD -> {
                beforeCp = 0
                playedCp = -30
                lines = listOf(PvLine(listOf(moveUci), playedCp))
            }
            Classification.INACCURACY -> {
                beforeCp = 0
                playedCp = -65
                lines = listOf(PvLine(listOf(moveUci), playedCp))
            }
            Classification.MISTAKE -> {
                beforeCp = 0
                playedCp = -150
                lines = listOf(PvLine(listOf(moveUci), playedCp))
            }
            Classification.BLUNDER -> {
                beforeCp = 0
                playedCp = -300
                lines = listOf(PvLine(listOf(moveUci), playedCp))
            }
        }

        val engine = AnalysisResult(
            bestMove = if (category == Classification.BEST) moveUci else bestMove,
            bestCp = beforeCp,
            pvLines = lines,
            depth = 16 + index,
            previousMoveClassification = previousClass,
            cpBeforePreviousMove = cpBeforePrevious
        )
        return Fixture(
            beforeFen = beforeFen,
            afterFen = afterFen,
            moveUci = moveUci,
            engine = engine,
            expected = category,
            history = history,
            bookLookup = bookLookup
        )
    }

    private fun findMove(fen: String, uci: String): Move {
        val board = Board()
        board.loadFromFen(fen)
        return MoveGenerator.generateLegalMoves(board).single { it.toUci() == uci }
    }

    private fun String.withFullmove(number: Int): String =
        replace(Regex("""(\d+) 1$"""), "$1 $number")

    private fun genericPosition(index: Int): Pair<String, String> {
        val pawnFile = index % 8
        val whiteKingFile = index / 8 % 8
        val blackKingFile = index / 64 % 8
        val files = "abcdefgh"
        val placement = listOf(
            rankWithPiece(blackKingFile, 'k'),
            "8",
            "8",
            "8",
            "8",
            "8",
            rankWithPiece(pawnFile, 'P'),
            rankWithPiece(whiteKingFile, 'K')
        ).joinToString("/")
        val pawnSquare = files[pawnFile]
        return "$placement w - - 0 1" to "${pawnSquare}2${pawnSquare}3"
    }

    private fun rankWithPiece(file: Int, piece: Char): String = buildString {
        if (file > 0) append(file)
        append(piece)
        if (file < 7) append(7 - file)
    }

    private fun Move.toUci(): String {
        val promotion = promotion.toString().lowercase().takeUnless { it == "none" }.orEmpty()
        return "${from.toString().lowercase()}${to.toString().lowercase()}$promotion"
    }

    private data class Fixture(
        val beforeFen: String,
        val afterFen: String,
        val moveUci: String,
        val engine: AnalysisResult,
        val expected: Classification,
        val history: List<Move>,
        val bookLookup: BookLookup
    )

    private companion object {
        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
    }
}
