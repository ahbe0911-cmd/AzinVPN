// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(@PrimaryKey val id: String, val name: String, val encryptedUrl: String,
    val revision: Long = 0, val updatedAt: Long? = null, val upload: Long? = null,
    val download: Long? = null, val total: Long? = null, val expires: Long? = null,
    val rejected: Int = 0, val error: String? = null) {
    override fun toString() = "SubscriptionEntity($id)"
}
@Entity(tableName = "servers", foreignKeys = [ForeignKey(entity = SubscriptionEntity::class,
    parentColumns = ["id"], childColumns = ["subscriptionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("subscriptionId"), Index(value = ["scope", "fingerprint"], unique = true)])
data class ServerEntity(@PrimaryKey val id: String, val subscriptionId: String?, val scope: String,
    val fingerprint: String, val name: String, val protocol: String, val encryptedLink: String,
    val favorite: Boolean = false, val latencyMs: Long? = null) {
    override fun toString() = "ServerEntity($id, $protocol)"
}
@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY name COLLATE NOCASE") fun observe(): Flow<List<SubscriptionEntity>>
    @Query("SELECT * FROM subscriptions") suspend fun all(): List<SubscriptionEntity>
    @Query("SELECT * FROM subscriptions WHERE id=:id") suspend fun get(id: String): SubscriptionEntity?
    @Insert suspend fun insert(value: SubscriptionEntity)
    @Update suspend fun update(value: SubscriptionEntity)
    @Query("DELETE FROM subscriptions WHERE id=:id") suspend fun delete(id: String)
}
@Dao
interface ServerDao {
    @Query("SELECT * FROM servers ORDER BY favorite DESC, latencyMs IS NULL, latencyMs, name COLLATE NOCASE") fun observe(): Flow<List<ServerEntity>>
    @Query("SELECT * FROM servers WHERE subscriptionId=:id") suspend fun group(id: String): List<ServerEntity>
    @Query("SELECT * FROM servers WHERE id=:id") suspend fun get(id: String): ServerEntity?
    @Query("SELECT * FROM servers WHERE scope=:scope AND fingerprint=:fingerprint") suspend fun find(scope: String, fingerprint: String): ServerEntity?
    @Upsert suspend fun upsert(values: List<ServerEntity>)
    @Delete suspend fun delete(values: List<ServerEntity>)
    @Query("UPDATE servers SET favorite=:favorite WHERE id=:id") suspend fun favorite(id: String, favorite: Boolean)
    @Query("UPDATE servers SET latencyMs=:ms WHERE id=:id") suspend fun latency(id: String, ms: Long?)
    @Query("DELETE FROM servers WHERE id=:id AND subscriptionId IS NULL") suspend fun deleteManual(id: String)
}
@Database(entities = [SubscriptionEntity::class, ServerEntity::class], version = 1, exportSchema = true)
abstract class AzinDatabase : RoomDatabase() {
    abstract fun subscriptions(): SubscriptionDao
    abstract fun servers(): ServerDao
}
