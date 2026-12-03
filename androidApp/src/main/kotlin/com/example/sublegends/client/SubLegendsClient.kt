package com.example.sublegends.client

import com.example.sublegends.game.PlayerId
import com.example.sublegends.network.ClientMessage
import com.example.sublegends.network.DEFAULT_DISCOVERY_PORT
import com.example.sublegends.network.DISCOVERY_REQUEST
import com.example.sublegends.network.DISCOVERY_RESPONSE_PREFIX
import com.example.sublegends.network.ProtocolCodec
import com.example.sublegends.network.ServerMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

interface SubClientTransport {
    val incomingMessages: Flow<ServerMessage>
    val connectionClosed: Flow<String?>
    suspend fun connect(host: String, port: Int, preferredPlayer: PlayerId?): Result<Unit>
    suspend fun send(message: ClientMessage): Result<Unit>
    fun disconnect()
}

data class DiscoveredHost(val hostAddress: String, val port: Int)

suspend fun discoverLanHost(
    discoveryPort: Int = DEFAULT_DISCOVERY_PORT,
    timeoutMs: Int = 1500,
): DiscoveredHost? = withContext(Dispatchers.IO) {
    runCatching {
        DatagramSocket().use { socket ->
            socket.broadcast = true
            socket.soTimeout = timeoutMs
            val requestBytes = DISCOVERY_REQUEST.toByteArray(Charsets.UTF_8)
            val packet = DatagramPacket(
                requestBytes,
                requestBytes.size,
                InetAddress.getByName("255.255.255.255"),
                discoveryPort,
            )
            socket.send(packet)

            val responseBuffer = ByteArray(256)
            val responsePacket = DatagramPacket(responseBuffer, responseBuffer.size)
            socket.receive(responsePacket)
            val text = String(responsePacket.data, 0, responsePacket.length, Charsets.UTF_8).trim()
            val parts = text.split("|")
            if (parts.size == 2 && parts[0] == DISCOVERY_RESPONSE_PREFIX) {
                val port = parts[1].toIntOrNull() ?: return@use null
                val address = responsePacket.address.hostAddress ?: return@use null
                DiscoveredHost(address, port)
            } else {
                null
            }
        }
    }.getOrNull()
}

class TcpSubClientTransport : SubClientTransport {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _incomingMessages = MutableSharedFlow<ServerMessage>(extraBufferCapacity = 32)
    override val incomingMessages: Flow<ServerMessage> = _incomingMessages.asSharedFlow()

    private val _connectionClosed = MutableSharedFlow<String?>(extraBufferCapacity = 8)
    override val connectionClosed: Flow<String?> = _connectionClosed.asSharedFlow()

    @Volatile
    private var socket: Socket? = null
    @Volatile
    private var writer: BufferedWriter? = null
    private var readerJob: Job? = null
    private val writeLock = Any()

    override suspend fun connect(
        host: String,
        port: Int,
        preferredPlayer: PlayerId?,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        disconnect()
        runCatching {
            val newSocket = Socket()
            newSocket.connect(InetSocketAddress(host.trim(), port), 5000)
            val newWriter = BufferedWriter(OutputStreamWriter(newSocket.getOutputStream(), Charsets.UTF_8))
            val reader = BufferedReader(InputStreamReader(newSocket.getInputStream(), Charsets.UTF_8))

            socket = newSocket
            writer = newWriter

            val joinFrame = ProtocolCodec.encodeClient(ClientMessage.JoinRequest(preferredPlayer))
            newWriter.write(joinFrame)
            newWriter.newLine()
            newWriter.flush()

            readerJob = scope.launch {
                var closeReason: String? = null
                try {
                    while (isActive) {
                        val line = reader.readLine() ?: break
                        if (line.isBlank()) continue
                        val message = runCatching { ProtocolCodec.decodeServer(line) }.getOrNull() ?: continue
                        _incomingMessages.emit(message)
                    }
                } catch (e: Exception) {
                    closeReason = e.message ?: "Connection lost"
                } finally {
                    if (socket === newSocket) {
                        closeSocketQuietly(newSocket)
                        socket = null
                        writer = null
                        _connectionClosed.emit(closeReason)
                    }
                }
            }
            Unit
        }.onFailure {
            disconnect()
        }
    }

    override suspend fun send(message: ClientMessage): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val activeWriter = writer ?: error("Not connected to desktop judge")
            val encoded = ProtocolCodec.encodeClient(message)
            synchronized(writeLock) {
                activeWriter.write(encoded)
                activeWriter.newLine()
                activeWriter.flush()
            }
        }
    }

    override fun disconnect() {
        val activeSocket = socket
        socket = null
        val activeWriter = writer
        writer = null
        readerJob?.cancel()
        readerJob = null

        if (activeWriter != null) {
            runCatching {
                synchronized(writeLock) {
                    activeWriter.write(ProtocolCodec.encodeClient(ClientMessage.Leave))
                    activeWriter.newLine()
                    activeWriter.flush()
                }
            }
        }
        closeSocketQuietly(activeSocket)
    }

    private fun closeSocketQuietly(target: Socket?) {
        runCatching { target?.close() }
    }
}
