package com.example.sublegends.server

import com.example.sublegends.game.DEFAULT_GRID_SIZE
import com.example.sublegends.game.GameJudge
import com.example.sublegends.game.JudgeBoardState
import com.example.sublegends.game.PlayerId
import com.example.sublegends.network.ClientMessage
import com.example.sublegends.network.DEFAULT_SERVER_PORT
import com.example.sublegends.network.ProtocolCodec
import com.example.sublegends.network.ServerMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

sealed interface ServerStatus {
    data object Stopped : ServerStatus
    data class Listening(val port: Int, val localAddresses: List<String>) : ServerStatus
    data class Failed(val message: String) : ServerStatus
}

class SubLegendsServer(
    private val requestedPort: Int = DEFAULT_SERVER_PORT,
    gridSize: Int = DEFAULT_GRID_SIZE,
    private val enableDiscovery: Boolean = true,
    private val singlePlayerMode: Boolean = false,
) : AutoCloseable {

    private val judge = GameJudge(gridSize).apply {
        if (singlePlayerMode) setPlayerConnected(PlayerId.PLAYER_2, true)
    }
    private val ai = SubmarineAi()
    private val judgeLock = Any()
    private val clients = ConcurrentHashMap<PlayerId, ClientConnection>()
    private val executor: ExecutorService = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "SubLegends-Client").apply { isDaemon = true }
    }

    @Volatile
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var discoveryResponder: LanDiscoveryResponder? = null
    @Volatile
    private var running = false
    private var acceptThread: Thread? = null

    private val _boardState = MutableStateFlow(judge.boardState())
    val boardState: StateFlow<JudgeBoardState> = _boardState.asStateFlow()

    private val _status = MutableStateFlow<ServerStatus>(ServerStatus.Stopped)
    val status: StateFlow<ServerStatus> = _status.asStateFlow()

    val boundPort: Int
        get() = serverSocket?.localPort ?: -1

    fun start() {
        if (running) return
        try {
            val socket = ServerSocket(requestedPort)
            serverSocket = socket
            running = true
            val actualPort = socket.localPort
            if (enableDiscovery) {
                discoveryResponder = LanDiscoveryResponder(gamePort = actualPort).apply { start() }
            }
            _status.value = ServerStatus.Listening(actualPort, findLocalIpv4Addresses())

            acceptThread = Thread({
                acceptLoop(socket)
            }, "SubLegends-Accept").apply {
                isDaemon = true
                start()
            }
        } catch (e: Exception) {
            _status.value = ServerStatus.Failed(e.message ?: "Unable to open port $requestedPort")
        }
    }

    fun resetMatch() {
        val snapshots = synchronized(judgeLock) {
            judge.resetMatch()
            publishStateAndSnapshotsLocked()
        }
        sendSnapshots(snapshots)
    }

    override fun close() {
        running = false
        runCatching { discoveryResponder?.close() }
        discoveryResponder = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        clients.values.forEach { it.closeQuietly() }
        clients.clear()
        executor.shutdownNow()
        _status.value = ServerStatus.Stopped
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (running && !socket.isClosed) {
            try {
                val clientSocket = socket.accept()
                executor.submit { handleClient(clientSocket) }
            } catch (_: SocketException) {
                break
            } catch (_: Exception) {
                if (!running) break
            }
        }
    }

    private fun handleClient(socket: Socket) {
        var assignedPlayer: PlayerId? = null
        var connection: ClientConnection? = null
        try {
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
            val conn = ClientConnection(socket, writer)
            connection = conn

            val firstLine = reader.readLine() ?: return
            val joinRequest = ProtocolCodec.decodeClient(firstLine) as? ClientMessage.JoinRequest ?: run {
                conn.send(ServerMessage.JoinRejected("First message must be a join request."))
                return
            }

            if (singlePlayerMode && joinRequest.preferredPlayer == PlayerId.PLAYER_2) {
                conn.send(ServerMessage.JoinRejected("Player 2 is reserved for the AI. Connect as Player 1."))
                return
            }

            val joinOutcome = synchronized(judgeLock) {
                val slot = allocateSlotLocked(joinRequest.preferredPlayer)
                if (slot == null) {
                    null
                } else {
                    assignedPlayer = slot
                    clients[slot] = conn
                    judge.setPlayerConnected(slot, true)
                    slot to publishStateAndSnapshotsLocked()
                }
            }

            if (joinOutcome == null) {
                conn.send(ServerMessage.JoinRejected("Game is full (2 players already connected)."))
                return
            }

            val (playerId, snapshots) = joinOutcome
            conn.send(ServerMessage.JoinAccepted(snapshots.getValue(playerId)))
            snapshots[playerId.opponent()]?.let { opponentSnapshot ->
                clients[playerId.opponent()]?.send(ServerMessage.StateSync(opponentSnapshot))
            }

            while (running) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) continue
                val message = runCatching { ProtocolCodec.decodeClient(line) }.getOrNull() ?: continue
                when (message) {
                    is ClientMessage.LockTurn -> processTurnSubmission(playerId, conn, message)
                    ClientMessage.Leave -> break
                    is ClientMessage.JoinRequest -> Unit
                }
            }
        } catch (_: Exception) {
            // Connection terminated; cleanup runs in finally.
        } finally {
            val slot = assignedPlayer
            if (slot != null && connection != null) {
                val removed = clients.remove(slot, connection)
                if (removed) {
                    val snapshots = synchronized(judgeLock) {
                        judge.setPlayerConnected(slot, false)
                        publishStateAndSnapshotsLocked()
                    }
                    sendSnapshots(snapshots)
                }
            }
            connection?.closeQuietly() ?: runCatching { socket.close() }
        }
    }

    private fun processTurnSubmission(
        playerId: PlayerId,
        conn: ClientConnection,
        message: ClientMessage.LockTurn,
    ) {
        if (message.submission.playerId != playerId) {
            val snapshot = synchronized(judgeLock) { judge.playerSnapshot(playerId) }
            conn.send(ServerMessage.ActionRejected("Player ID mismatch.", snapshot))
            return
        }

        val outcome = synchronized(judgeLock) {
            var result = judge.submitTurn(message.submission)
            if (singlePlayerMode && result == GameJudge.SubmissionResult.AcceptedWaitingForOpponent) {
                result = judge.submitTurn(ai.chooseTurn(judge.boardState()))
            }
            result to publishStateAndSnapshotsLocked()
        }

        when (val result = outcome.first) {
            is GameJudge.SubmissionResult.Rejected -> {
                conn.send(
                    ServerMessage.ActionRejected(
                        reason = result.reason,
                        snapshot = outcome.second.getValue(playerId),
                    )
                )
            }

            GameJudge.SubmissionResult.AcceptedWaitingForOpponent,
            is GameJudge.SubmissionResult.TurnResolved -> {
                sendSnapshots(outcome.second)
            }
        }
    }

    private fun allocateSlotLocked(preferred: PlayerId?): PlayerId? {
        if (singlePlayerMode) {
            return PlayerId.PLAYER_1.takeUnless { clients.containsKey(it) }
        }
        if (preferred != null && !clients.containsKey(preferred)) {
            return preferred
        }
        return PlayerId.entries.firstOrNull { !clients.containsKey(it) }
    }

    private fun publishStateAndSnapshotsLocked(): Map<PlayerId, com.example.sublegends.game.PlayerSnapshot> {
        _boardState.value = judge.boardState()
        return clients.keys.associateWith { judge.playerSnapshot(it) }
    }

    private fun sendSnapshots(snapshots: Map<PlayerId, com.example.sublegends.game.PlayerSnapshot>) {
        snapshots.forEach { (playerId, snapshot) ->
            clients[playerId]?.send(ServerMessage.StateSync(snapshot))
        }
    }

    private class ClientConnection(
        private val socket: Socket,
        private val writer: BufferedWriter,
    ) {
        private val writeLock = Any()

        fun send(message: ServerMessage) {
            val encoded = ProtocolCodec.encodeServer(message)
            synchronized(writeLock) {
                runCatching {
                    writer.write(encoded)
                    writer.newLine()
                    writer.flush()
                }
            }
        }

        fun closeQuietly() {
            runCatching { socket.close() }
        }
    }
}
