package com.workflowmonitor.worker

import android.content.Context
import androidx.work.*
import com.workflowmonitor.data.api.GitHubRepository
import com.workflowmonitor.data.store.CredentialStore
import com.workflowmonitor.notification.NotificationHelper
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/**
 * Background worker that checks workflow status and fires notifications.
 *
 * **Not** used for live UI polling — that stays in the ViewModel.
 * This worker handles:
 * - Timeout warning (15 min before timeout)
 * - Workflow completion/failure/cancellation notification
 * - Resume monitoring after device reboot
 */
class WorkflowNotificationWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_RUN_ID = "run_id"
        const val KEY_STARTED_AT = "started_at"
        const val KEY_TIMEOUT_MINUTES = "timeout_minutes"

        private const val TAG_PREFIX = "workflow_monitor_"

        /**
         * Schedule a periodic check for a workflow run.
         * Also schedules a one-shot timeout warning.
         */
        fun schedule(
            context: Context,
            runId: Long,
            startedAt: String?,
            timeoutMinutes: Long = 3600,
        ) {
            val wm = WorkManager.getInstance(context)
            val data = workDataOf(
                KEY_RUN_ID to runId,
                KEY_STARTED_AT to (startedAt ?: ""),
                KEY_TIMEOUT_MINUTES to timeoutMinutes,
            )

            // Periodic status check — every 15 minutes
            val periodicRequest = PeriodicWorkRequestBuilder<WorkflowNotificationWorker>(
                15, TimeUnit.MINUTES,
            )
                .setInputData(data)
                .addTag("${TAG_PREFIX}periodic_$runId")
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()

            wm.enqueueUniquePeriodicWork(
                "${TAG_PREFIX}periodic_$runId",
                ExistingPeriodicWorkPolicy.KEEP,
                periodicRequest,
            )

            // One-shot timeout warning — 15 min before timeout
            if (startedAt != null && startedAt.isNotBlank()) {
                try {
                    val start = Instant.parse(startedAt)
                    val warningTime = start.plus(timeoutMinutes - 15, ChronoUnit.MINUTES)
                    val delayMs = ChronoUnit.MILLIS.between(Instant.now(), warningTime)
                        .coerceAtLeast(0)

                    if (delayMs > 0) {
                        val warningRequest = OneTimeWorkRequestBuilder<WorkflowNotificationWorker>()
                            .setInputData(
                                workDataOf(
                                    KEY_RUN_ID to runId,
                                    KEY_STARTED_AT to startedAt,
                                    KEY_TIMEOUT_MINUTES to timeoutMinutes,
                                    "is_timeout_warning" to true,
                                )
                            )
                            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                            .addTag("${TAG_PREFIX}timeout_$runId")
                            .build()

                        wm.enqueueUniqueWork(
                            "${TAG_PREFIX}timeout_$runId",
                            ExistingWorkPolicy.KEEP,
                            warningRequest,
                        )
                    }
                } catch (_: Exception) { /* invalid startedAt — skip */ }
            }
        }

        /** Cancel all scheduled workers for a given run. */
        fun cancel(context: Context, runId: Long) {
            val wm = WorkManager.getInstance(context)
            wm.cancelUniqueWork("${TAG_PREFIX}periodic_$runId")
            wm.cancelUniqueWork("${TAG_PREFIX}timeout_$runId")
        }
    }

    override suspend fun doWork(): Result {
        val runId = inputData.getLong(KEY_RUN_ID, -1L)
        if (runId == -1L) return Result.failure()

        val isTimeoutWarning = inputData.getBoolean("is_timeout_warning", false)
        val notifier = NotificationHelper(applicationContext)
        notifier.createChannel()

        if (isTimeoutWarning) {
            notifier.notifyTimeoutWarning(runId, 15)
            return Result.success()
        }

        // Periodic check: fetch run status and notify on terminal states
        return try {
            val credStore = CredentialStore(applicationContext)
            val creds = credStore.load()
            if (!creds.isConfigured) return Result.failure()

            val repo = GitHubRepository()
            val run = repo.getWorkflowRun(creds, runId)

            when {
                run.status == "completed" && run.conclusion == "success" -> {
                    notifier.notifyWorkflowCompleted(runId)
                    cancel(applicationContext, runId)
                    Result.success()
                }
                run.status == "completed" && run.conclusion == "failure" -> {
                    notifier.notifyWorkflowFailed(runId, run.conclusion)
                    cancel(applicationContext, runId)
                    Result.success()
                }
                run.status == "completed" && run.conclusion == "cancelled" -> {
                    notifier.notifyWorkflowCancelled(runId)
                    cancel(applicationContext, runId)
                    Result.success()
                }
                run.status == "completed" && run.conclusion == "timed_out" -> {
                    notifier.notifyWorkflowTimedOut(runId)
                    cancel(applicationContext, runId)
                    Result.success()
                }
                run.status == "completed" -> {
                    notifier.notifyWorkflowCompleted(runId)
                    cancel(applicationContext, runId)
                    Result.success()
                }
                else -> Result.success() // still running — periodic worker will check again
            }
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
