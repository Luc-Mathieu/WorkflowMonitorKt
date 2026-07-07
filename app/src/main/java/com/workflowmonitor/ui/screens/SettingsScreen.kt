package com.workflowmonitor.ui.screens

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import com.workflowmonitor.data.store.AppSettings
import com.workflowmonitor.data.store.SettingsStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ── ViewModel ─────────────────────────────────────────────────────────────────

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore(app)

    val settings: StateFlow<AppSettings> = store.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    fun setDarkMode(v: Boolean)           = viewModelScope.launch { store.setDarkMode(v) }
    fun setNotifications(v: Boolean)      = viewModelScope.launch { store.setNotificationsEnabled(v) }
    fun setAutoRefresh(v: Boolean)        = viewModelScope.launch { store.setAutoRefreshEnabled(v) }
    fun setDeveloperMode(v: Boolean)      = viewModelScope.launch { store.setDeveloperModeEnabled(v) }
}

// ── Screen ────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    vm: SettingsViewModel = viewModel(),
) {
    val settings by vm.settings.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            // Theme
            SettingsSection(title = "Appearance") {
                SettingsToggleRow(
                    title       = "Dark Mode",
                    subtitle    = "Use dark theme",
                    checked     = settings.darkMode,
                    onChecked   = vm::setDarkMode,
                )
            }

            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

            // Notifications
            SettingsSection(title = "Notifications") {
                SettingsToggleRow(
                    title       = "Push Notifications",
                    subtitle    = "Workflow started, ready, failed, timeout warnings",
                    checked     = settings.notificationsEnabled,
                    onChecked   = vm::setNotifications,
                )
            }

            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

            // Polling
            SettingsSection(title = "Auto Refresh") {
                SettingsToggleRow(
                    title       = "Auto Refresh",
                    subtitle    = "Automatically poll workflow status",
                    checked     = settings.autoRefreshEnabled,
                    onChecked   = vm::setAutoRefresh,
                )
            }

            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

            // Developer
            SettingsSection(title = "Developer") {
                SettingsToggleRow(
                    title       = "Developer Mode",
                    subtitle    = "Show API debug panel on workflow screens",
                    checked     = settings.developerModeEnabled,
                    onChecked   = vm::setDeveloperMode,
                )
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}

// ── Composable helpers ────────────────────────────────────────────────────────

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        content()
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}
