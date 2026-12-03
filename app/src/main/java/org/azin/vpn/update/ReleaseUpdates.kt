// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.update

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.azin.vpn.domain.ReleaseVersion
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private val Context.releaseStore by preferencesDataStore("azin_releases")
data class UpdateSettings(val repo: String = "", val automatic: Boolean = true, val status: String = "", val version: String = "", val checked: Long = 0)
class ReleaseUpdates(private val context: Context) {
    private val repo = stringPreferencesKey("repo")
    private val automatic = booleanPreferencesKey("automatic")
    private val status = stringPreferencesKey("status")
    private val version = stringPreferencesKey("version")
    private val checked = longPreferencesKey("checked")
    val values = context.releaseStore.data.map { UpdateSettings(it[repo].orEmpty(), it[automatic] ?: true, it[status].orEmpty(), it[version].orEmpty(), it[checked] ?: 0L) }
    suspend fun configure(value: String, auto: Boolean) {
        require(value.isEmpty() || ReleaseVersion.validRepository(value))
        context.releaseStore.edit { p -> if (p[repo].orEmpty() != value) { p.remove(status); p.remove(version); p.remove(checked) }; p[repo] = value; p[automatic] = auto }
        schedule()
    }
    private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    suspend fun schedule() {
        val s = values.first(); val wm = WorkManager.getInstance(context)
        if (s.repo.isNotBlank() && s.automatic) wm.enqueueUniquePeriodicWork("release_daily", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<ReleaseWorker>(24, TimeUnit.HOURS).setConstraints(constraints).build())
        else wm.cancelUniqueWork("release_daily")
    }
    fun checkNow() { WorkManager.getInstance(context).enqueueUniqueWork("release_manual", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<ReleaseWorker>().setConstraints(constraints).build()) }
    suspend fun check(): Boolean = withContext(Dispatchers.IO) {
        val s = values.first(); if (!ReleaseVersion.validRepository(s.repo)) return@withContext true
        var result = "error"; var tag = ""
        val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).callTimeout(20, TimeUnit.SECONDS).build()
        try {
            client.newCall(Request.Builder().url("https://api.github.com/repos/${s.repo}/releases/latest")
                .header("Accept", "application/vnd.github+json").header("X-GitHub-Api-Version", "2022-11-28").header("User-Agent", "AzinVPN-update").build()).execute().use { response ->
                if (response.code == 404) result = "missing"
                else if (response.isSuccessful) {
                    val body = response.body ?: error("Missing response")
                    val source = body.source(); source.request(524289); require(source.buffer.size <= 524288)
                    val json = JSONObject(source.readUtf8()); require(!json.optBoolean("draft") && !json.optBoolean("prerelease"))
                    val release = json.getString("tag_name")
                    val local = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
                    val newer = ReleaseVersion.newer(release, local)
                    result = when (newer) { true -> "new"; false -> "current"; null -> "unsupported" }
                    if (newer != null) tag = release
                }
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { result = "error" }
        finally { client.connectionPool.evictAll(); client.dispatcher.executorService.shutdown() }
        context.releaseStore.edit { p -> if (p[repo] == s.repo) { p[status] = result; p[version] = tag; p[checked] = System.currentTimeMillis() } }
        result != "error"
    }
}
class ReleaseWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = if (ReleaseUpdates(applicationContext).check() || runAttemptCount >= 2) Result.success() else Result.retry()
}
