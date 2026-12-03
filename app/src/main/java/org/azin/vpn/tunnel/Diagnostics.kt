// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.tunnel

import android.net.Network
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.content.Context
import java.net.URL
import java.net.Proxy
import java.net.DatagramSocket
import java.net.DatagramPacket
import java.net.InetAddress
import javax.net.ssl.HttpsURLConnection
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.SecureRandom

/** A bounded on-demand test, not a proof of the absence of DNS leaks. */
data class DiagnosticReport(val busy: Boolean = false, val completed: Boolean = false,
    val physicalHttp: Int? = null, val tunnelIranHttp: Int? = null,
    val proxyMs: Long? = null, val resolver: String? = null)
internal object Diagnostics {
    private const val IR_SITE = "https://www.bankmellat.ir/"
    fun run(context: Context, physical: Network?, proxyProbe: () -> Long?): DiagnosticReport {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val vpn = cm.activeNetwork?.takeIf { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
        return DiagnosticReport(completed = true, physicalHttp = http(physical), tunnelIranHttp = http(vpn),
            proxyMs = proxyProbe(), resolver = resolver(vpn))
    }
    private fun http(network: Network?): Int? = runCatching {
        requireNotNull(network)
        val c = network.openConnection(URL(IR_SITE), Proxy.NO_PROXY) as HttpsURLConnection
        try { c.connectTimeout = 6000; c.readTimeout = 6000; c.instanceFollowRedirects = false; c.requestMethod = "HEAD"; c.responseCode.takeIf { it in 100..599 } }
        finally { c.disconnect() }
    }.getOrNull()
    private fun resolver(network: Network?): String? = runCatching {
        requireNotNull(network)
        val id = SecureRandom().nextInt(65536)
        val request = ByteArrayOutputStream().also { bytes -> DataOutputStream(bytes).use { d ->
            d.writeShort(id); d.writeShort(0x0100); d.writeShort(1); repeat(3) { d.writeShort(0) }
            for (label in "o-o.myaddr.l.google.com".split('.')) { d.writeByte(label.length); d.writeBytes(label) }
            d.writeByte(0); d.writeShort(16); d.writeShort(1)
        } }.toByteArray()
        DatagramSocket().use { socket ->
            network.bindSocket(socket); socket.soTimeout = 6000
            socket.connect(InetAddress.getByName("172.19.0.2"), 53)
            socket.send(DatagramPacket(request, request.size)); val packet = DatagramPacket(ByteArray(4096), 4096); socket.receive(packet)
            org.azin.vpn.domain.DnsObservation.parseTxt(packet.data.copyOf(packet.length), id)
        }
    }.getOrNull()
}
