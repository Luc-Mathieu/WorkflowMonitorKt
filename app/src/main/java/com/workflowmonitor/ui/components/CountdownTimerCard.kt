package com.workflowmonitor.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.workflowmonitor.data.model.TimeComponents
import com.workflowmonitor.ui.theme.*
import com.workflowmonitor.util.LogParser
import kotlinx.coroutines.delay

@Composable
fun CountdownTimerCard(startedAt: String?, timeoutMinutes: Long = 3600) {
    var elapsed   by remember { mutableStateOf(LogParser.calcElapsed(startedAt)) }
    var remaining by remember { mutableStateOf(LogParser.calcRemaining(startedAt, timeoutMinutes)) }

    LaunchedEffect(startedAt) {
        while (true) {
            elapsed   = LogParser.calcElapsed(startedAt)
            remaining = LogParser.calcRemaining(startedAt, timeoutMinutes)
            delay(1_000)
        }
    }

    val pct = (elapsed.totalSeconds.toFloat() / (timeoutMinutes * 60)).coerceIn(0f, 1f)
    val barColor: Color = when {
        remaining.totalSeconds < 15 * 60 -> MaterialTheme.colorScheme.error
        remaining.totalSeconds < 60 * 60 -> MaterialTheme.colorScheme.warning
        else -> MaterialTheme.colorScheme.statusRunning
    }

    ElevatedCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                TimeBlock("Elapsed",   elapsed,   MaterialTheme.colorScheme.onSurface)
                VerticalDivider(modifier = Modifier.height(48.dp))
                TimeBlock(
                    label = "Remaining",
                    t     = remaining,
                    color = when {
                        remaining.expired -> MaterialTheme.colorScheme.error
                        remaining.totalSeconds < 15 * 60 -> MaterialTheme.colorScheme.warning
                        else -> MaterialTheme.colorScheme.statusSuccess
                    },
                )
            }
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { pct },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color    = barColor,
                trackColor = MaterialTheme.colorScheme.outlineVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Timeout: ${timeoutMinutes / 60}h · ${if (remaining.expired) "Run has timed out" else "${formatHMS(remaining)} left"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
private fun TimeBlock(label: String, t: TimeComponents, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            formatHMS(t),
            style = MaterialTheme.typography.headlineSmall,
            color = color,
        )
        Text(label, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun formatHMS(t: TimeComponents): String =
    "%02d:%02d:%02d".format(t.hours, t.minutes, t.seconds)
