package id.hpdealfinder.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import id.hpdealfinder.data.PromoRepository
import id.hpdealfinder.data.ai.FreeAiRouter
import id.hpdealfinder.data.ai.LocalTransformersEngine
import id.hpdealfinder.data.local.AppDatabase
import id.hpdealfinder.data.local.UserPrefsRepository
import id.hpdealfinder.data.scraper.ThreadsScraperService
import java.util.concurrent.TimeUnit

class PromoSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = AppDatabase.getInstance(applicationContext)
        val prefs = UserPrefsRepository(applicationContext)
        val localEngine = LocalTransformersEngine.getInstance(applicationContext)
        val router = FreeAiRouter()
        val scraper = ThreadsScraperService(applicationContext)
        val repo = PromoRepository(db.promoDao(), prefs, localEngine, router, scraper)

        repo.purgeExpiredRecords()
        val syncResult = repo.syncFromThreads(searchKeyword = null) {}
        return if (syncResult.isSuccess) Result.success() else Result.retry()
    }

    companion object {
        private const val WORK_NAME = "mallhunt_periodic_threads_sync"

        fun schedule(context: Context, enabled: Boolean, intervalHours: Int) {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val safeHours = intervalHours.coerceAtLeast(1).toLong()
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<PromoSyncWorker>(safeHours, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
