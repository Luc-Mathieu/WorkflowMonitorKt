package com.workflowmonitor.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.workflowmonitor.data.model.DevModeData
import com.workflowmonitor.ui.components.CredentialsCard
import com.workflowmonitor.ui.components.CountdownTimerCard
import com.workflowmonitor.util.LogParser
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RunDetailScreen(
    runId: Long,
    workflowId: Long,
    onBack: () -> Unit,
    vm: RunDetailViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(runId) { vm.load(runId) }

    var showCancelDialog by remember { mutableStateOf(false) }
    var showRerunDialog  by remember { mutableStateOf(false) }

    // ── Dialogs ───────────────────────────────────────────────────────────────
    if (state.error != null) {
        AlertDialog(
            onDismissRequest = vm::clearMessages,
            title = { Text("Error") },
            text  = { Text(state.error ?: "") },
            confirmButton = { TextButton(onClick = vm::clearMessages) { Text("OK") } },
        )
    }
    if (state.actionSuccess != null) {
        AlertDialog(
            onDismissRequest = vm::clearMessages,
            title = { Text("Success") },
            text  = { Text(state.actionSuccess ?: "") },
            confirmButton = { TextButton(onClick = { vm.clearMessages(); onBack() }) { Text("OK") } },
        )
    }
    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("Cancel Run") },
            text  = { Text("Are you sure you want to cancel this workflow run?") },
            confirmButton = {
                TextButton(onClick = { showCancelDialog = false; vm.cancelRun(runId) }) {
                    Text("Cancel Run", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showCancelDialog = false }) { Text("No") } },
        )
    }
    if (showRerunDialog) {
        AlertDialog(
            onDismissRequest = { showRerunDialog = false },
            title = { Text("Trigger New Run") },
            text  = { Text("This will trigger a new workflow dispatch run. Continue?") },
            confirmButton = {
                TextButton(onClick = { showRerunDialog = false; vm.triggerNewRun(workflowId) }) { Text("Trigger") }
            },
            dismissButton = { TextButton(onClick = { showRerunDialog = false }) { Text("Cancel") } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Run #${state.run?.runNumber ?: "…"}") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    // Developer mode toggle
                    IconButton(onClick = vm::toggleDeveloperMode) {
                        Icon(
                            if (state.developerModeEnabled) Icons.Default.BugReport else Icons.Default.Code,
                            contentDescription = "Toggle Developer Mode",
                            tint = if (state.developerModeEnabled) MaterialTheme.colorScheme.primary
                                   else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // Refresh button
                    IconButton(
                        onClick  = { vm.refresh(runId) },
                        enabled  = !state.refreshing && !state.loading,
                    ) {
                        if (state.refreshing) {
                            CircularProgressIndicator(
                                modifier    = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color       = MaterialTheme.colorScheme.onSurface,
                            )
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                        }
                    }
                },
            )
        }
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Spacer(Modifier.height(4.dp))

                val run = state.run
                if (run != null) {

                    // ── Timing card ───────────────────────────────────────────
                    ElevatedCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("⏱ Timing", style = MaterialTheme.typography.titleSmall)
                            val started = run.runStartedAt
                            if (started != null) {
                                val formatted = Instant.parse(started)
                                    .atZone(ZoneId.systemDefault())
                                    .format(DateTimeFormatter.ofPattern("MMM d, yyyy HH:mm:ss"))
                                InfoRow("Started", formatted)
                                InfoRow("Elapsed",   LogParser.formatDuration(LogParser.calcElapsed(started)))
                                val remaining = LogParser.calcRemaining(started, 3600)
                                if (remaining.expired) {
                                    Text("⚠️ Timeout reached", color = MaterialTheme.colorScheme.error)
                                } else {
                                    InfoRow("Remaining", LogParser.formatDuration(remaining))
                                }
                            }
                        }
                    }

                    // ── Countdown timer ───────────────────────────────────────
                    if (run.status == "in_progress") {
                        CountdownTimerCard(startedAt = run.runStartedAt, timeoutMinutes = 3600)
                    }

                    // ── Credentials ───────────────────────────────────────────
                    val creds = state.credentials
                    if (creds != null && creds.hasCredentials) {
                        state.credentialSource?.let { src ->
                            Text(
                                if (src == "annotations") "Live via GitHub Annotations" else "From completed job logs",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        CredentialsCard(credentials = creds)
                    } else if (run.status == "in_progress") {
                        ElevatedCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("🔑 Connection Details", style = MaterialTheme.typography.titleSmall)
                                    TextButton(
                                        onClick  = { vm.refresh(runId) },
                                        enabled  = !state.refreshing,
                                    ) {
                                        Text("Refresh")
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                if (state.refreshing) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    Spacer(Modifier.height(8.dp))
                                }
                                Text(
                                    "Polling GitHub annotations every 5s for live credentials." +
                                    if (state.devMode.annotationCount > 0) " ${state.devMode.annotationCount} annotation(s) found."
                                    else " No annotations yet.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                state.stepStatus?.let { step ->
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Stage: $step",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }

                    // ── Workflow info ─────────────────────────────────────────
                    ElevatedCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("ℹ️ Workflow Info", style = MaterialTheme.typography.titleSmall)
                            InfoRow("Workflow", run.name ?: "—")
                            InfoRow("Branch",   run.headBranch)
                            InfoRow("Commit",   run.headSha.take(7))
                            InfoRow("Event",    run.event)
                            InfoRow("Run ID",   run.id.toString())
                            InfoRow("Status",   run.status + (run.conclusion?.let { c -> " / $c" } ?: ""))
                        }
                    }

                    // ── Developer mode panel ──────────────────────────────────
                    if (state.developerModeEnabled) {
                        ExpandedDevModePanelDetail(state.devMode, run)
                    }

                    // ── Actions ───────────────────────────────────────────────
                    ElevatedCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("⚡ Actions", style = MaterialTheme.typography.titleSmall)
                            Button(
                                onClick  = { showRerunDialog = true },
                                enabled  = !state.actionLoading,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (state.actionLoading) {
                                    CircularProgressIndicator(
                                        Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Text("🔄 Trigger New Run")
                                }
                            }
                            if (run.status == "in_progress") {
                                OutlinedButton(
                                    onClick  = { showCancelDialog = true },
                                    enabled  = !state.actionLoading,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors   = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error,
                                    ),
                                ) {
                                    Text("✕ Cancel This Run")
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

// ── Expanded Developer Mode panel (detail screen variant) ─────────────────────

@Composable
private fun ExpandedDevModePanelDetail(devMode: DevModeData, run: com.workflowmonitor.data.model.WorkflowRun) {
    val timeFmt = remember {
        DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())
    }
    val lastPoll = if (devMode.lastPollMs > 0)
        timeFmt.format(Instant.ofEpochMilli(devMode.lastPollMs)) else "never"

    val rateLimitText = devMode.rateLimit?.let { rl ->
        val resetIn = rl.resetEpochSeconds - (System.currentTimeMillis() / 1000)
        val resetMin = (resetIn / 60).coerceAtLeast(0)
        "${rl.remaining} / ${rl.limit} · Resets in ${resetMin} min"
    } ?: "—"

    ElevatedCard(
        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        colors   = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("🔬 Developer Mode", style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary)
            HorizontalDivider()
            DetailDevRow("Run ID",          devMode.runId?.toString() ?: "—")
            DetailDevRow("Job ID",          devMode.jobId?.toString() ?: "—")
            DetailDevRow("Check Run ID",    devMode.checkRunId?.toString() ?: "—")
            DetailDevRow("Workflow ID",     devMode.workflowId?.toString() ?: "—")
            DetailDevRow("Commit SHA",      run.headSha.take(12) + "…")
            DetailDevRow("Current Step",    devMode.currentStep ?: "—")
            DetailDevRow("API Endpoint",    devMode.currentApiEndpoint ?: "—")
            DetailDevRow("Rate Limit",      rateLimitText)
            DetailDevRow("Last HTTP",       devMode.lastHttpCode?.toString() ?: "—")
            DetailDevRow("Last Poll",       lastPoll)
            DetailDevRow("Cred Source",     devMode.credentialSource ?: "none")
            DetailDevRow("Annotations",     "${devMode.annotationCount}")
            DetailDevRow("ETag",            devMode.lastETag?.take(20)?.let { "$it…" } ?: "—")
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Text(value, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 8.dp))
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun DetailDevRow(label: String, value: String) {
    Row(
        modifier              = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style    = MaterialTheme.typography.labelSmall,
            color    = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.35f),
        )
        Text(
            value,
            style      = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            modifier   = Modifier.weight(0.65f),
        )
    }
}
