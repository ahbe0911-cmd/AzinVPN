// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.tunnel

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import org.azin.vpn.R

class AzinTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listening: Job? = null
    override fun onStartListening() {
        super.onStartListening()
        listening?.cancel()
        listening = scope.launch { AzinVpnService.state.collect { state ->
            val tile = qsTile ?: return@collect
            tile.state = when (state) {
                is TunnelState.Running -> Tile.STATE_ACTIVE
                TunnelState.Starting, TunnelState.Stopping, is TunnelState.Testing -> Tile.STATE_UNAVAILABLE
                else -> Tile.STATE_INACTIVE
            }
            tile.label = getString(R.string.app_name)
            if (Build.VERSION.SDK_INT >= 29) tile.subtitle = getString(if (state is TunnelState.Running) R.string.vpn_running else R.string.vpn_idle)
            tile.updateTile()
        } }
    }
    override fun onStopListening() { listening?.cancel(); listening = null; super.onStopListening() }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
    // The Intent overload is supported only below API 34; never invoke it on Android 14+.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun startLegacyActivity(intent: Intent) {
        if (Build.VERSION.SDK_INT < 34) startActivityAndCollapse(intent)
    }
    override fun onClick() {
        super.onClick()
        unlockAndRun {
            when (AzinVpnService.state.value) {
                is TunnelState.Running -> runCatching { AzinVpnService.disconnect(this) }
                TunnelState.Idle, is TunnelState.Failed -> {
                    val intent = Intent(this, TileConnectActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 100, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                    else startLegacyActivity(intent)
                }
                else -> Unit
            }
        }
    }
}
