// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.tunnel

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map
import org.azin.vpn.domain.*

private val Context.networkStore by preferencesDataStore("azin_network")
data class NetworkSettings(val policy: RoutingDefaults = RoutingDefaults(),
    val iranian: Set<String> = IranianApps.catalog.keys, val custom: Set<String> = emptySet()) {
    fun exclusions(own: String) = PackagePolicy.exclusions(policy.bypassIranianApps, iranian, custom, own)
}
class NetworkPreferences(private val context: Context) {
    private val mode = stringPreferencesKey("mode")
    private val iran = booleanPreferencesKey("iran_apps")
    private val lan = booleanPreferencesKey("lan")
    private val dns = stringPreferencesKey("doh")
    private val fragment = stringPreferencesKey("fragment")
    private val iranList = stringSetPreferencesKey("iran_list")
    private val customList = stringSetPreferencesKey("custom_list")
    val values = context.networkStore.data.map { p -> NetworkSettings(
        RoutingDefaults(mode = RoutingMode.entries.find { it.name == p[mode] } ?: RoutingMode.IRAN_BYPASS,
            bypassIranianApps = p[iran] ?: true, bypassLan = p[lan] ?: true,
            remoteDns = RemoteDns.entries.find { it.name == p[dns] } ?: RemoteDns.CLOUDFLARE,
            tlsFragment = TlsFragment.entries.find { it.name == p[fragment] } ?: TlsFragment.OFF),
        p[iranList] ?: IranianApps.catalog.keys,
        p[customList] ?: context.getSharedPreferences("vpn_bypass", Context.MODE_PRIVATE).getStringSet("packages", emptySet()).orEmpty().filter { it !in IranianApps.catalog && PackagePolicy.valid(it) }.toSet()) }
    suspend fun save(s: NetworkSettings) {
        require((s.iranian + s.custom).all(PackagePolicy::valid))
        require(context.packageName !in s.iranian && context.packageName !in s.custom)
        context.networkStore.edit { p ->
            p[mode] = s.policy.mode.name; p[iran] = s.policy.bypassIranianApps; p[lan] = s.policy.bypassLan
            p[dns] = s.policy.remoteDns.name; p[fragment] = s.policy.tlsFragment.name
            p[iranList] = s.iranian.toSet(); p[customList] = s.custom.toSet()
        }
    }
}
