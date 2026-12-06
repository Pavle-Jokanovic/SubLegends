package com.example.sublegends.game

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.random.Random

class GameJudgeTest {

    @Test
    fun requiresBothPlayersConnectedAndLockedInBeforeAdvancingTurn() {
        val judge = GameJudge(random = Random(11))
        assertEquals(GamePhase.WAITING_FOR_PLAYERS, judge.boardState().phase)
        val p1Start = judge.playerSnapshot(PlayerId.PLAYER_1).position
        val p2Start = judge.playerSnapshot(PlayerId.PLAYER_2).position
        val p1Direction = openDirection(p1Start, judge.gridSize)
        val p2Direction = openDirection(p2Start, judge.gridSize)

        judge.setPlayerConnected(PlayerId.PLAYER_1, true)
        assertEquals(GamePhase.WAITING_FOR_PLAYERS, judge.boardState().phase)

        judge.setPlayerConnected(PlayerId.PLAYER_2, true)
        assertEquals(GamePhase.IN_PROGRESS, judge.boardState().phase)

        val p1Result = judge.submitTurn(
            TurnSubmission(
                playerId = PlayerId.PLAYER_1,
                turnNumber = 1,
                reportedPosition = p1Start,
                direction = p1Direction,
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
                reportedPosition = p2Start,
                direction = p2Direction,
                action = TurnAction.MOVE,
            )
        )
        assertIs<GameJudge.SubmissionResult.TurnResolved>(p2Result)
        assertEquals(2, judge.boardState().turnNumber)
        assertEquals(p1Start.step(p1Direction), judge.playerSnapshot(PlayerId.PLAYER_1).position)
        assertEquals(p2Start.step(p2Direction), judge.playerSnapshot(PlayerId.PLAYER_2).position)
        assertTrue(judge.boardState().visibleTiles.isEmpty())
    }

    @Test
    fun cannotMovePastGridBoundaryWalls() {
        val judge = GameJudge(random = Random(12))
        connect(judge)

        while (judge.playerSnapshot(PlayerId.PLAYER_1).position.row > 0) {
            runTurn(judge, Direction.NORTH, TurnAction.MOVE, TurnAction.SONAR)
        }
        while (judge.playerSnapshot(PlayerId.PLAYER_1).position.col > 0) {
            runTurn(judge, Direction.WEST, TurnAction.MOVE, TurnAction.SONAR)
        }

        val p1AtCorner = judge.playerSnapshot(PlayerId.PLAYER_1).position
        runTurn(judge, Direction.NORTH, TurnAction.MOVE, TurnAction.SONAR)
        assertEquals(p1AtCorner, judge.playerSnapshot(PlayerId.PLAYER_1).position)
    }

    @Test
    fun sonarRevealsSurroundingTilesAndFirerPosition() {
        val judge = GameJudge(random = Random(13))
        connect(judge)
        val p1Position = judge.playerSnapshot(PlayerId.PLAYER_1).position
        val p2Position = judge.playerSnapshot(PlayerId.PLAYER_2).position

        val resolved = runTurn(judge, Direction.EAST, TurnAction.SONAR, TurnAction.SONAR)

        val expectedTiles = buildSet {
            for (row in (p1Position.row - 1)..(p1Position.row + 1)) {
                for (col in (p1Position.col - 1)..(p1Position.col + 1)) {
                    val position = GridPosition(row, col)
                    if (position.isWithinGrid(judge.gridSize)) add(position)
                }
            }
        }
        val p1Pulse = resolved.sonarPulses.single { it.user == PlayerId.PLAYER_1 }
        assertEquals(expectedTiles, p1Pulse.revealedTiles)
        assertEquals(p2Position.takeIf { it in expectedTiles }, p1Pulse.detectedOpponentAt)
        assertTrue(TileRevealSource.FIRER_POSITION in resolved.visibleTiles.getValue(p1Position))
        assertTrue(p1Position in judge.boardState().visibleSubmarines().map { it.position })
    }

    @Test
    fun missileTravelsEntireRemainingRowAndWinsOnDirectHit() {
        val judge = GameJudge(gridSize = 5, random = Random(14))
        connect(judge)
        val targetRow = judge.playerSnapshot(PlayerId.PLAYER_2).position.row
        while (judge.playerSnapshot(PlayerId.PLAYER_1).position.row != targetRow) {
            val currentRow = judge.playerSnapshot(PlayerId.PLAYER_1).position.row
            val direction = if (currentRow < targetRow) Direction.SOUTH else Direction.NORTH
            runTurn(judge, direction, TurnAction.MOVE, TurnAction.SONAR)
        }
        val p1Position = judge.playerSnapshot(PlayerId.PLAYER_1).position
        val p2Position = judge.playerSnapshot(PlayerId.PLAYER_2).position
        val shotDirection = if (p2Position.col > p1Position.col) Direction.EAST else Direction.WEST
        val resolution = runTurn(judge, shotDirection, TurnAction.MISSILE, TurnAction.SONAR)

        assertEquals(GameWinner.PLAYER_1, resolution.winner)
        assertEquals(GamePhase.GAME_OVER, judge.boardState().phase)
        assertTrue(p1Position in resolution.visibleTiles)
        assertTrue(p2Position in resolution.visibleTiles)
    }

    @Test
    fun simultaneousMissileHitsResultInDraw() {
        val judge = GameJudge(gridSize = 3, random = Random(15))
        connect(judge)
        val targetRow = judge.playerSnapshot(PlayerId.PLAYER_1).position.row
        while (judge.playerSnapshot(PlayerId.PLAYER_2).position.row != targetRow) {
            val currentRow = judge.playerSnapshot(PlayerId.PLAYER_2).position.row
            val direction = if (currentRow < targetRow) Direction.SOUTH else Direction.NORTH
            runTurn(judge, Direction.NORTH, TurnAction.SONAR, TurnAction.MOVE, direction)
        }
        val p1Position = judge.playerSnapshot(PlayerId.PLAYER_1).position
        val p2Position = judge.playerSnapshot(PlayerId.PLAYER_2).position
        val p1Direction = if (p2Position.col >= p1Position.col) Direction.EAST else Direction.WEST
        val p2Direction = if (p1Position.col >= p2Position.col) Direction.EAST else Direction.WEST
        val resolution = runTurn(
            judge,
            p1Direction,
            TurnAction.MISSILE,
            TurnAction.MISSILE,
            p2Direction,
        )
        assertEquals(GameWinner.DRAW, resolution.winner)
    }

    @Test
    fun rejectsStaleTurnOrWrongPosition() {
        val judge = GameJudge(random = Random(16))
        connect(judge)
        val p1Position = judge.playerSnapshot(PlayerId.PLAYER_1).position

        val wrongTurn = judge.submitTurn(
            TurnSubmission(PlayerId.PLAYER_1, 2, p1Position, Direction.EAST, TurnAction.MOVE)
        )
        assertIs<GameJudge.SubmissionResult.Rejected>(wrongTurn)

        val wrongPos = judge.submitTurn(
            TurnSubmission(PlayerId.PLAYER_1, 1, GridPosition(-1, -1), Direction.EAST, TurnAction.MOVE)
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

    @Test
    fun submarinesStartInRandomDistinctCellsAndResetToNewLocations() {
        val judge = GameJudge(random = Random(17))
        val initialPositions = PlayerId.entries.map { judge.playerSnapshot(it).position }

        assertEquals(2, initialPositions.distinct().size)
        assertTrue(initialPositions.all { it.isWithinGrid(judge.gridSize) })

        judge.resetMatch()
        val resetPositions = PlayerId.entries.map { judge.playerSnapshot(it).position }

        assertEquals(2, resetPositions.distinct().size)
        assertTrue(resetPositions.all { it.isWithinGrid(judge.gridSize) })
        assertTrue(initialPositions != resetPositions)
    }

    @Test
    fun missileRequiresOneCompleteTurnCooldown() {
        val judge = GameJudge(random = Random(18))
        connect(judge)
        val p1Start = judge.playerSnapshot(PlayerId.PLAYER_1).position
        val p2Start = judge.playerSnapshot(PlayerId.PLAYER_2).position
        val firstShotDirection = directionAwayFrom(p1Start, p2Start)

        runTurn(judge, firstShotDirection, TurnAction.MISSILE, TurnAction.SONAR)
        assertFalse(judge.playerSnapshot(PlayerId.PLAYER_1).canFireMissile)

        val rejected = judge.submitTurn(
            TurnSubmission(
                PlayerId.PLAYER_1,
                judge.boardState().turnNumber,
                judge.playerSnapshot(PlayerId.PLAYER_1).position,
                firstShotDirection,
                TurnAction.MISSILE,
            )
        )
        assertEquals(
            "Missile cooldown: wait one turn before firing again.",
            assertIs<GameJudge.SubmissionResult.Rejected>(rejected).reason,
        )

        runTurn(judge, Direction.EAST, TurnAction.SONAR, TurnAction.SONAR)
        assertTrue(judge.playerSnapshot(PlayerId.PLAYER_1).canFireMissile)

        val readyShot = judge.submitTurn(
            TurnSubmission(
                PlayerId.PLAYER_1,
                judge.boardState().turnNumber,
                judge.playerSnapshot(PlayerId.PLAYER_1).position,
                directionAwayFrom(
                    judge.playerSnapshot(PlayerId.PLAYER_1).position,
                    judge.playerSnapshot(PlayerId.PLAYER_2).position,
                ),
                TurnAction.MISSILE,
            )
        )
        assertIs<GameJudge.SubmissionResult.AcceptedWaitingForOpponent>(readyShot)
    }

    private fun connect(judge: GameJudge) {
        PlayerId.entries.forEach { judge.setPlayerConnected(it, true) }
    }

    private fun runTurn(
        judge: GameJudge,
        p1Direction: Direction,
        p1Action: TurnAction,
        p2Action: TurnAction,
        p2Direction: Direction = Direction.WEST,
    ): TurnResolution {
        val turn = judge.boardState().turnNumber
        val p1 = judge.playerSnapshot(PlayerId.PLAYER_1)
        val p2 = judge.playerSnapshot(PlayerId.PLAYER_2)
        judge.submitTurn(TurnSubmission(PlayerId.PLAYER_1, turn, p1.position, p1Direction, p1Action))
        val result = judge.submitTurn(TurnSubmission(PlayerId.PLAYER_2, turn, p2.position, p2Direction, p2Action))
        return assertIs<GameJudge.SubmissionResult.TurnResolved>(result).resolution
    }

    private fun openDirection(position: GridPosition, gridSize: Int): Direction =
        Direction.entries.first { position.step(it).isWithinGrid(gridSize) }

    private fun directionAwayFrom(position: GridPosition, target: GridPosition): Direction = when {
        position.row == target.row ->
            if (target.col > position.col) Direction.WEST else Direction.EAST
        position.col == target.col ->
            if (target.row > position.row) Direction.NORTH else Direction.SOUTH
        else -> Direction.EAST
    }
}
