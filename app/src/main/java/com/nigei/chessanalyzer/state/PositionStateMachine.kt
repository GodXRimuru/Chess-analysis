package com.nigei.chessanalyzer.state

import com.github.bhlangonijr.chesslib.move.Move
import com.nigei.chessanalyzer.vision.validateFen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface PositionState {
    data class Stable(
        val fen: String,
        val committedMoves: List<Move> = emptyList()
    ) : PositionState

    data class Transition(
        val previousFen: String,
        val candidateFen: String
    ) : PositionState
}

class PositionStateMachine(
    initialFen: String,
    private val scope: CoroutineScope,
    private val moveDetector: MoveDetector = MoveDetector(),
    private val transitionDurationMillis: Long = DEFAULT_TRANSITION_DURATION_MILLIS
) {
    private val state = MutableStateFlow<PositionState>(PositionState.Stable(validateFen(initialFen)))
    private var transitionJob: Job? = null

    init {
        require(transitionDurationMillis >= 0) { "Transition duration must not be negative" }
    }

    fun observeState(): Flow<PositionState> = state.asStateFlow()

    fun submitFen(fen: String) {
        if (state.value !is PositionState.Stable) return
        val candidate = validateFen(fen)
        val stable = state.value as? PositionState.Stable ?: return
        if (candidate == stable.fen) return

        val moves = moveDetector.findMoves(stable.fen, candidate)
        if (moves.isEmpty()) return

        val transition = PositionState.Transition(stable.fen, candidate)
        state.value = transition
        transitionJob?.cancel()
        transitionJob = scope.launch {
            delay(transitionDurationMillis)
            if (state.value == transition) {
                state.value = PositionState.Stable(candidate, moves)
            }
        }
    }

    private companion object {
        const val DEFAULT_TRANSITION_DURATION_MILLIS = 250L
    }
}
