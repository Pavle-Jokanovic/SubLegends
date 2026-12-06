package com.example.sublegends.game

const val DEFAULT_GRID_SIZE = 9

enum class Direction(
    val rowDelta: Int,
    val colDelta: Int,
    val label: String,
    val degrees: Float,
) {
    NORTH(-1, 0, "North", 0f),
    EAST(0, 1, "East", 90f),
    SOUTH(1, 0, "South", 180f),
    WEST(0, -1, "West", 270f),
}

enum class PlayerId(val label: String, val shortLabel: String) {
    PLAYER_1("Player 1", "P1"),
    PLAYER_2("Player 2", "P2");

    fun opponent(): PlayerId = when (this) {
        PLAYER_1 -> PLAYER_2
        PLAYER_2 -> PLAYER_1
    }
}

enum class TurnAction(val label: String) {
    MOVE("Move"),
    MISSILE("Missile"),
    SONAR("Sonar"),
}

enum class GamePhase {
    WAITING_FOR_PLAYERS,
    IN_PROGRESS,
    GAME_OVER,
}

enum class GameWinner {
    PLAYER_1,
    PLAYER_2,
    DRAW,
}

enum class TileRevealSource {
    SONAR,
    MISSILE_PATH,
    FIRER_POSITION,
}

data class GridPosition(val row: Int, val col: Int) {
    fun step(direction: Direction): GridPosition =
        GridPosition(row + direction.rowDelta, col + direction.colDelta)

    fun isWithinGrid(gridSize: Int = DEFAULT_GRID_SIZE): Boolean =
        row in 0 until gridSize && col in 0 until gridSize

    fun wallSides(gridSize: Int = DEFAULT_GRID_SIZE): Set<Direction> =
        Direction.entries.filterTo(mutableSetOf()) { direction ->
            !step(direction).isWithinGrid(gridSize)
        }

    fun formatLabel(): String = "R${row + 1} C${col + 1}"
}

data class SubmarineState(
    val playerId: PlayerId,
    val position: GridPosition,
    val facing: Direction,
)

data class TurnSubmission(
    val playerId: PlayerId,
    val turnNumber: Int,
    val reportedPosition: GridPosition,
    val direction: Direction,
    val action: TurnAction,
)

data class MissileTrace(
    val firer: PlayerId,
    val origin: GridPosition,
    val direction: Direction,
    val path: List<GridPosition>,
    val hitTarget: PlayerId?,
)

data class SonarPulse(
    val user: PlayerId,
    val center: GridPosition,
    val revealedTiles: Set<GridPosition>,
    val detectedOpponentAt: GridPosition?,
)

data class TurnResolution(
    val turnNumber: Int,
    val visibleTiles: Map<GridPosition, Set<TileRevealSource>>,
    val missileTraces: List<MissileTrace>,
    val sonarPulses: List<SonarPulse>,
    val winner: GameWinner?,
)

data class JudgeBoardState(
    val gridSize: Int,
    val turnNumber: Int,
    val phase: GamePhase,
    val connectedPlayers: Set<PlayerId>,
    val lockedPlayers: Set<PlayerId>,
    val submarines: Map<PlayerId, SubmarineState>,
    val visibleTiles: Map<GridPosition, Set<TileRevealSource>>,
    val lastResolution: TurnResolution?,
    val winner: GameWinner?,
    val publicLog: List<String>,
    val missileReadyPlayers: Set<PlayerId> = PlayerId.entries.toSet(),
) {
    fun visibleSubmarines(): List<SubmarineState> =
        submarines.values.filter { sub ->
            phase == GamePhase.GAME_OVER || sub.position in visibleTiles
        }
}

data class PlayerSnapshot(
    val playerId: PlayerId,
    val gridSize: Int,
    val turnNumber: Int,
    val phase: GamePhase,
    val position: GridPosition,
    val facing: Direction,
    val lockedIn: Boolean,
    val opponentConnected: Boolean,
    val opponentLockedIn: Boolean,
    val winner: GameWinner?,
    val statusMessage: String,
    val sonarDetectedOpponent: GridPosition? = null,
    val canFireMissile: Boolean = true,
)
