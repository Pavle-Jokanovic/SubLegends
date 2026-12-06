package com.example.sublegends.network

import com.example.sublegends.game.Direction
import com.example.sublegends.game.GamePhase
import com.example.sublegends.game.GameWinner
import com.example.sublegends.game.GridPosition
import com.example.sublegends.game.PlayerId
import com.example.sublegends.game.PlayerSnapshot
import com.example.sublegends.game.TurnAction
import com.example.sublegends.game.TurnSubmission

const val DEFAULT_SERVER_PORT = 8765
const val DEFAULT_DISCOVERY_PORT = 8766
const val DISCOVERY_REQUEST = "SUBLEGENDS_DISCOVER_V1"
const val DISCOVERY_RESPONSE_PREFIX = "SUBLEGENDS_HOST_V1"

sealed interface ClientMessage {
    data class JoinRequest(val preferredPlayer: PlayerId? = null) : ClientMessage
    data class LockTurn(val submission: TurnSubmission) : ClientMessage
    data object Leave : ClientMessage
}

sealed interface ServerMessage {
    data class JoinAccepted(val snapshot: PlayerSnapshot) : ServerMessage
    data class JoinRejected(val reason: String) : ServerMessage
    data class StateSync(val snapshot: PlayerSnapshot) : ServerMessage
    data class ActionRejected(val reason: String, val snapshot: PlayerSnapshot) : ServerMessage
}

object ProtocolCodec {

    private const val DELIM = "|"
    private const val NONE = "NONE"

    fun encodeClient(message: ClientMessage): String = when (message) {
        is ClientMessage.JoinRequest -> listOf(
            "JOIN",
            message.preferredPlayer?.name ?: NONE,
        ).joinToString(DELIM)

        is ClientMessage.LockTurn -> {
            val s = message.submission
            listOf(
                "LOCK",
                s.playerId.name,
                s.turnNumber.toString(),
                s.reportedPosition.row.toString(),
                s.reportedPosition.col.toString(),
                s.direction.name,
                s.action.name,
            ).joinToString(DELIM)
        }

        ClientMessage.Leave -> "LEAVE"
    }

    fun decodeClient(line: String): ClientMessage {
        val parts = line.trim().split(DELIM)
        require(parts.isNotEmpty() && parts[0].isNotEmpty()) { "Empty client message" }
        return when (parts[0]) {
            "JOIN" -> {
                require(parts.size == 2) { "Invalid JOIN frame" }
                val preferred = if (parts[1] == NONE) null else PlayerId.valueOf(parts[1])
                ClientMessage.JoinRequest(preferred)
            }

            "LOCK" -> {
                require(parts.size == 7) { "Invalid LOCK frame" }
                ClientMessage.LockTurn(
                    TurnSubmission(
                        playerId = PlayerId.valueOf(parts[1]),
                        turnNumber = parts[2].toInt(),
                        reportedPosition = GridPosition(parts[3].toInt(), parts[4].toInt()),
                        direction = Direction.valueOf(parts[5]),
                        action = TurnAction.valueOf(parts[6]),
                    )
                )
            }

            "LEAVE" -> ClientMessage.Leave
            else -> throw IllegalArgumentException("Unknown client message type: ${parts[0]}")
        }
    }

    fun encodeServer(message: ServerMessage): String = when (message) {
        is ServerMessage.JoinAccepted ->
            ("JOIN_OK$DELIM" + encodeSnapshot(message.snapshot))

        is ServerMessage.JoinRejected ->
            listOf("JOIN_ERR", escape(message.reason)).joinToString(DELIM)

        is ServerMessage.StateSync ->
            ("SYNC$DELIM" + encodeSnapshot(message.snapshot))

        is ServerMessage.ActionRejected ->
            listOf("ACT_ERR", escape(message.reason), encodeSnapshot(message.snapshot)).joinToString(DELIM)
    }

    fun decodeServer(line: String): ServerMessage {
        val parts = line.trim().split(DELIM)
        require(parts.isNotEmpty() && parts[0].isNotEmpty()) { "Empty server message" }
        return when (parts[0]) {
            "JOIN_OK" -> {
                require(parts.size == 1 + SNAPSHOT_FIELD_COUNT) { "Invalid JOIN_OK frame" }
                ServerMessage.JoinAccepted(decodeSnapshot(parts, 1))
            }

            "JOIN_ERR" -> {
                require(parts.size == 2) { "Invalid JOIN_ERR frame" }
                ServerMessage.JoinRejected(unescape(parts[1]))
            }

            "SYNC" -> {
                require(parts.size == 1 + SNAPSHOT_FIELD_COUNT) { "Invalid SYNC frame" }
                ServerMessage.StateSync(decodeSnapshot(parts, 1))
            }

            "ACT_ERR" -> {
                require(parts.size == 2 + SNAPSHOT_FIELD_COUNT) { "Invalid ACT_ERR frame" }
                ServerMessage.ActionRejected(
                    reason = unescape(parts[1]),
                    snapshot = decodeSnapshot(parts, 2),
                )
            }

            else -> throw IllegalArgumentException("Unknown server message type: ${parts[0]}")
        }
    }

    private const val SNAPSHOT_FIELD_COUNT = 14

    private fun encodeSnapshot(s: PlayerSnapshot): String = listOf(
        s.playerId.name,
        s.gridSize.toString(),
        s.turnNumber.toString(),
        s.phase.name,
        s.position.row.toString(),
        s.position.col.toString(),
        s.facing.name,
        s.lockedIn.toString(),
        s.opponentConnected.toString(),
        s.opponentLockedIn.toString(),
        s.winner?.name ?: NONE,
        escape(s.statusMessage),
        s.sonarDetectedOpponent?.let { "${it.row},${it.col}" } ?: NONE,
        s.canFireMissile.toString(),
    ).joinToString(DELIM)

    private fun decodeSnapshot(parts: List<String>, offset: Int): PlayerSnapshot {
        val winnerToken = parts[offset + 10]
        val sonarToken = parts[offset + 12]
        val sonarPosition = if (sonarToken == NONE) {
            null
        } else {
            val coords = sonarToken.split(",")
            require(coords.size == 2) { "Invalid sonar coordinates" }
            GridPosition(coords[0].toInt(), coords[1].toInt())
        }
        return PlayerSnapshot(
            playerId = PlayerId.valueOf(parts[offset]),
            gridSize = parts[offset + 1].toInt(),
            turnNumber = parts[offset + 2].toInt(),
            phase = GamePhase.valueOf(parts[offset + 3]),
            position = GridPosition(parts[offset + 4].toInt(), parts[offset + 5].toInt()),
            facing = Direction.valueOf(parts[offset + 6]),
            lockedIn = parts[offset + 7].toBooleanStrict(),
            opponentConnected = parts[offset + 8].toBooleanStrict(),
            opponentLockedIn = parts[offset + 9].toBooleanStrict(),
            winner = if (winnerToken == NONE) null else GameWinner.valueOf(winnerToken),
            statusMessage = unescape(parts[offset + 11]),
            sonarDetectedOpponent = sonarPosition,
            canFireMissile = parts[offset + 13].toBooleanStrict(),
        )
    }

    private fun escape(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '%' -> append("%25")
                '|' -> append("%7C")
                '\n' -> append("%0A")
                '\r' -> append("%0D")
                else -> append(ch)
            }
        }
    }

    private fun unescape(encoded: String): String = buildString(encoded.length) {
        var i = 0
        while (i < encoded.length) {
            if (encoded[i] == '%' && i + 2 < encoded.length) {
                when (encoded.substring(i, i + 3)) {
                    "%25" -> { append('%'); i += 3; continue }
                    "%7C" -> { append('|'); i += 3; continue }
                    "%0A" -> { append('\n'); i += 3; continue }
                    "%0D" -> { append('\r'); i += 3; continue }
                }
            }
            append(encoded[i])
            i += 1
        }
    }
}
