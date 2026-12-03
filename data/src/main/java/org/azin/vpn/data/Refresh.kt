// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.hilt.work.HiltWorker
import androidx.work.*
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settings by preferencesDataStore("azin_settings")
@Singleton
class RefreshPreferences @Inject constructor(@ApplicationContext private val context: Context) {
    private val interval = longPreferencesKey("refresh_minutes")
    private val onOpen = booleanPreferencesKey("refresh_on_open")
    val minutes = context.settings.data.map { it[interval] ?: 360L }
    val refreshOnOpen = context.settings.data.map { it[onOpen] ?: true }
    suspend fun update(minutes: Long, onOpen: Boolean) {
        require(minutes == 0L || minutes in 15L..10080L)
        context.settings.edit { it[interval] = minutes; it[this.onOpen] = onOpen }
    }
}
@HiltWorker
class SubscriptionRefreshWorker @AssistedInject constructor(@Assisted context: Context,
    @Assisted params: WorkerParameters, private val subscriptions: SubscriptionRepository) : CoroutineWorker(context,params) {
    override suspend fun doWork(): Result {
        val results = subscriptions.refreshAll()
        return if (RefreshResult.FAILED in results && runAttemptCount < 3) Result.retry() else Result.success()
    }
}
@Singleton
class RefreshScheduler @Inject constructor(@ApplicationContext private val context: Context, private val prefs: RefreshPreferences) {
    private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    suspend fun syncSchedule() {
        val minutes = prefs.minutes.first()
        val wm = WorkManager.getInstance(context)
        if (minutes == 0L) wm.cancelUniqueWork("subscription_periodic")
        else wm.enqueueUniquePeriodicWork("subscription_periodic", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<SubscriptionRefreshWorker>(minutes,TimeUnit.MINUTES).setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build())
    }
    suspend fun onAppOpen() {
        syncSchedule()
        if (prefs.refreshOnOpen.first()) WorkManager.getInstance(context).enqueueUniqueWork("subscription_open", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<SubscriptionRefreshWorker>().setConstraints(constraints).build())
    }
    suspend fun configure(minutes: Long, onOpen: Boolean) { prefs.update(minutes, onOpen); syncSchedule() }
}
