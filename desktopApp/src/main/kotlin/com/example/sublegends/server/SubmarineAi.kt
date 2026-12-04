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

        val action: TurnAction
        val direction: Direction
        when {
            rowDistance == 0 -> {
                action = TurnAction.MISSILE
                direction = if (colDistance >= 0) Direction.EAST else Direction.WEST
            }

            colDistance == 0 -> {
                action = TurnAction.MISSILE
                direction = if (rowDistance >= 0) Direction.SOUTH else Direction.NORTH
            }

            abs(rowDistance) >= abs(colDistance) -> {
                action = TurnAction.MOVE
                direction = if (rowDistance > 0) Direction.SOUTH else Direction.NORTH
            }

            else -> {
                action = TurnAction.MOVE
                direction = if (colDistance > 0) Direction.EAST else Direction.WEST
            }
        }

        return TurnSubmission(
            playerId = playerId,
            turnNumber = board.turnNumber,
            reportedPosition = submarine.position,
            direction = direction,
            action = action,
        )
    }
}
