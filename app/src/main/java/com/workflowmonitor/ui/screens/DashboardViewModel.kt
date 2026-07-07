package com.workflowmonitor.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.workflowmonitor.data.api.GitHubRepository
import com.workflowmonitor.data.model.Workflow
import com.workflowmonitor.data.model.WorkflowRun
import com.workflowmonitor.data.store.CredentialStore
import com.workflowmonitor.notification.NotificationHelper
import com.workflowmonitor.worker.WorkflowNotificationWorker
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DashboardUiState(
    val configured: Boolean = false,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val triggering: Boolean = false,
    val workflows: List<Workflow> = emptyList(),
    val selectedWorkflow: Workflow? = null,
    val runs: List<WorkflowRun> = emptyList(),
    val activeRun: WorkflowRun? = null,
    val error: String? = null,
    val newRunId: Long? = null,
    val lastUpdatedMs: Long = 0L,
)

class DashboardViewModel(app: Application) : AndroidViewModel(app) {

    private val store    = CredentialStore(app)
    private val repo     = GitHubRepository()
    private val notifier = NotificationHelper(app)

    private val _state = MutableStateFlow(DashboardUiState())
    val state: StateFlow<DashboardUiState> = _state

    private var autoRefreshJob: Job? = null

    fun load() {
        viewModelScope.launch {
            val creds = store.load()
            if (!creds.isConfigured) {
                _state.value = DashboardUiState(configured = false, loading = false)
                return@launch
            }
            _state.value = _state.value.copy(configured = true, loading = true, error = null)
            try {
                val wfs = repo.listWorkflows(creds)
                val first = wfs.firstOrNull()
                _state.value = _state.value.copy(workflows = wfs, selectedWorkflow = first)
                if (first != null) loadRuns(first.id)
                startAutoRefresh()
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = e.message, loading = false)
            }
        }
    }

    fun selectWorkflow(wf: Workflow) {
        _state.value = _state.value.copy(selectedWorkflow = wf, runs = emptyList(), activeRun = null)
        viewModelScope.launch { loadRuns(wf.id) }
        startAutoRefresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.value = _state.value.copy(refreshing = true)
            _state.value.selectedWorkflow?.let { loadRuns(it.id) }
            _state.value = _state.value.copy(refreshing = false)
        }
    }

    /** Trigger a new workflow run using the configured branch, then poll until the new run appears. */
    fun triggerAndOpenSession(onRunId: (Long) -> Unit) {
        val wf = _state.value.selectedWorkflow ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(triggering = true, error = null)
            try {
                val creds = store.load()
                repo.triggerWorkflow(creds, wf.id, creds.branch)
                notifier.notifyWorkflowStarted(0) // Generic "started" notification
                // Poll until a new queued/in_progress run appears
                repeat(15) {
                    delay(2_000)
                    val runs = repo.getWorkflowRuns(creds, wf.id, perPage = 5)
                    val newest = runs.firstOrNull { it.status == "queued" || it.status == "in_progress" }
                    if (newest != null) {
                        _state.value = _state.value.copy(triggering = false)
                        // Schedule WorkManager for background notifications
                        WorkflowNotificationWorker.schedule(
                            context = getApplication(),
                            runId = newest.id,
                            startedAt = newest.runStartedAt,
                        )
                        onRunId(newest.id)
                        return@launch
                    }
                }
                _state.value = _state.value.copy(triggering = false, error = "Workflow triggered but run ID not found yet. Check the dashboard.")
            } catch (e: Exception) {
                _state.value = _state.value.copy(triggering = false, error = "Failed to trigger: ${e.message}")
            }
        }
    }

    fun clearError() { _state.value = _state.value.copy(error = null) }

    private suspend fun loadRuns(workflowId: Long) {
        val creds = store.load()
        try {
            val runs = repo.getWorkflowRuns(creds, workflowId)
            val active = runs.firstOrNull { it.status == "in_progress" || it.status == "queued" }
            _state.value = _state.value.copy(
                runs = runs,
                activeRun = active,
                loading = false,
                error = null,
                lastUpdatedMs = System.currentTimeMillis(),
            )
        } catch (e: Exception) {
            _state.value = _state.value.copy(error = e.message, loading = false)
        }
    }

    private fun startAutoRefresh() {
        autoRefreshJob?.cancel()
        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(30_000)
                _state.value.selectedWorkflow?.let { loadRuns(it.id) }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        autoRefreshJob?.cancel()
    }
}
