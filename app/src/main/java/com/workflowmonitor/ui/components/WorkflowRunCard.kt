package com.workflowmonitor.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.workflowmonitor.data.model.WorkflowRun
import com.workflowmonitor.ui.theme.*
import com.workflowmonitor.util.LogParser

@Composable
fun WorkflowRunCard(run: WorkflowRun, onClick: () -> Unit) {
    val (label, color) = runStatusInfo(run)

    ElevatedCard(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Run #${run.runNumber}", style = MaterialTheme.typography.titleSmall)
                Surface(
                    color = color.copy(alpha = 0.15f),
                    shape = MaterialTheme.shapes.extraSmall,
                ) {
                    Text(
                        label,
                        color = color,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            run.runStartedAt?.let { started ->
                Text(
                    "🕐 ${java.time.Instant.parse(started).atZone(java.time.ZoneId.systemDefault())
                        .format(java.time.format.DateTimeFormatter.ofPattern("MMM d, HH:mm"))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (run.status == "in_progress") {
                    val elapsed = LogParser.calcElapsed(started)
                    Text(
                        "⏱ ${LogParser.formatDuration(elapsed)} elapsed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("🌿 ${run.headBranch}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("#${run.headSha.take(7)}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun runStatusInfo(run: WorkflowRun): Pair<String, Color> {
    val cs = MaterialTheme.colorScheme
    return when {
        run.status == "in_progress" -> "Running"   to cs.statusRunning
        run.status == "queued"      -> "Queued"    to cs.statusQueued
        run.conclusion == "success"   -> "Success"   to cs.statusSuccess
        run.conclusion == "failure"   -> "Failed"    to cs.statusFailed
        run.conclusion == "cancelled" -> "Cancelled" to cs.statusCancelled
        run.conclusion == "timed_out" -> "Timed Out" to cs.warning
        else -> (run.conclusion ?: run.status) to cs.onSurfaceVariant
    }
}
