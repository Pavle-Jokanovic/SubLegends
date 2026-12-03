package com.example.sublegends.server

import com.example.sublegends.network.DEFAULT_DISCOVERY_PORT
import com.example.sublegends.network.DISCOVERY_REQUEST
import com.example.sublegends.network.DISCOVERY_RESPONSE_PREFIX
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketException

fun findLocalIpv4Addresses(): List<String> {
    val addresses = mutableListOf<String>()
    val interfaces = runCatching { NetworkInterface.getNetworkInterfaces() }.getOrNull()
        ?: return listOf("127.0.0.1")

    for (networkInterface in interfaces) {
        val active = runCatching { networkInterface.isUp && !networkInterface.isLoopback }.getOrDefault(false)
        if (!active) continue

        for (inetAddress in networkInterface.inetAddresses) {
            if (inetAddress is Inet4Address && !inetAddress.isLoopbackAddress) {
                val host = inetAddress.hostAddress ?: continue
                if (inetAddress.isSiteLocalAddress) {
                    addresses.add(0, host)
                } else {
                    addresses.add(host)
                }
            }
        }
    }
    return if (addresses.isEmpty()) listOf("127.0.0.1") else addresses.distinct()
}

class LanDiscoveryResponder(
    private val gamePort: Int,
    private val discoveryPort: Int = DEFAULT_DISCOVERY_PORT,
) : AutoCloseable {

    @Volatile
    private var running = false
    private var socket: DatagramSocket? = null
    private var thread: Thread? = null

    fun start() {
        if (running) return
        val boundSocket = runCatching {
            DatagramSocket(discoveryPort).apply { broadcast = true }
        }.getOrNull() ?: return

        socket = boundSocket
        running = true
        thread = Thread({
            val buffer = ByteArray(256)
            while (running) {
                try {
                    val packet = DatagramPacket(buffer, buffer.size)
                    boundSocket.receive(packet)
                    val message = String(packet.data, 0, packet.length, Charsets.UTF_8).trim()
                    if (message == DISCOVERY_REQUEST) {
                        val payload = "$DISCOVERY_RESPONSE_PREFIX|$gamePort".toByteArray(Charsets.UTF_8)
                        val reply = DatagramPacket(payload, payload.size, packet.address, packet.port)
                        boundSocket.send(reply)
                    }
                } catch (_: SocketException) {
                    break
                } catch (_: Exception) {
                    // Keep listening on malformed datagrams.
                }
            }
        }, "SubLegends-Discovery").apply {
            isDaemon = true
            start()
        }
    }

    override fun close() {
        running = false
        runCatching { socket?.close() }
        socket = null
        thread = null
    }
}
