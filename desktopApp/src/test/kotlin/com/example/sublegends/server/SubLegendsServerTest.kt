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
    fun singlePlayerModeAutomaticallyLocksAiTurnAndAdvances() {
        val server = SubLegendsServer(requestedPort = 0, enableDiscovery = false, singlePlayerMode = true)
        server.start()
        assertTrue(server.boundPort > 0)

        server.use {
            Socket("127.0.0.1", server.boundPort).use { player ->
                player.soTimeout = 3000
                val reader = player.reader()
                val writer = player.writer()

                writer.send(ClientMessage.JoinRequest(PlayerId.PLAYER_1))
                val joined = assertIs<ServerMessage.JoinAccepted>(reader.receive())
                assertTrue(joined.snapshot.opponentConnected)
                assertEquals(GamePhase.IN_PROGRESS, joined.snapshot.phase)
                val aiTurn = SubmarineAi().chooseTurn(server.boardState.value)

                writer.send(
                    ClientMessage.LockTurn(
                        TurnSubmission(
                            PlayerId.PLAYER_1,
                            1,
                            joined.snapshot.position,
                            Direction.EAST,
                            TurnAction.MOVE,
                        )
                    )
                )
                val afterTurn = assertIs<ServerMessage.StateSync>(reader.receive())

                assertEquals(2, afterTurn.snapshot.turnNumber)
                assertEquals(expectedStep(joined.snapshot.position, Direction.EAST), afterTurn.snapshot.position)
                val aiStart = aiTurn.reportedPosition
                assertEquals(
                    if (aiTurn.action == TurnAction.MOVE) expectedStep(aiStart, aiTurn.direction) else aiStart,
                    server.boardState.value.submarines.getValue(PlayerId.PLAYER_2).position,
                )
                assertTrue(server.boardState.value.visibleTiles.isNotEmpty())
                assertTrue(
                    server.boardState.value.lastResolution?.sonarPulses
                        ?.any { it.user == PlayerId.PLAYER_2 } == true
                )
            }
        }
    }

    @Test
    fun singlePlayerModeReservesPlayerTwoForAi() {
        val server = SubLegendsServer(requestedPort = 0, enableDiscovery = false, singlePlayerMode = true)
        server.start()
        assertTrue(server.boundPort > 0)

        server.use {
            Socket("127.0.0.1", server.boundPort).use { client ->
                client.soTimeout = 3000
                client.writer().send(ClientMessage.JoinRequest(PlayerId.PLAYER_2))

                val rejected = assertIs<ServerMessage.JoinRejected>(client.reader().receive())
                assertEquals("Player 2 is reserved for the AI. Connect as Player 1.", rejected.reason)
            }
        }
    }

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
                    val playerOneJoined = assertIs<ServerMessage.JoinAccepted>(playerOneReader.receive())

                    playerTwoWriter.send(ClientMessage.JoinRequest(PlayerId.PLAYER_2))
                    val playerTwoJoined = assertIs<ServerMessage.JoinAccepted>(playerTwoReader.receive())
                    assertIs<ServerMessage.StateSync>(playerOneReader.receive())
                    val p1Start = playerOneJoined.snapshot.position
                    val p2Start = playerTwoJoined.snapshot.position

                    playerOneWriter.send(
                        ClientMessage.LockTurn(
                            TurnSubmission(PlayerId.PLAYER_1, 1, p1Start, Direction.EAST, TurnAction.MOVE)
                        )
                    )
                    val oneLockedSync = assertIs<ServerMessage.StateSync>(playerOneReader.receive())
                    val twoWaitingSync = assertIs<ServerMessage.StateSync>(playerTwoReader.receive())
                    assertTrue(oneLockedSync.snapshot.lockedIn)
                    assertTrue(twoWaitingSync.snapshot.opponentLockedIn)
                    assertEquals(1, oneLockedSync.snapshot.turnNumber)

                    playerTwoWriter.send(
                        ClientMessage.LockTurn(
                            TurnSubmission(PlayerId.PLAYER_2, 1, p2Start, Direction.WEST, TurnAction.MOVE)
                        )
                    )
                    val oneResolvedSync = assertIs<ServerMessage.StateSync>(playerOneReader.receive())
                    val twoResolvedSync = assertIs<ServerMessage.StateSync>(playerTwoReader.receive())

                    assertEquals(2, oneResolvedSync.snapshot.turnNumber)
                    assertEquals(2, twoResolvedSync.snapshot.turnNumber)
                    assertEquals(expectedStep(p1Start, Direction.EAST), oneResolvedSync.snapshot.position)
                    assertEquals(expectedStep(p2Start, Direction.WEST), twoResolvedSync.snapshot.position)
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

    private fun expectedStep(position: GridPosition, direction: Direction): GridPosition {
        val candidate = position.step(direction)
        return if (candidate.isWithinGrid()) candidate else position
    }
}
