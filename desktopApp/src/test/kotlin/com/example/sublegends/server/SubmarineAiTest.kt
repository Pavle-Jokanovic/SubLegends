package com.example.sublegends.server

import com.example.sublegends.game.Direction
import com.example.sublegends.game.GameJudge
import com.example.sublegends.game.GridPosition
import com.example.sublegends.game.PlayerId
import com.example.sublegends.game.SubmarineState
import com.example.sublegends.game.TurnAction
import kotlin.test.Test
import kotlin.test.assertEquals

class SubmarineAiTest {

    private val ai = SubmarineAi()

    @Test
    fun movesTowardTheOpponentWhenNotAlignedForAShot() {
        val turn = ai.chooseTurn(
            board(
                aiPosition = GridPosition(8, 8),
                opponentPosition = GridPosition(2, 7),
            )
        )

        assertEquals(TurnAction.MOVE, turn.action)
        assertEquals(Direction.NORTH, turn.direction)
        assertEquals(GridPosition(8, 8), turn.reportedPosition)
    }

    @Test
    fun firesMissileWhenOpponentIsInTheSameRowOrColumn() {
        val rowShot = ai.chooseTurn(
            board(
                aiPosition = GridPosition(4, 7),
                opponentPosition = GridPosition(4, 2),
            )
        )
        val columnShot = ai.chooseTurn(
            board(
                aiPosition = GridPosition(7, 4),
                opponentPosition = GridPosition(2, 4),
            )
        )

        assertEquals(TurnAction.MISSILE, rowShot.action)
        assertEquals(Direction.WEST, rowShot.direction)
        assertEquals(TurnAction.MISSILE, columnShot.action)
        assertEquals(Direction.NORTH, columnShot.direction)
    }

    private fun board(aiPosition: GridPosition, opponentPosition: GridPosition) =
        GameJudge().boardState().copy(
            turnNumber = 4,
            submarines = mapOf(
                PlayerId.PLAYER_1 to SubmarineState(PlayerId.PLAYER_1, opponentPosition, Direction.EAST),
                PlayerId.PLAYER_2 to SubmarineState(PlayerId.PLAYER_2, aiPosition, Direction.WEST),
            ),
        )
}
