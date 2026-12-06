package com.example.sublegends.game

import kotlin.random.Random

class GameJudge(
    val gridSize: Int = DEFAULT_GRID_SIZE,
    private val random: Random = Random.Default,
) {

    sealed interface SubmissionResult {
        data object AcceptedWaitingForOpponent : SubmissionResult
        data class TurnResolved(val resolution: TurnResolution) : SubmissionResult
        data class Rejected(val reason: String) : SubmissionResult
    }

    private val connectedPlayers = mutableSetOf<PlayerId>()
    private val pendingTurns = mutableMapOf<PlayerId, TurnSubmission>()
    private val submarines = mutableMapOf<PlayerId, SubmarineState>()
    private val missileReadyTurn = mutableMapOf<PlayerId, Int>()
    private var visibleTiles: Map<GridPosition, Set<TileRevealSource>> = emptyMap()
    private var lastResolution: TurnResolution? = null
    private var lastTurnMessages = mutableMapOf<PlayerId, String>()
    private var lastSonarDetections = mutableMapOf<PlayerId, GridPosition?>()
    private val publicLog = mutableListOf<String>()

    private var turnNumber = 1
    private var phase = GamePhase.WAITING_FOR_PLAYERS
    private var winner: GameWinner? = null

    init {
        require(gridSize >= 3) { "Grid size must be at least 3" }
        resetSubmarines()
    }

    fun boardState(): JudgeBoardState = JudgeBoardState(
        gridSize = gridSize,
        turnNumber = turnNumber,
        phase = phase,
        connectedPlayers = connectedPlayers.toSet(),
        lockedPlayers = pendingTurns.keys.toSet(),
        submarines = submarines.toMap(),
        visibleTiles = visibleTiles,
        lastResolution = lastResolution,
        winner = winner,
        publicLog = publicLog.toList(),
        missileReadyPlayers = PlayerId.entries.filterTo(mutableSetOf()) { canFireMissile(it) },
    )

    fun playerSnapshot(playerId: PlayerId): PlayerSnapshot {
        val sub = submarines.getValue(playerId)
        val opponent = playerId.opponent()
        return PlayerSnapshot(
            playerId = playerId,
            gridSize = gridSize,
            turnNumber = turnNumber,
            phase = phase,
            position = sub.position,
            facing = sub.facing,
            lockedIn = playerId in pendingTurns,
            opponentConnected = opponent in connectedPlayers,
            opponentLockedIn = opponent in pendingTurns,
            winner = winner,
            statusMessage = lastTurnMessages[playerId] ?: defaultStatusMessage(playerId),
            sonarDetectedOpponent = lastSonarDetections[playerId],
            canFireMissile = canFireMissile(playerId),
        )
    }

    fun setPlayerConnected(playerId: PlayerId, connected: Boolean) {
        if (connected) {
            connectedPlayers += playerId
            if (phase == GamePhase.WAITING_FOR_PLAYERS && connectedPlayers.size == 2) {
                phase = GamePhase.IN_PROGRESS
                appendLog("Both players connected. Match started on ${gridSize}x${gridSize} grid.")
            }
        } else {
            connectedPlayers -= playerId
            pendingTurns.remove(playerId)
            if (phase == GamePhase.IN_PROGRESS) {
                phase = GamePhase.WAITING_FOR_PLAYERS
                appendLog("${playerId.label} disconnected. Waiting for reconnection.")
            }
        }
    }

    fun resetMatch() {
        pendingTurns.clear()
        resetSubmarines()
        visibleTiles = emptyMap()
        lastResolution = null
        lastTurnMessages.clear()
        lastSonarDetections.clear()
        missileReadyTurn.clear()
        PlayerId.entries.forEach { missileReadyTurn[it] = 1 }
        publicLog.clear()
        turnNumber = 1
        winner = null
        phase = if (connectedPlayers.size == 2) {
            GamePhase.IN_PROGRESS
        } else {
            GamePhase.WAITING_FOR_PLAYERS
        }
        appendLog("New match initialized.")
    }

    fun submitTurn(submission: TurnSubmission): SubmissionResult {
        if (phase != GamePhase.IN_PROGRESS) {
            return SubmissionResult.Rejected("Match is not active ($phase).")
        }
        if (submission.playerId !in connectedPlayers) {
            return SubmissionResult.Rejected("${submission.playerId.label} is not connected.")
        }
        if (submission.turnNumber != turnNumber) {
            return SubmissionResult.Rejected(
                "Turn mismatch: expected turn $turnNumber, got ${submission.turnNumber}."
            )
        }
        val currentSub = submarines.getValue(submission.playerId)
        if (submission.reportedPosition != currentSub.position) {
            return SubmissionResult.Rejected(
                "Position out of sync: judge has ${currentSub.position.formatLabel()}."
            )
        }
        if (submission.action == TurnAction.MISSILE && !canFireMissile(submission.playerId)) {
            return SubmissionResult.Rejected("Missile cooldown: wait one turn before firing again.")
        }
        if (submission.playerId in pendingTurns) {
            return SubmissionResult.Rejected("Turn $turnNumber already locked in.")
        }

        pendingTurns[submission.playerId] = submission
        if (pendingTurns.size < 2) {
            return SubmissionResult.AcceptedWaitingForOpponent
        }

        val p1Command = pendingTurns.getValue(PlayerId.PLAYER_1)
        val p2Command = pendingTurns.getValue(PlayerId.PLAYER_2)
        pendingTurns.clear()

        val resolution = resolveSimultaneousTurn(p1Command, p2Command)
        return SubmissionResult.TurnResolved(resolution)
    }

    private fun resolveSimultaneousTurn(
        p1Command: TurnSubmission,
        p2Command: TurnSubmission,
    ): TurnResolution {
        val currentTurn = turnNumber
        listOf(p1Command, p2Command).forEach { command ->
            if (command.action == TurnAction.MISSILE) {
                missileReadyTurn[command.playerId] = currentTurn + 2
            }
        }
        val p1Moved = resolveMovement(submarines.getValue(PlayerId.PLAYER_1), p1Command)
        val p2Moved = resolveMovement(submarines.getValue(PlayerId.PLAYER_2), p2Command)
        submarines[PlayerId.PLAYER_1] = p1Moved
        submarines[PlayerId.PLAYER_2] = p2Moved

        val revealed = mutableMapOf<GridPosition, MutableSet<TileRevealSource>>()
        val missileTraces = mutableListOf<MissileTrace>()
        val sonarPulses = mutableListOf<SonarPulse>()

        lastSonarDetections.clear()
        val p1Feedback = mutableListOf<String>()
        val p2Feedback = mutableListOf<String>()

        recordMovementFeedback(p1Command, p1Moved, p1Feedback)
        recordMovementFeedback(p2Command, p2Moved, p2Feedback)

        if (p1Command.action == TurnAction.MISSILE) {
            missileTraces += resolveMissile(p1Moved, p2Moved, revealed, p1Feedback)
        }
        if (p2Command.action == TurnAction.MISSILE) {
            missileTraces += resolveMissile(p2Moved, p1Moved, revealed, p2Feedback)
        }

        if (p1Command.action == TurnAction.SONAR) {
            sonarPulses += resolveSonar(p1Moved, p2Moved, revealed, p1Feedback)
        }
        if (p2Command.action == TurnAction.SONAR) {
            sonarPulses += resolveSonar(p2Moved, p1Moved, revealed, p2Feedback)
        }

        val p1ScoredHit = missileTraces.any { it.firer == PlayerId.PLAYER_1 && it.hitTarget == PlayerId.PLAYER_2 }
        val p2ScoredHit = missileTraces.any { it.firer == PlayerId.PLAYER_2 && it.hitTarget == PlayerId.PLAYER_1 }

        winner = when {
            p1ScoredHit && p2ScoredHit -> GameWinner.DRAW
            p1ScoredHit -> GameWinner.PLAYER_1
            p2ScoredHit -> GameWinner.PLAYER_2
            else -> null
        }

        visibleTiles = revealed.mapValues { (_, sources) -> sources.toSet() }
        val resolution = TurnResolution(
            turnNumber = currentTurn,
            visibleTiles = visibleTiles,
            missileTraces = missileTraces,
            sonarPulses = sonarPulses,
            winner = winner,
        )
        lastResolution = resolution

        updatePublicLog(currentTurn, p1Command, p2Command, resolution)
        lastTurnMessages[PlayerId.PLAYER_1] = finalizePlayerMessage(PlayerId.PLAYER_1, p1Feedback, winner)
        lastTurnMessages[PlayerId.PLAYER_2] = finalizePlayerMessage(PlayerId.PLAYER_2, p2Feedback, winner)

        if (winner != null) {
            phase = GamePhase.GAME_OVER
        } else {
            turnNumber += 1
        }

        return resolution
    }

    private fun resolveMovement(
        current: SubmarineState,
        command: TurnSubmission,
    ): SubmarineState {
        if (command.action != TurnAction.MOVE) {
            return current.copy(facing = command.direction)
        }
        val candidate = current.position.step(command.direction)
        val resolvedPosition = if (candidate.isWithinGrid(gridSize)) candidate else current.position
        return SubmarineState(
            playerId = current.playerId,
            position = resolvedPosition,
            facing = command.direction,
        )
    }

    private fun resolveMissile(
        firerState: SubmarineState,
        targetState: SubmarineState,
        revealed: MutableMap<GridPosition, MutableSet<TileRevealSource>>,
        feedback: MutableList<String>,
    ): MissileTrace {
        markTile(revealed, firerState.position, TileRevealSource.FIRER_POSITION)
        val path = buildList {
            var cursor = firerState.position.step(firerState.facing)
            while (cursor.isWithinGrid(gridSize)) {
                add(cursor)
                markTile(revealed, cursor, TileRevealSource.MISSILE_PATH)
                cursor = cursor.step(firerState.facing)
            }
        }
        val hit = targetState.position == firerState.position || targetState.position in path
        val hitTarget = if (hit) targetState.playerId else null
        feedback += if (hit) {
            "Missile fired ${firerState.facing.label}: DIRECT HIT!"
        } else {
            "Missile fired ${firerState.facing.label}: Missed."
        }
        return MissileTrace(
            firer = firerState.playerId,
            origin = firerState.position,
            direction = firerState.facing,
            path = path,
            hitTarget = hitTarget,
        )
    }

    private fun resolveSonar(
        userState: SubmarineState,
        opponentState: SubmarineState,
        revealed: MutableMap<GridPosition, MutableSet<TileRevealSource>>,
        feedback: MutableList<String>,
    ): SonarPulse {
        val tiles = buildSet {
            for (dRow in -1..1) {
                for (dCol in -1..1) {
                    val candidate = GridPosition(userState.position.row + dRow, userState.position.col + dCol)
                    if (candidate.isWithinGrid(gridSize)) {
                        add(candidate)
                        val source = if (candidate == userState.position) {
                            TileRevealSource.FIRER_POSITION
                        } else {
                            TileRevealSource.SONAR
                        }
                        markTile(revealed, candidate, source)
                    }
                }
            }
        }
        val detected = if (opponentState.position in tiles) opponentState.position else null
        lastSonarDetections[userState.playerId] = detected
        feedback += if (detected != null) {
            "Sonar ping: Enemy spotted at ${detected.formatLabel()}!"
        } else {
            "Sonar ping: No contact nearby."
        }
        return SonarPulse(
            user = userState.playerId,
            center = userState.position,
            revealedTiles = tiles,
            detectedOpponentAt = detected,
        )
    }

    private fun recordMovementFeedback(
        command: TurnSubmission,
        resolved: SubmarineState,
        feedback: MutableList<String>,
    ) {
        if (command.action != TurnAction.MOVE) return
        if (resolved.position == command.reportedPosition) {
            feedback += "Blocked by ${command.direction.label} wall at ${resolved.position.formatLabel()}."
        } else {
            feedback += "Moved ${command.direction.label} to ${resolved.position.formatLabel()}."
        }
    }

    private fun finalizePlayerMessage(
        playerId: PlayerId,
        feedback: List<String>,
        winner: GameWinner?,
    ): String {
        val base = feedback.joinToString(" ")
        return when (winner) {
            null -> base
            GameWinner.DRAW -> "$base Both submarines destroyed — Draw!"
            GameWinner.PLAYER_1 -> if (playerId == PlayerId.PLAYER_1) "$base You win!" else "$base You were hit — Defeat."
            GameWinner.PLAYER_2 -> if (playerId == PlayerId.PLAYER_2) "$base You win!" else "$base You were hit — Defeat."
        }
    }

    private fun updatePublicLog(
        turn: Int,
        p1: TurnSubmission,
        p2: TurnSubmission,
        resolution: TurnResolution,
    ) {
        val events = mutableListOf<String>()
        if (p1.action == TurnAction.MOVE && p2.action == TurnAction.MOVE) {
            events += "Both submarines maneuvered silently."
        } else {
            resolution.missileTraces.forEach { trace ->
                val result = if (trace.hitTarget != null) "HIT ${trace.hitTarget.shortLabel}!" else "missed."
                events += "${trace.firer.shortLabel} fired missile ${trace.direction.label} from ${trace.origin.formatLabel()} ($result)"
            }
            resolution.sonarPulses.forEach { pulse ->
                val contact = pulse.detectedOpponentAt?.let { " spotted enemy at ${it.formatLabel()}!" } ?: " (no contact)"
                events += "${pulse.user.shortLabel} pulsed sonar at ${pulse.center.formatLabel()}$contact"
            }
        }
        appendLog("Turn $turn: ${events.joinToString(" | ")}")
    }

    private fun defaultStatusMessage(playerId: PlayerId): String = when (phase) {
        GamePhase.WAITING_FOR_PLAYERS -> "Waiting for both submarines to connect."
        GamePhase.IN_PROGRESS -> "Choose direction & action, then lock in turn $turnNumber."
        GamePhase.GAME_OVER -> finalizePlayerMessage(playerId, emptyList(), winner)
    }

    private fun resetSubmarines() {
        PlayerId.entries.forEach { missileReadyTurn[it] = 1 }
        val cellCount = gridSize * gridSize
        val playerOneIndex = random.nextInt(cellCount)
        val playerTwoIndex = random.nextInt(cellCount - 1).let { candidate ->
            if (candidate >= playerOneIndex) candidate + 1 else candidate
        }

        val playerOnePosition = GridPosition(playerOneIndex / gridSize, playerOneIndex % gridSize)
        val playerTwoPosition = GridPosition(playerTwoIndex / gridSize, playerTwoIndex % gridSize)

        submarines[PlayerId.PLAYER_1] = SubmarineState(
            playerId = PlayerId.PLAYER_1,
            position = playerOnePosition,
            facing = Direction.EAST,
        )
        submarines[PlayerId.PLAYER_2] = SubmarineState(
            playerId = PlayerId.PLAYER_2,
            position = playerTwoPosition,
            facing = Direction.WEST,
        )
    }

    private fun canFireMissile(playerId: PlayerId): Boolean =
        turnNumber >= (missileReadyTurn[playerId] ?: 1)

    private fun markTile(
        revealed: MutableMap<GridPosition, MutableSet<TileRevealSource>>,
        position: GridPosition,
        source: TileRevealSource,
    ) {
        revealed.getOrPut(position) { mutableSetOf() }.add(source)
    }

    private fun appendLog(entry: String) {
        publicLog.add(0, entry)
        if (publicLog.size > 30) {
            publicLog.removeAt(publicLog.lastIndex)
        }
    }
}
