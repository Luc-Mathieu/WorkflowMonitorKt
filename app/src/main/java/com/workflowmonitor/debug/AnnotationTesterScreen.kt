package com.workflowmonitor.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

// ── Terminal palette ──────────────────────────────────────────────────────────

private val TerminalBg     = Color(0xFF0D1117)
private val TerminalText   = Color(0xFFE6EDF3)
private val TerminalGreen  = Color(0xFF3FB950)
private val TerminalRed    = Color(0xFFF85149)
private val TerminalYellow = Color(0xFFD29922)
private val TerminalMuted  = Color(0xFF8B949E)

// ── Screen ────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnotationTesterScreen(
    onBack: () -> Unit,
    vm: AnnotationTesterViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()

    // Separate scroll state for the terminal log
    val logScrollState = rememberScrollState()
    LaunchedEffect(state.log.size) {
        logScrollState.animateScrollTo(logScrollState.maxValue)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Annotation Tester", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Phase 2 — Checks API proof-of-concept",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    if (state.log.isNotEmpty()) {
                        IconButton(onClick = vm::clearLog) {
                            Icon(Icons.Default.Delete, "Clear log")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {

            // ── Error banner ─────────────────────────────────────────────────
            state.error?.let { err ->
                Surface(
                    color    = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment     = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
                        Text(
                            err,
                            color    = MaterialTheme.colorScheme.onErrorContainer,
                            style    = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = vm::clearError) {
                            Icon(Icons.Default.Close, "Dismiss",
                                tint = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }

            // ── Input fields ─────────────────────────────────────────────────
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedTextField(
                    value             = state.pat,
                    onValueChange     = vm::onPatChange,
                    label             = { Text("GitHub PAT") },
                    modifier          = Modifier.fillMaxWidth(),
                    singleLine        = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions   = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value         = state.owner,
                        onValueChange = vm::onOwnerChange,
                        label         = { Text("Owner") },
                        modifier      = Modifier.weight(1f),
                        singleLine    = true,
                    )
                    OutlinedTextField(
                        value         = state.repo,
                        onValueChange = vm::onRepoChange,
                        label         = { Text("Repo") },
                        modifier      = Modifier.weight(1f),
                        singleLine    = true,
                    )
                }
                OutlinedTextField(
                    value         = state.commitSha,
                    onValueChange = vm::onCommitShaChange,
                    label         = { Text("Commit SHA (head_sha of the workflow run)") },
                    modifier      = Modifier.fillMaxWidth(),
                    singleLine    = true,
                    textStyle     = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                )
            }

            // ── Action buttons ────────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick  = vm::runOnce,
                    enabled  = !state.running && !state.autoPolling,
                    modifier = Modifier.weight(1f),
                ) {
                    if (state.running && !state.autoPolling) {
                        CircularProgressIndicator(
                            modifier    = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color       = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Polling…")
                    } else {
                        Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Poll Once")
                    }
                }

                if (state.autoPolling) {
                    OutlinedButton(
                        onClick  = vm::stopAutoPoll,
                        modifier = Modifier.weight(1f),
                        colors   = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Icon(Icons.Default.Stop, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Stop (${state.pollCount})")
                    }
                } else {
                    OutlinedButton(
                        onClick  = vm::startAutoPoll,
                        enabled  = !state.running,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Autorenew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Auto-Poll 5s")
                    }
                }
            }

            // ── Status summary row ────────────────────────────────────────────
            if (state.checkRuns.isNotEmpty() || state.hasCredentials) {
                StatusSummaryRow(state)
            }

            HorizontalDivider()

            // ── Terminal log (horizontally + vertically scrollable) ───────────
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TerminalBg),
            ) {
                if (state.log.isEmpty()) {
                    Column(
                        modifier              = Modifier.fillMaxSize(),
                        verticalArrangement   = Arrangement.Center,
                        horizontalAlignment   = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "Ready. Trigger a workflow, then press Poll Once or Auto-Poll 5s.",
                            color    = TerminalMuted,
                            style    = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(24.dp),
                        )
                        Text(
                            "Paste the head_sha from the workflow run into the Commit SHA field.",
                            color    = TerminalMuted,
                            style    = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .horizontalScroll(rememberScrollState())
                            .verticalScroll(logScrollState)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        state.log.forEach { entry ->
                            TerminalLine(entry)
                        }
                    }
                }
            }
        }
    }
}

// ── Status summary bar ────────────────────────────────────────────────────────

@Composable
private fun StatusSummaryRow(state: AnnotationTesterUiState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment     = Alignment.CenterVertically,
    ) {
        StatusChip("Check Runs", "${state.checkRuns.size}", MaterialTheme.colorScheme.secondary)
        StatusChip("Annotations", "${state.rawAnnotations.size}", MaterialTheme.colorScheme.secondary)
        StatusChip(
            "RDP Annotations",
            "${state.rdpAnnotations.size}",
            if (state.rdpAnnotations.isNotEmpty()) TerminalGreen else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.hasCredentials) {
            Surface(
                color    = TerminalGreen.copy(alpha = 0.15f),
                shape    = RoundedCornerShape(4.dp),
            ) {
                Text(
                    "✅ CREDENTIALS FOUND",
                    color    = TerminalGreen,
                    style    = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

// ── Terminal line ─────────────────────────────────────────────────────────────

@Composable
private fun TerminalLine(entry: LogEntry) {
    val textColor = when {
        entry.isSuccess                        -> TerminalGreen
        entry.isError                          -> TerminalRed
        entry.message.startsWith("─")          -> TerminalYellow
        entry.message.startsWith("  →")        -> TerminalMuted
        entry.message.startsWith("  GET")      -> TerminalMuted
        entry.message.startsWith("  ✅")       -> TerminalGreen
        entry.message.startsWith("  ⏳")       -> TerminalMuted
        entry.message.startsWith("  ⚠️")       -> TerminalYellow
        else                                   -> TerminalText
    }
    Row(
        modifier              = Modifier.wrapContentWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (entry.time.isNotEmpty() && entry.message.isNotEmpty()) {
            Text(
                entry.time,
                color      = TerminalMuted,
                fontFamily = FontFamily.Monospace,
                fontSize   = 10.sp,
                modifier   = Modifier.width(56.dp),
            )
        }
        Text(
            entry.message,
            color      = textColor,
            fontFamily = FontFamily.Monospace,
            fontSize   = 11.sp,
            softWrap   = false,
        )
    }
}
