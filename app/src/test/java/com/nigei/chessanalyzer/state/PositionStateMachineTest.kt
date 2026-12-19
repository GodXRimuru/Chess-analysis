package com.nigei.chessanalyzer.state

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PositionStateMachineTest {
    @Test
    fun commitsOnlyAfterTransitionWindowAndIgnoresIncomingFramesDuringIt() = runTest {
        val initialFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        val board = Board().apply { loadFromFen(initialFen) }
        val move = MoveGenerator.generateLegalMoves(board).single {
            it.from.toString() == "E2" && it.to.toString() == "E4"
        }
        board.doMove(move)
        val nextFen = board.fen
        val machine = PositionStateMachine(initialFen, backgroundScope)

        machine.submitFen(nextFen)
        assertTrue(machine.observeState().first() is PositionState.Transition)

        machine.submitFen("not a FEN")
        advanceTimeBy(249)
        runCurrent()
        assertTrue(machine.observeState().first() is PositionState.Transition)

        advanceTimeBy(1)
        runCurrent()
        val committed = machine.observeState().first() as PositionState.Stable
        assertEquals(nextFen, committed.fen)
        assertEquals(1, committed.committedMoves.size)
    }
}
