// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.data

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.azin.vpn.domain.LinkParser
import org.azin.vpn.domain.ProxyProfile
import org.azin.vpn.domain.SubscriptionUsage
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

private fun id() = UUID.randomUUID().toString()
private fun ProxyProfile.identity(): String = buildString {
    fun put(s: String) { append(s.length).append(':').append(s) }
    put(protocol.name); put(host.lowercase(java.util.Locale.ROOT)); put(port.toString()); put(credential)
    options.toSortedMap().forEach { (k,v) -> put(k); put(v) }
}
@Singleton
class ServerRepository @Inject constructor(private val db: AzinDatabase, private val secrets: SecretStore) {
    val servers = db.servers().observe()
    suspend fun importLink(raw: String): String = withContext(Dispatchers.IO) {
        val p = LinkParser.parse(raw)
        val fp = secrets.fingerprint(p.identity())
        db.withTransaction {
            val old = db.servers().find("manual", fp)
            val key = old?.id ?: id()
            db.servers().upsert(listOf(ServerEntity(key, null, "manual", fp, p.name, p.protocol.name,
                secrets.seal(p.original, "server:$key"), old?.favorite ?: false, old?.latencyMs)))
            key
        }
    }
    suspend fun profile(id: String): ProxyProfile? = withContext(Dispatchers.IO) {
        db.servers().get(id)?.let { LinkParser.parse(secrets.open(it.encryptedLink, "server:$id")) }
    }
    suspend fun favorite(id: String, favorite: Boolean) = db.servers().favorite(id, favorite)
    suspend fun latency(id: String, ms: Long?) { require(ms == null || ms >= 0); db.servers().latency(id, ms) }
    suspend fun deleteManual(id: String) = db.servers().deleteManual(id)
}
enum class RefreshResult { UPDATED, PARTIAL, FAILED, SUPERSEDED }
@Singleton
class SubscriptionRepository @Inject constructor(private val db: AzinDatabase, private val secrets: SecretStore, private val client: SubscriptionClient) {
    val subscriptions = db.subscriptions().observe()
    private val refreshLock = Mutex()
    suspend fun add(name: String, url: String): String = withContext(Dispatchers.IO) {
        require(name.isNotBlank() && name.length <= 160)
        val key = id()
        db.subscriptions().insert(SubscriptionEntity(key, name.trim(), secrets.seal(client.validatedUrl(url), "subscription:$key")))
        key
    }
    suspend fun edit(key: String, name: String, url: String) = withContext(Dispatchers.IO) {
        require(name.isNotBlank() && name.length <= 160)
        val encrypted = secrets.seal(client.validatedUrl(url), "subscription:$key")
        db.withTransaction { val old = db.subscriptions().get(key) ?: return@withTransaction
            db.subscriptions().update(old.copy(name = name.trim(), encryptedUrl = encrypted, revision = old.revision + 1,
                updatedAt = null, upload = null, download = null, total = null, expires = null, rejected = 0, error = null)) }
    }
    suspend fun url(key: String): String? = withContext(Dispatchers.IO) { db.subscriptions().get(key)?.let { secrets.open(it.encryptedUrl, "subscription:$key") } }
    suspend fun delete(key: String) = db.subscriptions().delete(key)
    suspend fun refreshAll(): List<RefreshResult> = db.subscriptions().all().map { refresh(it.id) }
    suspend fun refresh(key: String): RefreshResult = refreshLock.withLock { withContext(Dispatchers.IO) {
        val old = db.subscriptions().get(key) ?: return@withContext RefreshResult.SUPERSEDED
        try {
            val download = client.download(secrets.open(old.encryptedUrl, "subscription:$key"))
            coroutineContext.ensureActive()
            val incoming = download.content.profiles.associateBy { secrets.fingerprint(it.identity()) }
            db.withTransaction {
                val current = db.subscriptions().get(key)
                if (current == null || current.revision != old.revision) return@withTransaction RefreshResult.SUPERSEDED
                val existing = db.servers().group(key).associateBy { it.fingerprint }
                val rows = incoming.map { (fp,p) ->
                    val prior = existing[fp]; val serverId = prior?.id ?: id()
                    ServerEntity(serverId,key,key,fp,p.name,p.protocol.name,secrets.seal(p.original,"server:$serverId"),prior?.favorite ?: false,prior?.latencyMs)
                }
                db.servers().upsert(rows)
                if (download.content.rejected == 0) db.servers().delete(existing.filterKeys { it !in incoming }.values.toList())
                val u: SubscriptionUsage = download.usage
                db.subscriptions().update(current.copy(updatedAt = System.currentTimeMillis(), upload = u.upload,
                    download = u.download, total = u.total, expires = u.expiresEpochSeconds, rejected = download.content.rejected, error = null))
                if (download.content.rejected > 0) RefreshResult.PARTIAL else RefreshResult.UPDATED
            }
        } catch (e: CancellationException) { throw e }
          catch (e: Exception) {
            db.withTransaction {
                val current = db.subscriptions().get(key)
                if (current != null && current.revision == old.revision)
                    db.subscriptions().update(current.copy(error = (e as? SubscriptionFailure)?.reason ?: "local_error"))
            }
            RefreshResult.FAILED
        }
    } }
}
