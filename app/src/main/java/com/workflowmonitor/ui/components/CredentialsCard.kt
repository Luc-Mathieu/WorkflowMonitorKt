package com.workflowmonitor.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.workflowmonitor.data.model.RdpCredentials
import com.workflowmonitor.util.RdpLauncher

@Composable
fun CredentialsCard(
    credentials: RdpCredentials,
) {
    val clipboard = LocalClipboardManager.current
    val context   = LocalContext.current
    var passwordVisible by remember { mutableStateOf(false) }
    var snackMessage    by remember { mutableStateOf<String?>(null) }

    snackMessage?.let { msg ->
        LaunchedEffect(msg) {
            kotlinx.coroutines.delay(2000)
            snackMessage = null
        }
    }

    ElevatedCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("🔑 RDP Connection Details", style = MaterialTheme.typography.titleSmall)

            CredRow(label = "IP Address", value = credentials.address ?: "—") {
                credentials.address?.let {
                    clipboard.setText(AnnotatedString(it))
                    snackMessage = "IP Address copied"
                }
            }
            CredRow(label = "Username", value = credentials.username ?: "—") {
                credentials.username?.let {
                    clipboard.setText(AnnotatedString(it))
                    snackMessage = "Username copied"
                }
            }

            // Password row
            HorizontalDivider()
            Text("PASSWORD", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (passwordVisible) credentials.password ?: "—" else "••••••••••••••••",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { passwordVisible = !passwordVisible },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                        Text(if (passwordVisible) "Hide" else "Show", style = MaterialTheme.typography.labelSmall)
                    }
                    if (passwordVisible) {
                        OutlinedButton(
                            onClick = {
                                credentials.password?.let {
                                    clipboard.setText(AnnotatedString(it))
                                    snackMessage = "Password copied"
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text("Copy", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            credentials.lastHeartbeat?.let { hb ->
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = MaterialTheme.colorScheme.primary,
                        shape = MaterialTheme.shapes.extraSmall,
                        modifier = Modifier.size(7.dp)) {}
                    Spacer(Modifier.width(6.dp))
                    Text("Last heartbeat: $hb", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Button(
                onClick = {
                    val text = "Address: ${credentials.address}\nUsername: ${credentials.username}\nPassword: ${credentials.password}"
                    clipboard.setText(AnnotatedString(text))
                    snackMessage = "All credentials copied"
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("📋 Copy All Credentials")
            }

            // Smart RDP launch with Play Store fallback
            OutlinedButton(
                onClick = {
                    val addr = credentials.address ?: ""
                    if (addr.isBlank()) {
                        snackMessage = "No address available"
                        return@OutlinedButton
                    }
                    val result = RdpLauncher.launch(context, addr)
                    snackMessage = when (result) {
                        RdpLauncher.LaunchResult.LAUNCHED ->
                            "Connecting to RDP…"
                        RdpLauncher.LaunchResult.LAUNCHED_APP_ONLY ->
                            "Opened RD Client — paste the address manually"
                        RdpLauncher.LaunchResult.OPENED_PLAY_STORE ->
                            "Install Microsoft Remote Desktop to connect"
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("🖥 Launch Microsoft Remote Desktop")
            }

            snackMessage?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

@Composable
private fun CredRow(label: String, value: String, onCopy: () -> Unit) {
    HorizontalDivider()
    Text(label.uppercase(), style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = onCopy,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
            Text("Copy", style = MaterialTheme.typography.labelSmall)
        }
    }
}
