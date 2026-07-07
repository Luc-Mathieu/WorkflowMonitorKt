package com.workflowmonitor.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Centralised notification helper for workflow lifecycle events.
 * All notifications use a single channel and are keyed by runId for stacking.
 */
class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "workflow_events"
        private const val CHANNEL_NAME = "Workflow Events"
        private const val CHANNEL_DESC = "Notifications for workflow status changes"
    }

    /** Must be called once on app launch (idempotent). */
    fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = CHANNEL_DESC
            enableVibration(true)
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    fun notifyWorkflowStarted(runId: Long) = post(
        runId, "Workflow Started", "Run #$runId has been queued."
    )

    fun notifyWorkflowReady(runId: Long) = post(
        runId, "🟢 RDP Ready!", "Credentials are available for Run #$runId."
    )

    fun notifyWorkflowFailed(runId: Long, conclusion: String) = post(
        runId, "❌ Workflow Failed", "Run #$runId finished with conclusion: $conclusion."
    )

    fun notifyWorkflowCancelled(runId: Long) = post(
        runId, "⚪ Workflow Cancelled", "Run #$runId was cancelled."
    )

    fun notifyWorkflowTimedOut(runId: Long) = post(
        runId, "⏰ Workflow Timed Out", "Run #$runId exceeded its timeout."
    )

    fun notifyTimeoutWarning(runId: Long, minutesLeft: Int) = post(
        runId, "⚠️ Timeout Warning", "Run #$runId has only $minutesLeft minutes remaining."
    )

    fun notifyWorkflowCompleted(runId: Long) = post(
        runId, "✅ Workflow Completed", "Run #$runId completed successfully."
    )

    // ── Internal ──────────────────────────────────────────────────────────────

    private fun post(runId: Long, title: String, text: String) {
        if (!hasPermission()) return

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(runId.toInt(), notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime — silently ignore
        }
    }

    private fun hasPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }
}
