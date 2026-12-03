package org.azin.vpn

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import org.azin.vpn.data.*
import org.azin.vpn.tunnel.*
import org.azin.vpn.update.*
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.azin.vpn.ui.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@HiltViewModel
class FoundationViewModel @Inject constructor(private val repository: ServerRepository, private val subs: SubscriptionRepository, private val prefs: UiPreferences, private val refreshPrefs: RefreshPreferences, private val scheduler: RefreshScheduler, @ApplicationContext private val context: Context) : ViewModel() {
    val servers = repository.servers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val subscriptions = subs.subscriptions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val preferences = prefs.values.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val minutes = refreshPrefs.minutes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 360L)
    val onOpen = refreshPrefs.refreshOnOpen.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    private val networkPrefs = NetworkPreferences(context)
    private val releaseUpdates = ReleaseUpdates(context)
    val networkSettings = networkPrefs.values.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val updates = releaseUpdates.values.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val diagnostics = AzinVpnService.diagnostics
    fun saveNetwork(value: NetworkSettings) = action { check(connection.value is TunnelState.Idle || connection.value is TunnelState.Failed); networkPrefs.save(value) }
    fun configureUpdates(repo: String, auto: Boolean) = action { releaseUpdates.configure(repo, auto) }
    fun checkUpdate() = releaseUpdates.checkNow()
    fun stopBatch() { if (connection.value is TunnelState.Testing) AzinVpnService.disconnect(context) }
    fun diagnose() { if (connection.value is TunnelState.Running) AzinVpnService.diagnose(context) }
    val connection = AzinVpnService.state
    val traffic = AzinVpnService.traffic
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()
    private fun action(error: Int = R.string.ui_error, block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch { try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { _messages.emit(error) } finally { _busy.value = false } }
    }
    fun importLink(raw: String, onSuccess: () -> Unit = {}) = action(R.string.vpn_invalid) { prefs.select(repository.importLink(raw)); _messages.emit(R.string.ui_imported); onSuccess() }
    fun select(id: String) = action { prefs.select(id) }
    fun favorite(id: String, favorite: Boolean) = action { repository.favorite(id, favorite) }
    fun delete(id: String) = action { repository.deleteManual(id) }
    fun theme(value: ThemeChoice) = action { prefs.setTheme(value) }
    fun finishIntro() = action { prefs.finishIntro() }
    fun configure(minutes: Long, onOpen: Boolean) = action { scheduler.configure(minutes, onOpen) }
    fun saveSubscription(id: String?, name: String, url: String, done: () -> Unit) = action {
        val key = if (id == null) subs.add(name, url) else { subs.edit(id, name, url.ifBlank { subs.url(id) ?: error("Missing subscription") }); id }
        done(); report(subs.refresh(key))
    }
    fun refresh(id: String) = action { report(subs.refresh(id)) }
    fun refreshAll() = action { val results = subs.refreshAll(); report(when { RefreshResult.FAILED in results -> RefreshResult.FAILED; RefreshResult.PARTIAL in results -> RefreshResult.PARTIAL; else -> RefreshResult.UPDATED }) }
    fun deleteSubscription(id: String) = action { subs.delete(id) }
    private suspend fun report(result: RefreshResult) { _messages.emit(when(result) { RefreshResult.UPDATED -> R.string.ui_refreshed; RefreshResult.PARTIAL -> R.string.ui_partial; RefreshResult.FAILED -> R.string.ui_refresh_failed; RefreshResult.SUPERSEDED -> R.string.ui_error }) }
}
