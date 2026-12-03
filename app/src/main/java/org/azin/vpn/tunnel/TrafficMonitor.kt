// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.tunnel

import io.nekohasekai.libbox.*

data class TrafficSample(val up: Long, val down: Long, val upTotal: Long, val downTotal: Long, val sampledAt: Long = android.os.SystemClock.elapsedRealtime())

/** Private Unix socket, one status client. No TCP control port or persisted logs. */
internal class TrafficMonitor(private val emit: (TrafficSample?) -> Unit) {
    private var server: CommandServer? = null
    private var client: CommandClient? = null
    @Volatile private var active = false
    fun start(box: BoxService) {
        active = true
        try {
            val s = Libbox.newCommandServer(object : CommandServerHandler {
                override fun serviceReload() { throw UnsupportedOperationException("Reload disabled") }
                override fun postServiceClose() = Unit
                override fun getSystemProxyStatus() = SystemProxyStatus()
                override fun setSystemProxyEnabled(isEnabled: Boolean) { throw UnsupportedOperationException("System proxy disabled") }
            }, 0)
            server = s
            s.setService(box)
            s.start()
            val c = Libbox.newCommandClient(object : CommandClientHandler {
                override fun connected() = Unit
                override fun disconnected(message: String) { if (active) emit(null) }
                override fun clearLogs() = Unit
                override fun writeLogs(messageList: StringIterator) = Unit
                override fun writeStatus(message: StatusMessage) {
                    if (active) emit(if (message.trafficAvailable) TrafficSample(message.uplink.coerceAtLeast(0), message.downlink.coerceAtLeast(0), message.uplinkTotal.coerceAtLeast(0), message.downlinkTotal.coerceAtLeast(0)) else null)
                }
                override fun writeGroups(message: OutboundGroupIterator) = Unit
                override fun initializeClashMode(modeList: StringIterator, currentMode: String) = Unit
                override fun updateClashMode(newMode: String) = Unit
                override fun writeConnections(message: Connections) = Unit
            }, CommandClientOptions().apply { command = Libbox.CommandStatus; statusInterval = 1_000_000_000L })
            client = c
            c.connect()
        } catch (_: Exception) { close() } catch (_: LinkageError) { close() }
    }
    fun close() {
        active = false
        runCatching { client?.disconnect() }; client = null
        runCatching { server?.close() }; server = null
        emit(null)
    }
}
