package com.workflowmonitor.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.workflowmonitor.data.model.DevModeData
import com.workflowmonitor.data.model.RdpCredentials
import com.workflowmonitor.data.model.WorkflowRun
import com.workflowmonitor.ui.components.CountdownTimerCard
import com.workflowmonitor.ui.theme.*
import com.workflowmonitor.util.RdpLauncher
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkflowSessionScreen(
    runId: Long,
    onBack: () -> Unit,
    vm: LiveSessionViewModel = viewModel(),
) {
    val state     by vm.state.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val context   = LocalContext.current

    LaunchedEffect(runId) { vm.start(runId) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Live Session — Run #$runId")
                        state.run?.let { run ->
                            Text(
                                if (run.status == "in_progress") "● RUNNING"
                                else run.status.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (run.status == "in_progress")
                                    MaterialTheme.colorScheme.statusRunning
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = vm::toggleDeveloperMode) {
                        Icon(
                            if (state.developerModeEnabled) Icons.Default.BugReport else Icons.Default.Code,
                            contentDescription = "Toggle Developer Mode",
                            tint = if (state.developerModeEnabled) MaterialTheme.colorScheme.primary
                                   else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(4.dp))

            // ── Error banner ─────────────────────────────────────────────────
            state.error?.let { err ->
                ElevatedCard(
                    modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
                        Text(
                            err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = vm::clearError) {
                            Icon(Icons.Default.Close, "Dismiss",
                                tint = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }

            // ── Initial loading ───────────────────────────────────────────────
            if (state.loading && state.run == null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            "Fetching workflow status…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            val run = state.run
            if (run != null) {

                // ── Status card ───────────────────────────────────────────────
                WorkflowStatusCard(run, state.stepStatus)

                // ── Countdown timer ───────────────────────────────────────────
                if (run.status == "in_progress") {
                    CountdownTimerCard(startedAt = run.runStartedAt, timeoutMinutes = 3600)
                }

                // ── Credentials or waiting ────────────────────────────────────
                val creds = state.credentials
                when {
                    creds != null && creds.hasCredentials -> {
                        LiveCredentialsCard(
                            credentials      = creds,
                            passwordVisible  = state.passwordVisible,
                            copyMessage      = state.copyMessage,
                            onTogglePassword = vm::togglePasswordVisible,
                            onCopyAddress    = {
                                clipboard.setText(AnnotatedString(creds.address ?: ""))
                                vm.showCopyMessage("Address copied")
                            },
                            onCopyUsername = {
                                clipboard.setText(AnnotatedString(creds.username ?: ""))
                                vm.showCopyMessage("Username copied")
                            },
                            onCopyPassword = {
                                clipboard.setText(AnnotatedString(creds.password ?: ""))
                                vm.showCopyMessage("Password copied")
                            },
                            onLaunchRdp = {
                                val addr = creds.address ?: ""
                                if (addr.isBlank()) {
                                    vm.showCopyMessage("No address available")
                                    return@LiveCredentialsCard
                                }
                                val result = RdpLauncher.launch(context, addr)
                                vm.showCopyMessage(
                                    when (result) {
                                        RdpLauncher.LaunchResult.LAUNCHED ->
                                            "Connecting to RDP…"
                                        RdpLauncher.LaunchResult.LAUNCHED_APP_ONLY ->
                                            "Opened RD Client — paste the address manually"
                                        RdpLauncher.LaunchResult.OPENED_PLAY_STORE ->
                                            "Install Microsoft Remote Desktop to connect"
                                    }
                                )
                            },
                        )
                    }

                    run.status == "in_progress" || run.status == "queued" -> {
                        WaitingForCredentialsCard(
                            stepStatus      = state.stepStatus,
                            annotationCount = state.devMode.annotationCount,
                        )
                    }

                    run.status == "completed" -> {
                        SessionEndedCard(run)
                    }
                }

                // ── Cancel workflow button ────────────────────────────────────
                if (run.status == "in_progress") {
                    // Cancel handled by navigating to RunDetail for now
                }

                // ── Developer mode panel ──────────────────────────────────────
                if (state.developerModeEnabled) {
                    ExpandedDevModePanel(state.devMode, run)
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

// ── Workflow status card ──────────────────────────────────────────────────────

@Composable
private fun WorkflowStatusCard(run: WorkflowRun, stepStatus: String?) {
    val (statusLabel, statusColor) = when {
        run.status == "in_progress"    -> "Running"   to MaterialTheme.colorScheme.statusRunning
        run.status == "queued"         -> "Queued"    to MaterialTheme.colorScheme.statusQueued
        run.conclusion == "success"    -> "Success"   to MaterialTheme.colorScheme.statusSuccess
        run.conclusion == "failure"    -> "Failed"    to MaterialTheme.colorScheme.statusFailed
        run.conclusion == "cancelled"  -> "Cancelled" to MaterialTheme.colorScheme.statusCancelled
        run.conclusion == "timed_out"  -> "Timed Out" to MaterialTheme.colorScheme.warning
        else -> (run.conclusion ?: run.status) to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val isActive = run.status == "in_progress" || run.status == "queued"

    ElevatedCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (isActive) {
                val inf = rememberInfiniteTransition(label = "pulse")
                val alpha by inf.animateFloat(
                    initialValue = 0.3f,
                    targetValue  = 1.0f,
                    animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
                    label = "pulseAlpha",
                )
                Surface(
                    color  = statusColor.copy(alpha = alpha),
                    shape  = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier.size(10.dp),
                ) {}
            } else {
                Surface(
                    color  = statusColor,
                    shape  = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier.size(10.dp),
                ) {}
            }

            Column(Modifier.weight(1f)) {
                Text(
                    "Workflow Status",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(statusLabel, style = MaterialTheme.typography.titleMedium, color = statusColor)
                if (stepStatus != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Stage: $stepStatus",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (isActive) {
                CircularProgressIndicator(
                    modifier    = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color       = statusColor,
                )
            }
        }
    }
}

// ── Live credentials card ─────────────────────────────────────────────────────

@Composable
private fun LiveCredentialsCard(
    credentials: RdpCredentials,
    passwordVisible: Boolean,
    copyMessage: String?,
    onTogglePassword: () -> Unit,
    onCopyAddress: () -> Unit,
    onCopyUsername: () -> Unit,
    onCopyPassword: () -> Unit,
    onLaunchRdp: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Default.CheckCircle,
                    null,
                    tint = MaterialTheme.colorScheme.statusSuccess,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    "RDP Ready",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.statusSuccess,
                )
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))

            // Address
            SessionCredRow(
                label   = "Address",
                value   = credentials.address ?: "",
                onCopy  = onCopyAddress,
                btnText = "Copy Address",
            )

            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))

            // Username
            SessionCredRow(
                label   = "Username",
                value   = credentials.username ?: "",
                onCopy  = onCopyUsername,
                btnText = "Copy Username",
            )

            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))

            // Password
            Text(
                "Password",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment     = Alignment.CenterVertically,
            ) {
                Text(
                    if (passwordVisible) credentials.password ?: "" else "••••••••••••••••",
                    style       = MaterialTheme.typography.bodyLarge,
                    fontFamily  = FontFamily.Monospace,
                    modifier    = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick          = onTogglePassword,
                        contentPadding   = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(if (passwordVisible) "Hide" else "Show",
                            style = MaterialTheme.typography.labelSmall)
                    }
                    if (passwordVisible) {
                        OutlinedButton(
                            onClick        = onCopyPassword,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text("Copy Password", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            // Launch RDP (smart, with Play Store fallback)
            Button(onClick = onLaunchRdp, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Launch Microsoft Remote Desktop")
            }

            // Copy confirmation
            copyMessage?.let { msg ->
                Spacer(Modifier.height(8.dp))
                Text(
                    msg,
                    style    = MaterialTheme.typography.bodySmall,
                    color    = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

@Composable
private fun SessionCredRow(label: String, value: String, onCopy: () -> Unit, btnText: String) {
    Text(label, style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(4.dp))
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment     = Alignment.CenterVertically,
    ) {
        Text(
            value,
            style      = MaterialTheme.typography.bodyLarge,
            fontFamily = FontFamily.Monospace,
            modifier   = Modifier.weight(1f),
        )
        OutlinedButton(
            onClick        = onCopy,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(btnText, style = MaterialTheme.typography.labelSmall)
        }
    }
}

// ── Waiting card ──────────────────────────────────────────────────────────────

@Composable
private fun WaitingForCredentialsCard(stepStatus: String?, annotationCount: Int) {
    ElevatedCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment      = Alignment.CenterVertically,
                horizontalArrangement  = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text("Waiting for RDP credentials…", style = MaterialTheme.typography.titleSmall)
            }

            if (annotationCount == 0) {
                Text(
                    "Waiting for GitHub annotations…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "$annotationCount annotation(s) found — credentials not yet in block.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                "Credentials will appear here automatically once the workflow publishes them.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (stepStatus != null) {
                Spacer(Modifier.height(2.dp))
                Surface(
                    color    = MaterialTheme.colorScheme.secondaryContainer,
                    shape    = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "Stage: $stepStatus",
                        style    = MaterialTheme.typography.bodySmall,
                        color    = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

// ── Session ended card ────────────────────────────────────────────────────────

@Composable
private fun SessionEndedCard(run: WorkflowRun) {
    val isSuccess = run.conclusion == "success"
    ElevatedCard(
        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        colors   = if (!isSuccess) CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ) else CardDefaults.elevatedCardColors(),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment      = Alignment.CenterVertically,
            horizontalArrangement  = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                if (isSuccess) Icons.Default.CheckCircle else Icons.Default.Error,
                null,
                tint = if (isSuccess) MaterialTheme.colorScheme.statusSuccess
                       else MaterialTheme.colorScheme.error,
            )
            Column {
                Text(
                    "Workflow ${run.conclusion?.replaceFirstChar { it.uppercaseChar() } ?: "Completed"}",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isSuccess) MaterialTheme.colorScheme.statusSuccess
                            else MaterialTheme.colorScheme.error,
                )
                Text(
                    "Session ended. Credentials cleared for security.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ── Expanded Developer Mode panel ─────────────────────────────────────────────

@Composable
private fun ExpandedDevModePanel(devMode: DevModeData, run: WorkflowRun) {
    val timeFmt = remember {
        DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())
    }
    val lastPoll = if (devMode.lastPollMs > 0)
        timeFmt.format(Instant.ofEpochMilli(devMode.lastPollMs)) else "never"

    // Rate limit formatting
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
            Row(
                verticalAlignment      = Alignment.CenterVertically,
                horizontalArrangement  = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.BugReport, null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text("Developer Mode", style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary)
            }
            HorizontalDivider()
            DevRow("Run ID",          devMode.runId?.toString() ?: "—")
            DevRow("Job ID",          devMode.jobId?.toString() ?: "—")
            DevRow("Check Run ID",    devMode.checkRunId?.toString() ?: "—")
            DevRow("Workflow ID",     devMode.workflowId?.toString() ?: "—")
            DevRow("Current Step",    devMode.currentStep ?: "—")
            DevRow("API Endpoint",    devMode.currentApiEndpoint ?: "—")
            DevRow("Rate Limit",      rateLimitText)
            DevRow("Last HTTP",       devMode.lastHttpCode?.toString() ?: "—")
            DevRow("Last Poll",       lastPoll)
            DevRow("Cred Source",     devMode.credentialSource ?: "none yet")
            DevRow("Annotations",     "${devMode.annotationCount}")
            DevRow("ETag",            devMode.lastETag?.take(20)?.let { "$it…" } ?: "—")
        }
    }
}

@Composable
private fun DevRow(label: String, value: String) {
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
