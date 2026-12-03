// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.tunnel

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.OsConstants
import io.nekohasekai.libbox.*
import java.net.InetSocketAddress
import java.security.KeyStore
import java.net.NetworkInterface as JavaInterface

internal class AndroidPlatform(private val service: AzinVpnService, private val excluded: Set<String>, private val probeOnly: Boolean = false, private val onDnsChanged: () -> Unit) : PlatformInterface {
    private val cm = service.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    @Volatile private var underlying: Network? = null
    @Volatile private var initialDns: String? = null
    @Volatile private var initialNetwork: Network? = null
    @Volatile private var changeReported = false
    @Volatile private var listener: InterfaceUpdateListener? = null
    @Volatile private var tun: ParcelFileDescriptor? = null
    @Volatile private var monitoring = false
    private val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build()
    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = update()
        override fun onLost(network: Network) = update()
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = update()
        override fun onLinkPropertiesChanged(network: Network, lp: android.net.LinkProperties) = update()
    }
    private fun usable(n: Network): Boolean = cm.getNetworkCapabilities(n)?.let {
        it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
    } == true && cm.getLinkProperties(n)?.interfaceName != null
    private fun choose(): Network? = cm.activeNetwork?.takeIf(::usable)
        ?: cm.allNetworks.filter(::usable).sortedByDescending { n ->
            val c = cm.getNetworkCapabilities(n) ?: return@sortedByDescending 0
            (if (c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) 4 else 0) + (if (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) 2 else 0)
        }.firstOrNull()
    fun physicalNetwork(): Network? = underlying ?: choose()
    fun dnsAddress(): String {
        val n = choose() ?: error("No underlying network")
        underlying = n
        initialNetwork = n
        return dnsFor(n)?.also { initialDns = it } ?: error("No usable network DNS")
    }
    private fun dnsFor(n: Network): String? = cm.getLinkProperties(n)?.dnsServers?.firstOrNull { !it.isLinkLocalAddress && !it.isLoopbackAddress }
        ?.hostAddress?.substringBefore('%')
    @Synchronized private fun update() {
        if (!monitoring) return
        val n = choose(); underlying = n
        if (!probeOnly) service.setUnderlyingNetworks(n?.let { arrayOf(it) })
        val name = n?.let { cm.getLinkProperties(it)?.interfaceName }
        val index = name?.let { runCatching { JavaInterface.getByName(it)?.index }.getOrNull() }
        val caps = n?.let { cm.getNetworkCapabilities(it) }
        listener?.updateDefaultInterface(name.orEmpty(), index ?: -1, caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == false, false)
        if (!probeOnly && n != null && initialDns != null && dnsFor(n) != null && (n != initialNetwork || dnsFor(n) != initialDns) && !changeReported) { changeReported = true; onDnsChanged() }
    }
    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        this.listener = listener
        monitoring = true
        try { cm.registerNetworkCallback(request, callback); update() } catch (e: Exception) { closeMonitor(); throw e }
    }
    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) = closeMonitor()
    @Synchronized private fun closeMonitor() {
        if (monitoring) { monitoring = false; runCatching { cm.unregisterNetworkCallback(callback) } }
        listener = null
    }
    @Synchronized fun closeTun() { tun?.close(); tun = null }
    fun dispose() { closeMonitor(); closeTun() }
    override fun usePlatformAutoDetectInterfaceControl() = true
    override fun autoDetectInterfaceControl(fd: Int) {
        check(probeOnly || service.protect(fd)) { "Socket protection failed" }
        val network = underlying ?: choose() ?: error("No underlying network")
        ParcelFileDescriptor.fromFd(fd).use { network.bindSocket(it.fileDescriptor) }
    }
    override fun openTun(options: TunOptions): Int {
        check(!probeOnly) { "Probe must not establish a TUN" }
        check(android.net.VpnService.prepare(service) == null) { "VPN permission missing" }
        val builder = service.Builder().setSession("Azin VPN").setMtu(options.mtu)
        fun addresses(iterator: RoutePrefixIterator) { while (iterator.hasNext()) { val p = iterator.next(); builder.addAddress(p.address(), p.prefix()) } }
        addresses(options.inet4Address); addresses(options.inet6Address)
        builder.addDnsServer("172.19.0.2") // peer address of configured /30 TUN
        // Both address families enter TUN. LAN bypass is a core routing rule, not a missing OS route.
        builder.addRoute("0.0.0.0", 0); builder.addRoute("::", 0)
        for (pkg in excluded) {
            try { builder.addDisallowedApplication(pkg) } catch (_: PackageManager.NameNotFoundException) { /* not installed/visible */ }
        }
        // libbox duplicates this fd; Android owns the original until closeTun().
        return synchronized(this) {
            check(tun == null)
            val descriptor = builder.establish() ?: error("TUN establishment failed")
            tun = descriptor
            service.setUnderlyingNetworks(underlying?.let { arrayOf(it) })
            descriptor.fd
        }
    }
    override fun getInterfaces(): NetworkInterfaceIterator {
        val interfaces = cm.allNetworks.filter(::usable).mapNotNull { n ->
            val lp = cm.getLinkProperties(n) ?: return@mapNotNull null
            val caps = cm.getNetworkCapabilities(n) ?: return@mapNotNull null
            val name = lp.interfaceName ?: return@mapNotNull null
            val iface = runCatching { JavaInterface.getByName(name) }.getOrNull() ?: return@mapNotNull null
            val flags = OsConstants.IFF_UP or OsConstants.IFF_RUNNING or
                (if (iface.isLoopback) OsConstants.IFF_LOOPBACK else 0) or (if (iface.supportsMulticast()) OsConstants.IFF_MULTICAST else 0) or (if (iface.isPointToPoint) OsConstants.IFF_POINTOPOINT else 0)
            NetworkInterface().apply {
                this.name = name; index = iface.index
                mtu = if (Build.VERSION.SDK_INT >= 29) lp.mtu.takeIf { it > 0 } ?: iface.mtu else iface.mtu
                this.flags = flags
                addresses = strings(lp.linkAddresses.map { "${it.address.hostAddress!!.substringBefore('%')}/${it.prefixLength}" })
                dnsServer = strings(lp.dnsServers.mapNotNull { it.hostAddress?.substringBefore('%') })
                type = when { caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 0; caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> 1; caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 2; else -> 3 }
                metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            }
        }.distinctBy { it.name }.iterator()
        return object : NetworkInterfaceIterator { override fun hasNext() = interfaces.hasNext(); override fun next() = interfaces.next() }
    }
    override fun localDNSTransport(): LocalDNSTransport? = null // Explicit physical DNS transport in BoxConfig.
    override fun useProcFS() = Build.VERSION.SDK_INT < 29
    override fun findConnectionOwner(ipProtocol: Int, sourceAddress: String, sourcePort: Int, destinationAddress: String, destinationPort: Int): Int {
        if (Build.VERSION.SDK_INT >= 29) {
            return cm.getConnectionOwnerUid(ipProtocol, InetSocketAddress(sourceAddress, sourcePort), InetSocketAddress(destinationAddress, destinationPort))
        }
        throw UnsupportedOperationException("Connection owner lookup requires Android 10; use procfs on older Android versions")
    }
    override fun packageNameByUid(uid: Int): String = service.packageManager.getPackagesForUid(uid)?.firstOrNull().orEmpty()
    override fun uidByPackageName(packageName: String): Int = service.packageManager.getApplicationInfo(packageName, 0).uid
    override fun underNetworkExtension() = false
    override fun includeAllNetworks() = false
    override fun readWIFIState(): WIFIState? = null // No SSID routing or location permission requested.
    override fun systemCertificates(): StringIterator {
        val ks = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        val certs = ks.aliases().toList().mapNotNull { alias -> ks.getCertificate(alias)?.encoded?.let { bytes ->
            "-----BEGIN CERTIFICATE-----\n" + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP) + "\n-----END CERTIFICATE-----\n"
        } }
        return strings(certs)
    }
    override fun clearDNSCache() { /* No platform-side DNS cache is maintained by this adapter. */ }
    override fun writeLog(message: String) { /* Do not persist native logs which may contain secrets. */ }
    override fun sendNotification(notification: io.nekohasekai.libbox.Notification) { /* No native notification-producing features are configured. */ }
    private fun strings(items: List<String>): StringIterator {
        val iterator = items.iterator()
        return object : StringIterator { override fun len() = items.size; override fun hasNext() = iterator.hasNext(); override fun next() = iterator.next() }
    }
}
