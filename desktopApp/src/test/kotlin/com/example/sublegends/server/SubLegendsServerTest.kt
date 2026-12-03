package com.example.sublegends.server

import com.example.sublegends.game.Direction
import com.example.sublegends.game.GamePhase
import com.example.sublegends.game.GridPosition
import com.example.sublegends.game.PlayerId
import com.example.sublegends.game.TurnAction
import com.example.sublegends.game.TurnSubmission
import com.example.sublegends.network.ClientMessage
import com.example.sublegends.network.ProtocolCodec
import com.example.sublegends.network.ServerMessage
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Socket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SubLegendsServerTest {

    @Test
    fun waitsForBothLockedTurnsThenPublishesSimultaneousMovement() {
        val server = SubLegendsServer(requestedPort = 0, enableDiscovery = false)
        server.start()
        assertTrue(server.boundPort > 0)

        server.use {
            Socket("127.0.0.1", server.boundPort).use { playerOne ->
                Socket("127.0.0.1", server.boundPort).use { playerTwo ->
                    playerOne.soTimeout = 3000
                    playerTwo.soTimeout = 3000
                    val playerOneReader = playerOne.reader()
                    val playerOneWriter = playerOne.writer()
                    val playerTwoReader = playerTwo.reader()
                    val playerTwoWriter = playerTwo.writer()

                    playerOneWriter.send(ClientMessage.JoinRequest(PlayerId.PLAYER_1))
                    assertIs<ServerMessage.JoinAccepted>(playerOneReader.receive())

                    playerTwoWriter.send(ClientMessage.JoinRequest(PlayerId.PLAYER_2))
                    assertIs<ServerMessage.JoinAccepted>(playerTwoReader.receive())
                    assertIs<ServerMessage.StateSync>(playerOneReader.receive())

                    playerOneWriter.send(
                        ClientMessage.LockTurn(
                            TurnSubmission(PlayerId.PLAYER_1, 1, GridPosition(0, 0), Direction.EAST, TurnAction.MOVE)
                        )
                    )
                    val oneLockedSync = assertIs<ServerMessage.StateSync>(playerOneReader.receive())
                    val twoWaitingSync = assertIs<ServerMessage.StateSync>(playerTwoReader.receive())
                    assertTrue(oneLockedSync.snapshot.lockedIn)
                    assertTrue(twoWaitingSync.snapshot.opponentLockedIn)
                    assertEquals(1, oneLockedSync.snapshot.turnNumber)

                    playerTwoWriter.send(
                        ClientMessage.LockTurn(
                            TurnSubmission(PlayerId.PLAYER_2, 1, GridPosition(8, 8), Direction.WEST, TurnAction.MOVE)
                        )
                    )
                    val oneResolvedSync = assertIs<ServerMessage.StateSync>(playerOneReader.receive())
                    val twoResolvedSync = assertIs<ServerMessage.StateSync>(playerTwoReader.receive())

                    assertEquals(2, oneResolvedSync.snapshot.turnNumber)
                    assertEquals(2, twoResolvedSync.snapshot.turnNumber)
                    assertEquals(GridPosition(0, 1), oneResolvedSync.snapshot.position)
                    assertEquals(GridPosition(8, 7), twoResolvedSync.snapshot.position)
                    assertEquals(GamePhase.IN_PROGRESS, server.boardState.value.phase)
                    assertTrue(server.boardState.value.visibleTiles.isEmpty())
                }
            }
        }
    }

    private fun Socket.reader() = BufferedReader(InputStreamReader(getInputStream(), Charsets.UTF_8))

    private fun Socket.writer() = BufferedWriter(OutputStreamWriter(getOutputStream(), Charsets.UTF_8))

    private fun BufferedWriter.send(message: ClientMessage) {
        write(ProtocolCodec.encodeClient(message))
        newLine()
        flush()
    }

    private fun BufferedReader.receive(): ServerMessage =
        ProtocolCodec.decodeServer(readLine() ?: error("Desktop closed the connection"))
}
