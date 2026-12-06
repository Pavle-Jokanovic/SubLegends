package com.example.sublegends.server

import com.example.sublegends.game.Direction
import com.example.sublegends.game.JudgeBoardState
import com.example.sublegends.game.PlayerId
import com.example.sublegends.game.TurnAction
import com.example.sublegends.game.TurnSubmission
import kotlin.math.abs

class SubmarineAi(private val playerId: PlayerId = PlayerId.PLAYER_2) {

    fun chooseTurn(board: JudgeBoardState): TurnSubmission {
        val submarine = board.submarines.getValue(playerId)
        val target = board.submarines.getValue(playerId.opponent()).position
        val rowDistance = target.row - submarine.position.row
        val colDistance = target.col - submarine.position.col

        val direction = directionToward(rowDistance, colDistance)
        val alignedWithTarget = rowDistance == 0 || colDistance == 0
        val action = when {
            board.turnNumber % SONAR_INTERVAL_TURNS == 1 -> TurnAction.SONAR
            alignedWithTarget && playerId in board.missileReadyPlayers -> TurnAction.MISSILE
            else -> TurnAction.MOVE
        }

        return TurnSubmission(
            playerId = playerId,
            turnNumber = board.turnNumber,
            reportedPosition = submarine.position,
            direction = direction,
            action = action,
        )
    }

    private fun directionToward(rowDistance: Int, colDistance: Int): Direction = when {
        rowDistance == 0 -> if (colDistance >= 0) Direction.EAST else Direction.WEST
        colDistance == 0 -> if (rowDistance >= 0) Direction.SOUTH else Direction.NORTH
        abs(rowDistance) >= abs(colDistance) ->
            if (rowDistance > 0) Direction.SOUTH else Direction.NORTH
        else -> if (colDistance > 0) Direction.EAST else Direction.WEST
    }

    private companion object {
        const val SONAR_INTERVAL_TURNS = 3
    }
}
