package com.example.sublegends.state

import com.example.sublegends.client.SubClientTransport
import com.example.sublegends.game.Direction
import com.example.sublegends.game.GamePhase
import com.example.sublegends.game.GridPosition
import com.example.sublegends.game.PlayerId
import com.example.sublegends.game.PlayerSnapshot
import com.example.sublegends.game.TurnAction
import com.example.sublegends.game.TurnSubmission
import com.example.sublegends.network.ClientMessage
import com.example.sublegends.network.ServerMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

class AndroidGameControllerTest {

    @Test
    fun locksSelectedActionAndDirectionWithCurrentPosition() = runBlocking {
        val transport = FakeSubClientTransport()
        val controller = controller(transport)
        transport.emit(snapshot(position = GridPosition(4, 4)))

        controller.selectDirection(Direction.EAST)
        controller.selectAction(TurnAction.MISSILE)
        controller.lockInTurn()

        assertEquals(
            listOf<ClientMessage>(
                ClientMessage.LockTurn(
                    TurnSubmission(
                        playerId = PlayerId.PLAYER_1,
                        turnNumber = 3,
                        reportedPosition = GridPosition(4, 4),
                        direction = Direction.EAST,
                        action = TurnAction.MISSILE,
                    )
                )
            ),
            transport.sentMessages,
        )
        controller.close()
    }

    @Test
    fun blocksMovementThroughWallButAllowsOtherActionsFacingWall() = runBlocking {
        val transport = FakeSubClientTransport()
        val controller = controller(transport)
        transport.emit(snapshot(position = GridPosition(0, 0)))

        controller.selectDirection(Direction.NORTH)
        assertFalse(controller.uiState.value.canLockTurn)
        controller.lockInTurn()
        assertEquals("Wall ahead (North) — cannot move beyond the grid.", controller.uiState.value.errorMessage)
        assertEquals(emptyList(), transport.sentMessages)

        controller.selectAction(TurnAction.SONAR)
        controller.lockInTurn()

        val lock = assertIs<ClientMessage.LockTurn>(transport.sentMessages.single())
        assertEquals(Direction.NORTH, lock.submission.direction)
        assertEquals(TurnAction.SONAR, lock.submission.action)
        controller.close()
    }

    @Test
    fun preventsLockingMissileDuringCooldown() = runBlocking {
        val transport = FakeSubClientTransport()
        val controller = controller(transport)
        transport.emit(snapshot(position = GridPosition(4, 4)).copy(canFireMissile = false))

        controller.selectDirection(Direction.EAST)
        controller.selectAction(TurnAction.MISSILE)
        assertFalse(controller.uiState.value.canLockTurn)
        controller.lockInTurn()

        assertEquals(emptyList(), transport.sentMessages)
        assertEquals(
            "Missile cooldown: wait one turn before firing again.",
            controller.uiState.value.errorMessage,
        )
        controller.close()
    }

    private fun controller(transport: FakeSubClientTransport) = AndroidGameController(
        transport = transport,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
    )

    private fun snapshot(position: GridPosition) = PlayerSnapshot(
        playerId = PlayerId.PLAYER_1,
        gridSize = 9,
        turnNumber = 3,
        phase = GamePhase.IN_PROGRESS,
        position = position,
        facing = Direction.EAST,
        lockedIn = false,
        opponentConnected = true,
        opponentLockedIn = false,
        winner = null,
        statusMessage = "Choose your turn.",
    )

    private class FakeSubClientTransport : SubClientTransport {
        private val messages = MutableSharedFlow<ServerMessage>(extraBufferCapacity = 8)
        private val closed = MutableSharedFlow<String?>(extraBufferCapacity = 8)

        override val incomingMessages: Flow<ServerMessage> = messages.asSharedFlow()
        override val connectionClosed: Flow<String?> = closed.asSharedFlow()
        val sentMessages = mutableListOf<ClientMessage>()

        suspend fun emit(snapshot: PlayerSnapshot) {
            messages.emit(ServerMessage.JoinAccepted(snapshot))
        }

        override suspend fun connect(host: String, port: Int, preferredPlayer: PlayerId?) = Result.success(Unit)

        override suspend fun send(message: ClientMessage): Result<Unit> {
            sentMessages += message
            return Result.success(Unit)
        }

        override fun disconnect() = Unit
    }
}
