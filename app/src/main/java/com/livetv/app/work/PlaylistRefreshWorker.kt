package com.livetv.app.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.livetv.app.data.EpgStore
import com.livetv.app.data.PlaylistStore
import com.livetv.app.data.Prefs
import java.util.concurrent.TimeUnit

/** Background refresh of the active playlist (daily, network-only). */
class PlaylistRefreshWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val active = PlaylistStore.getActiveSource(applicationContext)
        val url = active?.url?.takeIf { it.isNotEmpty() } ?: Prefs.getM3uUrl(applicationContext)
        if (url.isEmpty()) return Result.success()
        return try {
            PlaylistStore.downloadToFileSuspend(applicationContext, url)
            EpgStore.getInstance().reset()
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<PlaylistRefreshWorker>(24, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "playlist_refresh", ExistingPeriodicWorkPolicy.KEEP, request
            )
        }
    }
}
