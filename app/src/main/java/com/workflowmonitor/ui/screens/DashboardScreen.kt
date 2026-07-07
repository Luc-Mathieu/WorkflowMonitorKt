package com.workflowmonitor.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.workflowmonitor.data.model.WorkflowRun
import com.workflowmonitor.ui.components.CountdownTimerCard
import com.workflowmonitor.ui.components.WorkflowRunCard
import com.workflowmonitor.ui.components.WorkflowSelectorRow
import com.workflowmonitor.ui.theme.statusRunning
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onNavigateSetup: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateRunDetail: (runId: Long, workflowId: Long) -> Unit,
    onNavigateLiveSession: (runId: Long) -> Unit,
    vm: DashboardViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { vm.load() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Dashboard") },
                actions = {
                    IconButton(onClick = vm::refresh) { Icon(Icons.Default.Refresh, "Refresh") }
                    IconButton(onClick = onNavigateSettings) { Icon(Icons.Default.Tune, "Settings") }
                    IconButton(onClick = onNavigateSetup) { Icon(Icons.Default.Settings, "Setup") }
                },
            )
        }
    ) { padding ->
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Loading workflows...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            !state.configured -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Text("Setup Required", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Text("Set up your GitHub credentials to start monitoring.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(20.dp))
                    Button(onClick = onNavigateSetup) { Text("Go to Setup") }
                }
            }

            state.error != null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Text("Error: ${state.error}", color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(onClick = { vm.clearError(); vm.load() }) { Text("Retry") }
                }
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                // Workflow selector
                if (state.workflows.size > 1) {
                    item {
                        WorkflowSelectorRow(
                            workflows = state.workflows,
                            selected  = state.selectedWorkflow,
                            onSelect  = vm::selectWorkflow,
                        )
                    }
                }

                // Start Live Session button
                item {
                    Button(
                        onClick = {
                            vm.triggerAndOpenSession { runId ->
                                onNavigateLiveSession(runId)
                            }
                        },
                        enabled  = !state.triggering && state.selectedWorkflow != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .height(52.dp),
                    ) {
                        if (state.triggering) {
                            CircularProgressIndicator(
                                modifier    = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color       = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Starting workflow...")
                        } else {
                            Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Start Workflow + Open Live Session")
                        }
                    }
                }

                // Active run banner
                val activeRun = state.activeRun
                if (activeRun != null) {
                    item { ActiveRunBanner(activeRun, onNavigateLiveSession) }
                    if (activeRun.status == "in_progress") {
                        item {
                            CountdownTimerCard(
                                startedAt      = activeRun.runStartedAt,
                                timeoutMinutes = 3600,
                            )
                        }
                    }
                }

                // Section header
                item {
                    Text(
                        "Recent Runs",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }

                if (state.runs.isEmpty()) {
                    item {
                        Text(
                            "No runs found for this workflow.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                } else {
                    items(
                        items = state.runs,
                        key   = { run: WorkflowRun -> run.id },
                    ) { run: WorkflowRun ->
                        WorkflowRunCard(
                            run     = run,
                            onClick = {
                                onNavigateRunDetail(
                                    run.id,
                                    state.selectedWorkflow?.id ?: run.workflowId,
                                )
                            },
                        )
                    }
                }

                // Last updated timestamp
                item {
                    val lastUpdatedText = if (state.lastUpdatedMs > 0L) {
                        val fmt = DateTimeFormatter.ofPattern("HH:mm:ss")
                            .withZone(ZoneId.systemDefault())
                        "Last updated: ${fmt.format(Instant.ofEpochMilli(state.lastUpdatedMs))} · Auto-refreshes every 30s"
                    } else {
                        "Auto-refreshes every 30s"
                    }
                    Text(
                        lastUpdatedText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveRunBanner(run: WorkflowRun, onOpenLiveSession: (Long) -> Unit) {
    val color = MaterialTheme.colorScheme.statusRunning
    Surface(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
        color = color.copy(alpha = 0.13f),
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = color, shape = MaterialTheme.shapes.extraSmall, modifier = Modifier.size(8.dp)) {}
                Spacer(Modifier.width(8.dp))
                Text(
                    "Active Run #${run.runNumber} - ${run.status.uppercase()}",
                    color = color,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            TextButton(onClick = { onOpenLiveSession(run.id) }) {
                Text("Live Session", color = color, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
