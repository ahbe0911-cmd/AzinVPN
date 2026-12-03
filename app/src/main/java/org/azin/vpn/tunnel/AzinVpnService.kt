// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.tunnel

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import io.nekohasekai.libbox.BoxService
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.SetupOptions
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.channels.Channel
import org.azin.vpn.MainActivity
import org.azin.vpn.R
import org.azin.vpn.data.ServerRepository
import org.azin.vpn.domain.BoxConfig
import org.azin.vpn.domain.RoutingDefaults
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.UUID
import okhttp3.*
import java.util.concurrent.TimeUnit
import javax.inject.Inject

sealed interface TunnelState {
    data object Idle : TunnelState
    data object Starting : TunnelState
    data class Testing(val completed: Int, val total: Int) : TunnelState
    data class Running(val serverId: String, val startedAt: Long, val proxyLatencyMs: Long?) : TunnelState
    data object Stopping : TunnelState
    data class Failed(val code: String) : TunnelState
}

@AndroidEntryPoint
class AzinVpnService : VpnService() {
    @Inject lateinit var repository: ServerRepository
    @Inject lateinit var uiPreferences: org.azin.vpn.ui.UiPreferences
    private val resumePrefs by lazy { getSharedPreferences("vpn_resume", Context.MODE_PRIVATE) }
    @Volatile private var stopRequested = false
    private var retryJob: Job? = null
    private var retryCount = 0
    private var desiredId: String? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private sealed interface Command { data class Start(val id: String) : Command; data object Stop : Command; data object Probe : Command; data object Diagnose : Command; data object Resume : Command; data object Batch : Command; data class Reconnect(val id: String, val generation: Long) : Command }
    private val commands = Channel<Command>(Channel.UNLIMITED)
    private var core: BoxService? = null
    private var monitor: TrafficMonitor? = null
    @Volatile private var platform: AndroidPlatform? = null
    private var endpoint: ProbeEndpoint? = null
    private var diagnosticJob: Job? = null
    private var probeJob: Job? = null
    private var generation = 0L
    @Volatile private var revoked = false
    private val notificationManager by lazy { getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager }
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 26) notificationManager.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.vpn_channel), NotificationManager.IMPORTANCE_LOW))
        scope.launch {
            try {
                for (command in commands) when (command) {
                    is Command.Start -> { if (!stopRequested) { desiredId = command.id; retryCount = 0; connect(command.id) } }
                    Command.Resume -> if (!stopRequested && mutableState.value !is TunnelState.Testing) {
                        try {
                            val id = resumePrefs.getString("last_id", null) ?: uiPreferences.values.first().selected
                            if (id == null) fail("no_saved_profile") else { desiredId = id; connect(id) }
                        } catch (e: CancellationException) { throw e } catch (_: Exception) { fail("resume_failed") }
                    }
                    Command.Batch -> { if (!stopRequested) batch() else finish(); break }
                    Command.Probe -> probe()
                    Command.Diagnose -> diagnose()
                    is Command.Reconnect -> if (!stopRequested && desiredId == command.id && generation == command.generation) connect(command.id, true)
                    Command.Stop -> { desiredId = null; retryJob?.cancel(); shutdown(); mutableState.value = TunnelState.Idle; finish(); break }
                }
            } finally { closeEngine() }
        }
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            null, VpnService.SERVICE_INTERFACE -> {
                if (mutableState.value is TunnelState.Running || mutableState.value is TunnelState.Starting || mutableState.value is TunnelState.Testing) return START_STICKY
                if (VpnService.prepare(this) != null) { stopSelf(); return START_NOT_STICKY }
                startForeground(NOTIFICATION, notification(getString(R.string.vpn_starting)))
                mutableState.value = TunnelState.Starting
                commands.trySend(Command.Resume)
            }
            BATCH -> {
                if (mutableState.value !is TunnelState.Idle && mutableState.value !is TunnelState.Failed) return START_STICKY
                if (VpnService.prepare(this) != null || isAlwaysOnMode()) {
                    startForeground(NOTIFICATION, notification(getString(R.string.vpn_starting)))
                    mutableState.value = TunnelState.Failed("batch_not_allowed"); finish(); return START_NOT_STICKY
                }
                startForeground(NOTIFICATION, notification(getString(R.string.vpn_batch)))
                mutableState.value = TunnelState.Testing(0, 0)
                commands.trySend(Command.Batch)
            }
            START -> {
                if (mutableState.value is TunnelState.Testing) return START_NOT_STICKY
                val id = intent.getStringExtra(EXTRA_ID)
                if (id.isNullOrBlank() || VpnService.prepare(this) != null) { stopSelf(); return START_NOT_STICKY }
                if ((mutableState.value as? TunnelState.Running)?.serverId == id) return START_STICKY
                // Foreground immediately; loading core/rules can take time.
                startForeground(NOTIFICATION, notification(getString(R.string.vpn_starting)))
                if (mutableState.value is TunnelState.Idle || mutableState.value is TunnelState.Failed) mutableState.value = TunnelState.Starting
                commands.trySend(Command.Start(id))
            }
            STOP -> { stopRequested = true; commands.trySend(Command.Stop) }
            PROBE -> commands.trySend(Command.Probe)
            DIAGNOSE -> commands.trySend(Command.Diagnose)
            else -> stopSelf()
        }
        return if (intent?.action == BATCH || intent?.action == STOP || mutableState.value is TunnelState.Testing) START_NOT_STICKY else START_STICKY
    }
    private fun isAlwaysOnMode() = Build.VERSION.SDK_INT >= 29 && isAlwaysOn
    private suspend fun connect(id: String, force: Boolean = false) {
        if (!force && (mutableState.value as? TunnelState.Running)?.serverId == id) return
        retryJob?.cancel(); retryJob = null
        val currentGeneration = ++generation
        closeEngine()
        if (stopRequested) return
        mutableState.value = TunnelState.Starting
        notificationManager.notify(NOTIFICATION, notification(getString(R.string.vpn_starting)))
        try {
            check(!revoked && VpnService.prepare(this) == null)
            val profile = repository.profile(id) ?: run { fail("no_saved_profile"); return }
            resumePrefs.edit().putString("last_id", id).apply()
            uiPreferences.select(id)
            val settings = NetworkPreferences(applicationContext).values.first()
            val policy = settings.policy
            val bridge = AndroidPlatform(this, settings.exclusions(packageName)) { commands.trySend(Command.Reconnect(id, currentGeneration)) }
            platform = bridge
            val localDns = bridge.dnsAddress()
            val work = File(filesDir, "sing-box").apply { mkdirs() }
            val temp = File(cacheDir, "sing-box").apply { mkdirs() }
            Libbox.setup(SetupOptions().apply { basePath = filesDir.absolutePath; workingPath = work.absolutePath; tempPath = temp.absolutePath; fixAndroidStack = true })
            val probe = ProbeEndpoint(ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }, UUID.randomUUID().toString(), UUID.randomUUID().toString())
            val config = BoxConfig.create(profile, policy, localDns, File(work, "rules.db").absolutePath, probe.port, probe.username, probe.password)
            Libbox.checkConfig(config)
            val box = Libbox.newService(config, bridge)
            core = box
            box.start()
            check(!revoked && VpnService.prepare(this) == null)
            if (stopRequested) { closeEngine(); return }
            endpoint = probe
            retryCount = 0
            mutableState.value = TunnelState.Running(id, SystemClock.elapsedRealtime(), null)
            notificationManager.notify(NOTIFICATION, notification(getString(R.string.vpn_running)))
            monitor = TrafficMonitor { mutableTraffic.value = it }.also { it.start(box) }
            // Actual HTTPS request via authenticated loopback proxy. It is not ICMP or a fabricated ping.
            probe()
        } catch (e: CancellationException) { throw e }
        catch (_: LinkageError) { fail("native_core_unavailable") }
        catch (_: Exception) {
            closeEngine()
            if (!stopRequested && !revoked && desiredId == id && retryCount < 5) {
                val delayMs = org.azin.vpn.domain.ReconnectPolicy.delayMillis(retryCount++)
                mutableState.value = TunnelState.Starting
                retryJob = scope.launch { delay(delayMs); commands.trySend(Command.Reconnect(id, currentGeneration)) }
            } else fail("connection_failed")
        }
    }
    private suspend fun batch() {
        if (mutableState.value is TunnelState.Running || stopRequested) { finish(); return }
        desiredId = null
        try {
            val ids = repository.servers.first().map { it.id }
            mutableState.value = TunnelState.Testing(0, ids.size)
            val settings = NetworkPreferences(applicationContext).values.first()
            val work = File(filesDir, "sing-box").apply { mkdirs() }
            val temp = File(cacheDir, "sing-box").apply { mkdirs() }
            Libbox.setup(SetupOptions().apply { basePath = filesDir.absolutePath; workingPath = work.absolutePath; tempPath = temp.absolutePath; fixAndroidStack = true })
            for ((index, id) in ids.withIndex()) {
                if (stopRequested || revoked) break
                var sample: Long? = null
                try {
                    val profile = repository.profile(id) ?: error("Profile removed")
                    val bridge = AndroidPlatform(this, emptySet(), probeOnly = true) {}
                    platform = bridge
                    val dns = bridge.dnsAddress()
                    val probe = ProbeEndpoint(ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }, UUID.randomUUID().toString(), UUID.randomUUID().toString())
                    val config = BoxConfig.probeOnly(profile, settings.policy, dns, probe.port, probe.username, probe.password)
                    Libbox.checkConfig(config)
                    val box = Libbox.newService(config, bridge); core = box; box.start()
                    sample = probe.measure()
                } catch (e: CancellationException) { throw e }
                  catch (_: Exception) { }
                finally { closeEngine() }
                repository.latency(id, sample)
                mutableState.value = TunnelState.Testing(index + 1, ids.size)
            }
            mutableState.value = TunnelState.Idle
        } catch (e: CancellationException) { throw e }
          catch (_: LinkageError) { mutableState.value = TunnelState.Failed("native_core_unavailable") }
          catch (_: Exception) { mutableState.value = TunnelState.Failed("batch_failed") }
        finally { closeEngine(); finish() }
    }
    private fun probe() {
        val running = mutableState.value as? TunnelState.Running ?: return
        val proxy = endpoint ?: return
        if (probeJob?.isActive == true) return
        probeJob = scope.launch {
            val ms = proxy.measure()
            ensureActive()
            try { repository.latency(running.serverId, ms) } catch (e: CancellationException) { throw e } catch (_: Exception) { }
            mutableState.compareAndSet(running, running.copy(proxyLatencyMs = ms))
        }
    }
    private fun diagnose() {
        val current = mutableState.value as? TunnelState.Running ?: return
        val proxy = endpoint ?: return
        val bridge = platform ?: return
        if (diagnosticJob?.isActive == true) return
        mutableDiagnostics.value = DiagnosticReport(busy = true)
        diagnosticJob = scope.launch {
            val result = Diagnostics.run(applicationContext, bridge.physicalNetwork(), proxy::measure)
            if ((mutableState.value as? TunnelState.Running)?.startedAt == current.startedAt) mutableDiagnostics.value = result
        }
    }
    private fun fail(code: String) { desiredId = null; retryJob?.cancel(); closeEngine(); mutableState.value = TunnelState.Failed(code); finish() }
    private fun closeEngine() {
        probeJob?.cancel(); probeJob = null
        diagnosticJob?.cancel(); diagnosticJob = null
        mutableDiagnostics.value = DiagnosticReport()
        mutableTraffic.value = null
        endpoint = null
        monitor?.close(); monitor = null
        val box = core; core = null
        runCatching { box?.close() }
        val bridge = platform; platform = null
        runCatching { bridge?.dispose() }
    }
    private fun shutdown() { mutableState.value = TunnelState.Stopping; closeEngine() }
    private fun finish() { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
    override fun onRevoke() { stopRequested = true; revoked = true; runCatching { platform?.closeTun() }; commands.trySend(Command.Stop); super.onRevoke() }
    override fun onDestroy() {
        stopRequested = true; revoked = true
        commands.close()
        scope.cancel()
        runCatching { platform?.closeTun() }
        if (mutableState.value !is TunnelState.Failed) mutableState.value = TunnelState.Idle
        super.onDestroy()
    }
    private fun notification(message: String): android.app.Notification {
        val stop = PendingIntent.getService(this, 1, Intent(this, AzinVpnService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_azin).setContentTitle(getString(R.string.app_name)).setContentText(message)
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open).addAction(0, getString(R.string.vpn_disconnect), stop).build()
    }
    companion object {
        private const val START = "org.azin.vpn.START"; private const val STOP = "org.azin.vpn.STOP"; private const val PROBE = "org.azin.vpn.PROBE"
        private const val BATCH = "org.azin.vpn.BATCH"
        fun testAll(context: Context) = ContextCompat.startForegroundService(context, Intent(context, AzinVpnService::class.java).setAction(BATCH))
        private const val DIAGNOSE = "org.azin.vpn.DIAGNOSE"
        private val mutableDiagnostics = MutableStateFlow(DiagnosticReport())
        val diagnostics = mutableDiagnostics.asStateFlow()
        fun diagnose(context: Context) { context.startService(Intent(context, AzinVpnService::class.java).setAction(DIAGNOSE)) }
        private const val EXTRA_ID = "server_id"; private const val CHANNEL = "vpn_connection"; private const val NOTIFICATION = 30
        private val mutableState = MutableStateFlow<TunnelState>(TunnelState.Idle)
        val state = mutableState.asStateFlow()
        private val mutableTraffic = MutableStateFlow<TrafficSample?>(null)
        val traffic = mutableTraffic.asStateFlow()
        fun connect(context: Context, id: String) = ContextCompat.startForegroundService(context, Intent(context, AzinVpnService::class.java).setAction(START).putExtra(EXTRA_ID, id))
        fun disconnect(context: Context) { context.startService(Intent(context, AzinVpnService::class.java).setAction(STOP)) }
        fun test(context: Context) { context.startService(Intent(context, AzinVpnService::class.java).setAction(PROBE)) }
    }
}

private data class ProbeEndpoint(val port: Int, val username: String, val password: String) {
    fun measure(): Long? = try {
        val client = OkHttpClient.Builder().proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", port)))
            .proxyAuthenticator { _, response -> if (response.request.header("Proxy-Authorization") != null) null else response.request.newBuilder().header("Proxy-Authorization", Credentials.basic(username, password)).build() }
            .callTimeout(10, TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build()
        val start = SystemClock.elapsedRealtime()
        try { client.newCall(Request.Builder().url("https://www.gstatic.com/generate_204").build()).execute().use { if (it.code == 204) SystemClock.elapsedRealtime() - start else null } }
        finally { client.connectionPool.evictAll(); client.dispatcher.executorService.shutdown() }
    } catch (_: Exception) { null }
}
