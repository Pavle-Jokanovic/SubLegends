package com.example.sublegends.network

import com.example.sublegends.game.Direction
import com.example.sublegends.game.GamePhase
import com.example.sublegends.game.GameWinner
import com.example.sublegends.game.GridPosition
import com.example.sublegends.game.PlayerId
import com.example.sublegends.game.PlayerSnapshot
import com.example.sublegends.game.TurnAction
import com.example.sublegends.game.TurnSubmission
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ProtocolCodecTest {

    @Test
    fun roundTripsClientMessages() {
        val join = ClientMessage.JoinRequest(PlayerId.PLAYER_2)
        assertEquals(join, ProtocolCodec.decodeClient(ProtocolCodec.encodeClient(join)))

        val joinAuto = ClientMessage.JoinRequest(null)
        assertEquals(joinAuto, ProtocolCodec.decodeClient(ProtocolCodec.encodeClient(joinAuto)))

        val lock = ClientMessage.LockTurn(
            TurnSubmission(
                playerId = PlayerId.PLAYER_1,
                turnNumber = 4,
                reportedPosition = GridPosition(3, 7),
                direction = Direction.SOUTH,
                action = TurnAction.MISSILE,
            )
        )
        assertEquals(lock, ProtocolCodec.decodeClient(ProtocolCodec.encodeClient(lock)))

        assertEquals(ClientMessage.Leave, ProtocolCodec.decodeClient(ProtocolCodec.encodeClient(ClientMessage.Leave)))
    }

    @Test
    fun roundTripsServerMessagesWithSpecialCharacters() {
        val snapshot = PlayerSnapshot(
            playerId = PlayerId.PLAYER_1,
            gridSize = 9,
            turnNumber = 7,
            phase = GamePhase.GAME_OVER,
            position = GridPosition(2, 5),
            facing = Direction.WEST,
            lockedIn = false,
            opponentConnected = true,
            opponentLockedIn = true,
            winner = GameWinner.PLAYER_1,
            statusMessage = "100% hit | enemy at R3 C6\nVictory!",
            sonarDetectedOpponent = GridPosition(2, 6),
            canFireMissile = false,
        )

        val accepted = ServerMessage.JoinAccepted(snapshot)
        assertEquals(accepted, ProtocolCodec.decodeServer(ProtocolCodec.encodeServer(accepted)))

        val sync = ServerMessage.StateSync(snapshot.copy(winner = null, sonarDetectedOpponent = null))
        assertEquals(sync, ProtocolCodec.decodeServer(ProtocolCodec.encodeServer(sync)))

        val actionErr = ServerMessage.ActionRejected("Invalid | move\n100%", snapshot)
        assertEquals(actionErr, ProtocolCodec.decodeServer(ProtocolCodec.encodeServer(actionErr)))

        val joinErr = ServerMessage.JoinRejected("Room full | try again")
        assertEquals(joinErr, ProtocolCodec.decodeServer(ProtocolCodec.encodeServer(joinErr)))
    }

    @Test
    fun rejectsMalformedFrames() {
        assertFailsWith<IllegalArgumentException> {
            ProtocolCodec.decodeClient("UNKNOWN|123")
        }
        assertFailsWith<IllegalArgumentException> {
            ProtocolCodec.decodeServer("SYNC|too|short")
        }
    }
}
