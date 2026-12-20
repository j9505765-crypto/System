package com.system.habits.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.system.habits.SystemApplication
import java.util.concurrent.TimeUnit

/**
 * Negative-balance charge checker (the V2 economy rule, unchanged).
 *
 * This lived in the old cloud package purely because it was added in the same
 * release as the GitHub backup. LevelUp is local-only from v3.2.0, so the
 * scheduler/worker moved here with the SAME unique-work name
 * ("system-balance-charges") and the same ~1-hour check interval. Enqueue uses
 * UPDATE so an existing periodic request is rebound to this worker class
 * instead of keeping a stale reference. The 24-hour charge maths itself is
 * untouched: see HabitRepository.processAutoChargesLocked (charging starts at
 * balance -1 or below, -25 every 24 hours while negative, exactly once per
 * interval, persisted across restarts, never duplicated).
 */
object BalanceChargeScheduler {
    const val WORK_NAME = "system-balance-charges"
    const val CHECK_INTERVAL_HOURS = 1L

    fun enqueuePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<BalanceChargeWorker>(CHECK_INTERVAL_HOURS, TimeUnit.HOURS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

class BalanceChargeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? SystemApplication ?: return Result.failure()
        return try {
            app.repository.processPendingScoring()
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
