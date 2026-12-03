package com.example.sublegends.game

data class PlayerTileViewState(
    val position: GridPosition,
    val facing: Direction,
    val wallEdges: Map<Direction, Boolean>,
    val canMoveInFacingDirection: Boolean,
) {
    fun hasWall(direction: Direction): Boolean = wallEdges[direction] == true
}

fun buildPlayerTileView(
    position: GridPosition,
    facing: Direction,
    gridSize: Int = DEFAULT_GRID_SIZE,
): PlayerTileViewState {
    val walls = position.wallSides(gridSize)
    val edgeMap = Direction.entries.associateWith { it in walls }
    return PlayerTileViewState(
        position = position,
        facing = facing,
        wallEdges = edgeMap,
        canMoveInFacingDirection = facing !in walls,
    )
}
