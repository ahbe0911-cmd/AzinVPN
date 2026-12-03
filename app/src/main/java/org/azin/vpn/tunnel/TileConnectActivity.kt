// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.tunnel

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.azin.vpn.MainActivity
import org.azin.vpn.data.ServerRepository
import org.azin.vpn.ui.UiPreferences
import javax.inject.Inject

/** Not exported: only the system tile's immutable PendingIntent may invoke this entry point. */
@AndroidEntryPoint
class TileConnectActivity : ComponentActivity() {
    @Inject lateinit var prefs: UiPreferences
    @Inject lateinit var repository: ServerRepository
    private var selected: String? = null
    private val permission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) selected?.let { AzinVpnService.connect(this, it) }
        finish()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selected = savedInstanceState?.getString("id")
        if (savedInstanceState != null && selected != null) return
        lifecycleScope.launch {
            val id = prefs.values.first().selected
            if (id == null || runCatching { repository.profile(id) }.getOrNull() == null) {
                startActivity(Intent(this@TileConnectActivity, MainActivity::class.java)); finish(); return@launch
            }
            selected = id
            val consent = VpnService.prepare(this@TileConnectActivity)
            if (consent == null) { AzinVpnService.connect(this@TileConnectActivity, id); finish() }
            else permission.launch(consent)
        }
    }
    override fun onSaveInstanceState(outState: Bundle) { outState.putString("id", selected); super.onSaveInstanceState(outState) }
}
