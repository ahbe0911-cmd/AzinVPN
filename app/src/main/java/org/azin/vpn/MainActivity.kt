package org.azin.vpn

import android.app.Activity
import android.net.VpnService
import android.os.Bundle
import android.view.WindowManager
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import javax.inject.Inject
import org.azin.vpn.data.RefreshScheduler
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import dagger.hilt.android.AndroidEntryPoint
import org.azin.vpn.tunnel.AzinVpnService
import org.azin.vpn.ui.AzinApp

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var refreshScheduler: RefreshScheduler
    private val model: FoundationViewModel by viewModels()
    private var requestedServer: String? = null
    private var requestedBatch = false
    private val qr = registerForActivityResult(ScanContract()) { result -> result.contents?.let { model.importLink(it) } }
    private val vpnPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val id = requestedServer; requestedServer = null
        val batch = requestedBatch; requestedBatch = false
        if (result.resultCode == Activity.RESULT_OK) { if (batch) AzinVpnService.testAll(this) else if (id != null) AzinVpnService.connect(this, id) }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedServer = savedInstanceState?.getString("requestedServer")
        requestedBatch = savedInstanceState?.getBoolean("requestedBatch") ?: false
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        lifecycleScope.launch { refreshScheduler.onAppOpen(); org.azin.vpn.update.ReleaseUpdates(applicationContext).schedule() }
        setContent { AzinApp(model, ::requestConnection, ::requestBatch, { AzinVpnService.disconnect(this) }, { AzinVpnService.test(this) }, { qr.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt(getString(R.string.ui_scan)).setBeepEnabled(false).setOrientationLocked(false)) }, { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(it)) }) }
    }
    override fun onSaveInstanceState(outState: Bundle) { outState.putString("requestedServer", requestedServer); outState.putBoolean("requestedBatch", requestedBatch); super.onSaveInstanceState(outState) }
    private fun requestBatch() {
        val permission = VpnService.prepare(this)
        if (permission == null) AzinVpnService.testAll(this)
        else { requestedBatch = true; requestedServer = null; vpnPermission.launch(permission) }
    }
    private fun requestConnection(id: String) {
        requestedBatch = false
        val permission = VpnService.prepare(this)
        if (permission == null) AzinVpnService.connect(this, id)
        else { requestedServer = id; vpnPermission.launch(permission) }
    }
}
