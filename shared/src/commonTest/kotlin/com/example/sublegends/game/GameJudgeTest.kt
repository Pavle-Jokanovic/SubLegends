package com.example.sublegends.game

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameJudgeTest {

    @Test
    fun requiresBothPlayersConnectedAndLockedInBeforeAdvancingTurn() {
        val judge = GameJudge()
        assertEquals(GamePhase.WAITING_FOR_PLAYERS, judge.boardState().phase)

        judge.setPlayerConnected(PlayerId.PLAYER_1, true)
        assertEquals(GamePhase.WAITING_FOR_PLAYERS, judge.boardState().phase)

        judge.setPlayerConnected(PlayerId.PLAYER_2, true)
        assertEquals(GamePhase.IN_PROGRESS, judge.boardState().phase)

        val p1Result = judge.submitTurn(
            TurnSubmission(
                playerId = PlayerId.PLAYER_1,
                turnNumber = 1,
                reportedPosition = GridPosition(0, 0),
                direction = Direction.EAST,
                action = TurnAction.MOVE,
            )
        )
        assertIs<GameJudge.SubmissionResult.AcceptedWaitingForOpponent>(p1Result)
        assertEquals(1, judge.boardState().turnNumber)
        assertTrue(judge.playerSnapshot(PlayerId.PLAYER_1).lockedIn)
        assertTrue(judge.playerSnapshot(PlayerId.PLAYER_2).opponentLockedIn)

        val p2Result = judge.submitTurn(
            TurnSubmission(
                playerId = PlayerId.PLAYER_2,
                turnNumber = 1,
                reportedPosition = GridPosition(8, 8),
                direction = Direction.WEST,
                action = TurnAction.MOVE,
            )
        )
        assertIs<GameJudge.SubmissionResult.TurnResolved>(p2Result)
        assertEquals(2, judge.boardState().turnNumber)
        assertEquals(GridPosition(0, 1), judge.playerSnapshot(PlayerId.PLAYER_1).position)
        assertEquals(GridPosition(8, 7), judge.playerSnapshot(PlayerId.PLAYER_2).position)
        assertTrue(judge.boardState().visibleTiles.isEmpty())
    }

    @Test
    fun cannotMovePastGridBoundaryWalls() {
        val judge = GameJudge()
        judge.setPlayerConnected(PlayerId.PLAYER_1, true)
        judge.setPlayerConnected(PlayerId.PLAYER_2, true)

        judge.submitTurn(
            TurnSubmission(
                playerId = PlayerId.PLAYER_1,
                turnNumber = 1,
                reportedPosition = GridPosition(0, 0),
                direction = Direction.NORTH,
                action = TurnAction.MOVE,
            )
        )
        judge.submitTurn(
            TurnSubmission(
                playerId = PlayerId.PLAYER_2,
                turnNumber = 1,
                reportedPosition = GridPosition(8, 8),
                direction = Direction.SOUTH,
                action = TurnAction.MOVE,
            )
        )

        assertEquals(GridPosition(0, 0), judge.playerSnapshot(PlayerId.PLAYER_1).position)
        assertEquals(GridPosition(8, 8), judge.playerSnapshot(PlayerId.PLAYER_2).position)
    }

    @Test
    fun sonarRevealsSurroundingTilesAndFirerPosition() {
        val judge = GameJudge()
        judge.setPlayerConnected(PlayerId.PLAYER_1, true)
        judge.setPlayerConnected(PlayerId.PLAYER_2, true)

        judge.submitTurn(
            TurnSubmission(PlayerId.PLAYER_1, 1, GridPosition(0, 0), Direction.EAST, TurnAction.SONAR)
        )
        val result = judge.submitTurn(
            TurnSubmission(PlayerId.PLAYER_2, 1, GridPosition(8, 8), Direction.WEST, TurnAction.MOVE)
        )
        val resolved = assertIs<GameJudge.SubmissionResult.TurnResolved>(result).resolution

        val expectedCornerSonar = setOf(
            GridPosition(0, 0),
            GridPosition(0, 1),
            GridPosition(1, 0),
            GridPosition(1, 1),
        )
        assertEquals(expectedCornerSonar, resolved.visibleTiles.keys)
        assertEquals(listOf(PlayerId.PLAYER_1), judge.boardState().visibleSubmarines().map { it.playerId })
        assertNull(judge.playerSnapshot(PlayerId.PLAYER_1).sonarDetectedOpponent)
    }

    @Test
    fun missileTravelsEntireRemainingRowAndWinsOnDirectHit() {
        val judge = GameJudge(gridSize = 5)
        judge.setPlayerConnected(PlayerId.PLAYER_1, true)
        judge.setPlayerConnected(PlayerId.PLAYER_2, true)

        // Move P2 up to row 0 over 4 turns while P1 waits at (0, 0) using sonar/moves.
        // Simpler: P1 moves South from (0,0) -> (1,0) -> (2,0) -> (3,0) -> (4,0), then fires East along row 4!
        val moves = listOf(
            GridPosition(0, 0) to GridPosition(4, 4),
            GridPosition(1, 0) to GridPosition(4, 3),
            GridPosition(2, 0) to GridPosition(4, 2),
            GridPosition(3, 0) to GridPosition(4, 2),
        )
        // Turn 1: P1 South -> (1,0), P2 West -> (4,3)
        judge.submitTurn(TurnSubmission(PlayerId.PLAYER_1, 1, moves[0].first, Direction.SOUTH, TurnAction.MOVE))
        judge.submitTurn(TurnSubmission(PlayerId.PLAYER_2, 1, moves[0].second, Direction.WEST, TurnAction.MOVE))
        // Turn 2: P1 South -> (2,0), P2 West -> (4,2)
        judge.submitTurn(TurnSubmission(PlayerId.PLAYER_1, 2, moves[1].first, Direction.SOUTH, TurnAction.MOVE))
        judge.submitTurn(TurnSubmission(PlayerId.PLAYER_2, 2, moves[1].second, Direction.WEST, TurnAction.MOVE))
        // Turn 3: P1 South -> (3,0), P2 Sonar at (4,2)
        judge.submitTurn(TurnSubmission(PlayerId.PLAYER_1, 3, moves[2].first, Direction.SOUTH, TurnAction.MOVE))
        judge.submitTurn(TurnSubmission(PlayerId.PLAYER_2, 3, moves[2].second, Direction.WEST, TurnAction.SONAR))
        // Turn 4: P1 South -> (4,0), P2 Sonar at (4,2) (P1 enters P2's sonar 3x3? No, (4,0) is outside (4,2)'s 3x3)
        judge.submitTurn(TurnSubmission(PlayerId.PLAYER_1, 4, moves[3].first, Direction.SOUTH, TurnAction.MOVE))
        judge.submitTurn(TurnSubmission(PlayerId.PLAYER_2, 4, moves[3].second, Direction.NORTH, TurnAction.SONAR))

        // Turn 5: P1 at (4,0) fires Missile EAST across entire row 4, hitting P2 at (4,2)!
        judge.submitTurn(TurnSubmission(PlayerId.PLAYER_1, 5, GridPosition(4, 0), Direction.EAST, TurnAction.MISSILE))
        val finalResult = judge.submitTurn(
            TurnSubmission(PlayerId.PLAYER_2, 5, GridPosition(4, 2), Direction.NORTH, TurnAction.SONAR)
        )

        val resolution = assertIs<GameJudge.SubmissionResult.TurnResolved>(finalResult).resolution
        assertEquals(GameWinner.PLAYER_1, resolution.winner)
        assertEquals(GamePhase.GAME_OVER, judge.boardState().phase)
        assertTrue(GridPosition(4, 0) in resolution.visibleTiles)
        assertTrue(GridPosition(4, 4) in resolution.visibleTiles)
    }

    @Test
    fun simultaneousMissileHitsResultInDraw() {
        val judge = GameJudge(gridSize = 3)
        judge.setPlayerConnected(PlayerId.PLAYER_1, true)
        judge.setPlayerConnected(PlayerId.PLAYER_2, true)

        // Move both onto row 1: P1 (0,0)->(1,0), P2 (2,2)->(1,2)
        judge.submitTurn(TurnSubmission(PlayerId.PLAYER_1, 1, GridPosition(0, 0), Direction.SOUTH, TurnAction.MOVE))
        judge.submitTurn(TurnSubmission(PlayerId.PLAYER_2, 1, GridPosition(2, 2), Direction.NORTH, TurnAction.MOVE))

        judge.submitTurn(TurnSubmission(PlayerId.PLAYER_1, 2, GridPosition(1, 0), Direction.EAST, TurnAction.MISSILE))
        val result = judge.submitTurn(
            TurnSubmission(PlayerId.PLAYER_2, 2, GridPosition(1, 2), Direction.WEST, TurnAction.MISSILE)
        )
        val resolution = assertIs<GameJudge.SubmissionResult.TurnResolved>(result).resolution
        assertEquals(GameWinner.DRAW, resolution.winner)
    }

    @Test
    fun rejectsStaleTurnOrWrongPosition() {
        val judge = GameJudge()
        judge.setPlayerConnected(PlayerId.PLAYER_1, true)
        judge.setPlayerConnected(PlayerId.PLAYER_2, true)

        val wrongTurn = judge.submitTurn(
            TurnSubmission(PlayerId.PLAYER_1, 2, GridPosition(0, 0), Direction.EAST, TurnAction.MOVE)
        )
        assertIs<GameJudge.SubmissionResult.Rejected>(wrongTurn)

        val wrongPos = judge.submitTurn(
            TurnSubmission(PlayerId.PLAYER_1, 1, GridPosition(4, 4), Direction.EAST, TurnAction.MOVE)
        )
        assertIs<GameJudge.SubmissionResult.Rejected>(wrongPos)
    }

    @Test
    fun playerTileViewDetectsBoundaryWallsCorrectly() {
        val cornerView = buildPlayerTileView(GridPosition(0, 0), Direction.NORTH)
        assertTrue(cornerView.hasWall(Direction.NORTH))
        assertTrue(cornerView.hasWall(Direction.WEST))
        assertFalse(cornerView.hasWall(Direction.EAST))
        assertFalse(cornerView.hasWall(Direction.SOUTH))
        assertFalse(cornerView.canMoveInFacingDirection)

        val centerView = buildPlayerTileView(GridPosition(4, 4), Direction.NORTH)
        assertTrue(Direction.entries.none { centerView.hasWall(it) })
        assertTrue(centerView.canMoveInFacingDirection)
    }
}
