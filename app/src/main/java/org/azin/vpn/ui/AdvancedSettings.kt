// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.azin.vpn.FoundationViewModel
import org.azin.vpn.R
import org.azin.vpn.domain.*
import org.azin.vpn.tunnel.*

@Composable internal fun AdvancedSettings(model: FoundationViewModel, busy: Boolean) {
    val settings by model.networkSettings.collectAsStateWithLifecycle()
    val connection by model.connection.collectAsStateWithLifecycle()
    val diagnostics by model.diagnostics.collectAsStateWithLifecycle()
    val updates by model.updates.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val editable = !busy && (connection is TunnelState.Idle || connection is TunnelState.Failed)
    var appDialog by remember { mutableStateOf(false) }
    var diagnosticsDialog by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.p5_network), style = MaterialTheme.typography.titleLarge)
        if (settings == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        settings?.let { s ->
            val p = s.policy
            Text(stringResource(R.string.p5_reconnect_note), style = MaterialTheme.typography.bodySmall)
            Choice(stringResource(R.string.routing_title), p.mode, RoutingMode.entries, editable,
                { stringResource(if (it == RoutingMode.IRAN_BYPASS) R.string.p5_iran else R.string.p5_global) }) { model.saveNetwork(s.copy(policy = p.copy(mode = it))) }
            SettingSwitch(R.string.iran_apps, p.bypassIranianApps, editable) { model.saveNetwork(s.copy(policy = p.copy(bypassIranianApps = it))) }
            OutlinedButton(onClick = { appDialog = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.p5_apps, s.exclusions(context.packageName).size)) }
            SettingSwitch(R.string.lan, p.bypassLan, editable) { model.saveNetwork(s.copy(policy = p.copy(bypassLan = it))) }
            Choice(stringResource(R.string.p5_dns), p.remoteDns, RemoteDns.entries, editable, { "${it.name} · ${it.address}" }) { model.saveNetwork(s.copy(policy = p.copy(remoteDns = it))) }
            Text(stringResource(R.string.p5_dns_note), style = MaterialTheme.typography.bodySmall)
            Choice(stringResource(R.string.p5_fragment), p.tlsFragment, TlsFragment.entries, editable,
                { stringResource(when(it) { TlsFragment.OFF -> R.string.disabled; TlsFragment.RECORD -> R.string.p5_record; TlsFragment.TCP -> R.string.p5_tcp }) }) { model.saveNetwork(s.copy(policy = p.copy(tlsFragment = it))) }
            Text(stringResource(R.string.p5_fragment_note), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.p5_rules_note), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.p5_bank_note), style = MaterialTheme.typography.bodySmall)
        }
    } }
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.p5_diag), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.p5_diag_note), style = MaterialTheme.typography.bodySmall)
        Button(onClick = { diagnosticsDialog = true; model.diagnose() }, enabled = connection is TunnelState.Running && !diagnostics.busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.p5_run)) }
        if (diagnostics.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (diagnostics.completed) OutlinedButton(onClick = { diagnosticsDialog = true }) { Text(stringResource(R.string.p5_results)) }
    } }
    updates?.let { u ->
        var repo by remember(u.repo) { mutableStateOf(u.repo) }
        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.p5_update), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.p5_update_note), style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(repo, { repo = it.take(140) }, label = { Text(stringResource(R.string.p5_repo)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), isError = repo.isNotBlank() && !ReleaseVersion.validRepository(repo.trim()))
            Button(onClick = { model.configureUpdates(repo.trim(), u.automatic) }, enabled = !busy && (repo.isBlank() || ReleaseVersion.validRepository(repo.trim())), modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.ui_save)) }
            SettingSwitch(R.string.p5_auto_update, u.automatic, !busy) { model.configureUpdates(u.repo, it) }
            OutlinedButton(onClick = model::checkUpdate, enabled = u.repo.isNotBlank() && repo.trim() == u.repo, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.p5_check)) }
            if (u.checked > 0) { Text(stringResource(when(u.status) { "new" -> R.string.p5_new; "current" -> R.string.p5_current; "missing" -> R.string.p5_missing; "unsupported" -> R.string.p5_unsupported; else -> R.string.p5_update_error }) + if(u.version.isNotBlank()) " · ${u.version}" else "")
                Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(u.checked)), style = MaterialTheme.typography.bodySmall)
            }
            if (u.status == "new" && ReleaseVersion.validRepository(u.repo)) TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${u.repo}/releases/latest"))) } }) { Text(stringResource(R.string.p5_release_page)) }
        } }
    }
    if (appDialog && settings != null) AppsDialog(settings!!, editable, { appDialog = false }, { model.saveNetwork(it); appDialog = false })
    if (diagnosticsDialog) AlertDialog(onDismissRequest = { diagnosticsDialog = false }, title = { Text(stringResource(R.string.p5_diag)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (diagnostics.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (diagnostics.completed) {
                ResultLine(R.string.p5_physical, diagnostics.physicalHttp?.let { "HTTP $it" })
                ResultLine(R.string.p5_tunnel_iran, diagnostics.tunnelIranHttp?.let { "HTTP $it" })
                ResultLine(R.string.p5_proxy, diagnostics.proxyMs?.let { "$it ms" })
                ResultLine(R.string.p5_resolver, diagnostics.resolver)
            }
            Text(stringResource(R.string.p5_leak_note), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.dnsleaktest.com/"))) } }) { Text(stringResource(R.string.p5_external_dns)) }
        }
    }, confirmButton = { TextButton(onClick = { diagnosticsDialog = false }) { Text(stringResource(android.R.string.ok)) } })
}
@Composable private fun ResultLine(label: Int, result: String?) { Text(stringResource(label), style = MaterialTheme.typography.labelLarge); Text(result ?: stringResource(R.string.p5_unavailable), color = if (result == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
@Composable private fun SettingSwitch(label: Int, value: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(stringResource(label), modifier = Modifier.weight(1f)); Switch(value, change, enabled = enabled) }
}
@Composable private fun <T> Choice(label: String, selected: T, options: List<T>, enabled: Boolean, title: @Composable (T) -> String, change: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Text(label, style = MaterialTheme.typography.labelLarge)
    Box { OutlinedButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text(title(selected)) }
        DropdownMenu(open, { open = false }) { options.forEach { option -> DropdownMenuItem(text = { Text(title(option)) }, onClick = { open = false; change(option) }) } }
    }
}
private data class AppChoice(val id: String, val label: String, val seed: Boolean)
@Composable private fun AppsDialog(settings: NetworkSettings, editable: Boolean, dismiss: () -> Unit, save: (NetworkSettings) -> Unit) {
    val context = LocalContext.current
    var iran by remember(settings) { mutableStateOf(settings.iranian) }
    var custom by remember(settings) { mutableStateOf(settings.custom) }
    var search by remember { mutableStateOf("") }
    var manual by remember { mutableStateOf("") }
    val installed by produceState<Map<String, String>>(emptyMap(), context) {
        value = withContext(Dispatchers.IO) { runCatching {
            val pm = context.packageManager
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).associate { it.activityInfo.packageName to it.loadLabel(pm).toString() }
        }.getOrDefault(emptyMap()) }
    }
    val rows = (IranianApps.catalog.keys + installed.keys + iran + custom).filter { it != context.packageName }.distinct().map { id -> AppChoice(id, installed[id] ?: IranianApps.catalog[id] ?: id, id in IranianApps.catalog || id in iran) }.sortedWith(compareByDescending<AppChoice> { it.seed }.thenBy { it.label.lowercase() }).filter { it.id.contains(search, true) || it.label.contains(search, true) }
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.p5_app_title)) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.p5_app_note), style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(search, { search = it }, label = { Text(stringResource(R.string.p5_search)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            LazyColumn(Modifier.heightIn(max = 300.dp).fillMaxWidth()) { items(rows, key = { it.id }) { row ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(if (row.seed) row.id in iran else row.id in custom, { checked ->
                        if (row.seed) { iran = if (checked) iran + row.id else iran - row.id; custom = custom - row.id }
                        else custom = if (checked) custom + row.id else custom - row.id
                    }, enabled = editable)
                    Column(Modifier.weight(1f)) { Text(row.label, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(row.id, style = MaterialTheme.typography.labelSmall); if(row.seed) Text(stringResource(R.string.p5_catalog), style = MaterialTheme.typography.labelSmall) }
                }
            } }
            OutlinedTextField(manual, { manual = it.take(255) }, label = { Text(stringResource(R.string.p5_package)) }, singleLine = true, enabled = editable, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { val id = manual.trim(); if (id in IranianApps.catalog) iran = iran + id else custom = custom + id; manual = "" }, enabled = editable && PackagePolicy.valid(manual.trim()) && manual.trim() != context.packageName) { Text(stringResource(R.string.p5_add)) }
                TextButton(onClick = { iran = IranianApps.catalog.keys; custom = emptySet() }, enabled = editable) { Text(stringResource(R.string.p5_reset)) }
            }
        }
    }, confirmButton = { TextButton(onClick = { save(settings.copy(iranian = iran, custom = custom)) }, enabled = editable) { Text(stringResource(R.string.ui_save)) } }, dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.ui_cancel)) } })
}
