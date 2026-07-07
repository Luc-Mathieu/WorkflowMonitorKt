package com.workflowmonitor.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.workflowmonitor.data.api.GitHubRepository
import com.workflowmonitor.data.model.CheckAnnotation
import com.workflowmonitor.data.model.DevModeData
import com.workflowmonitor.data.model.RdpCredentials
import com.workflowmonitor.data.model.WorkflowRun
import com.workflowmonitor.data.store.CredentialStore
import com.workflowmonitor.data.store.Credentials
import com.workflowmonitor.notification.NotificationHelper
import com.workflowmonitor.util.AnnotationFlags
import com.workflowmonitor.util.LogParser
import com.workflowmonitor.worker.WorkflowNotificationWorker
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class RunDetailUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val actionLoading: Boolean = false,
    val run: WorkflowRun? = null,
    val credentials: RdpCredentials? = null,
    val credentialSource: String? = null,
    val stepStatus: String? = null,
    val developerModeEnabled: Boolean = false,
    val devMode: DevModeData = DevModeData(),
    val error: String? = null,
    val actionSuccess: String? = null,
)

class RunDetailViewModel(app: Application) : AndroidViewModel(app) {

    private val store = CredentialStore(app)
    private val repo  = GitHubRepository()
    private val notifier = NotificationHelper(app)

    private val _state = MutableStateFlow(RunDetailUiState())
    val state: StateFlow<RunDetailUiState> = _state

    private var pollJob: Job? = null
    private var credentialsFound = false
    private var notifiedReady = false

    // ETag for conditional polling
    private var lastRunETag: String? = null
    private var lastRunUpdatedAt: String? = null

    // Backoff schedule
    private val backoffIntervals = listOf(5_000L, 5_000L, 5_000L, 10_000L, 10_000L, 15_000L, 20_000L)
    private fun nextBackoffInterval(attempt: Int): Long = backoffIntervals.getOrElse(attempt) { 30_000L }

    // ── Public entry points ───────────────────────────────────────────────────

    fun load(runId: Long) {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            try {
                val creds = store.load()
                val run = repo.getWorkflowRun(creds, runId)
                _state.value = _state.value.copy(run = run)
                fetchCredentials(creds, run)
                if (run.status == "in_progress" || run.status == "queued") {
                    startPolling(runId)
                    WorkflowNotificationWorker.schedule(
                        context = getApplication(),
                        runId = runId,
                        startedAt = run.runStartedAt,
                    )
                }
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = e.message)
            } finally {
                _state.value = _state.value.copy(loading = false)
            }
        }
    }

    fun refresh(runId: Long) {
        viewModelScope.launch {
            _state.value = _state.value.copy(refreshing = true)
            try {
                val creds = store.load()
                val run = repo.getWorkflowRun(creds, runId)
                _state.value = _state.value.copy(run = run)
                fetchCredentials(creds, run)
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = e.message)
            } finally {
                _state.value = _state.value.copy(refreshing = false)
            }
        }
    }

    fun triggerNewRun(workflowId: Long) {
        viewModelScope.launch {
            _state.value = _state.value.copy(actionLoading = true, error = null)
            try {
                val creds = store.load()
                repo.triggerWorkflow(creds, workflowId, creds.branch)
                _state.value = _state.value.copy(actionSuccess = "Workflow triggered successfully!")
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = "Failed to trigger: ${e.message}")
            } finally {
                _state.value = _state.value.copy(actionLoading = false)
            }
        }
    }

    fun cancelRun(runId: Long) {
        viewModelScope.launch {
            _state.value = _state.value.copy(actionLoading = true, error = null)
            try {
                val creds = store.load()
                repo.cancelRun(creds, runId)
                _state.value = _state.value.copy(actionSuccess = "Run cancelled.")
                WorkflowNotificationWorker.cancel(getApplication(), runId)
                load(runId)
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = "Failed to cancel: ${e.message}")
            } finally {
                _state.value = _state.value.copy(actionLoading = false)
            }
        }
    }

    fun clearMessages() { _state.value = _state.value.copy(error = null, actionSuccess = null) }
    fun toggleDeveloperMode() { _state.value = _state.value.copy(developerModeEnabled = !_state.value.developerModeEnabled) }

    // ── Credential fetching ───────────────────────────────────────────────────

    private suspend fun fetchCredentials(creds: Credentials, run: WorkflowRun) {
        var stepStatus: String? = null
        var jobId: Long? = null
        var checkRunId: Long? = null
        var annotationCount = 0
        var credentials = _state.value.credentials
        var credentialSource = _state.value.credentialSource

        when (run.status) {
            "in_progress", "queued" -> {
                // Step status from job list
                try {
                    val jobs = repo.getRunJobs(creds, run.id)
                    jobId = jobs.firstOrNull { it.status == "in_progress" }?.id
                        ?: jobs.lastOrNull()?.id
                    stepStatus = LogParser.parseStepStatus(jobs)
                } catch (_: Exception) { }

                // Primary: Checks API annotations
                if (AnnotationFlags.USE_GITHUB_ANNOTATIONS) {
                    try {
                        val checkRuns = repo.getCheckRunsForCommit(creds, run.headSha)
                        val allAnnotations = mutableListOf<CheckAnnotation>()

                        for (cr in checkRuns) {
                            checkRunId = cr.id
                            val annotations = try {
                                repo.getAnnotationsForCheckRun(creds, cr.id)
                            } catch (_: Exception) { emptyList() }
                            allAnnotations.addAll(annotations)
                        }
                        annotationCount = allAnnotations.size

                        val parsed = LogParser.parseFromAnnotations(allAnnotations)
                        if (parsed.hasCredentials) {
                            credentials = parsed
                            credentialSource = "annotations"
                            credentialsFound = true
                            if (!notifiedReady) {
                                notifiedReady = true
                                notifier.notifyWorkflowReady(run.id)
                            }
                        }
                    } catch (_: Exception) { /* keep polling */ }
                }
            }

            "completed" -> {
                // Fallback: log-based parsing for completed runs only
                if (credentials?.hasCredentials != true) {
                    try {
                        val jobs = repo.getRunJobs(creds, run.id)
                        for (job in jobs.reversed()) {
                            val logText = try { repo.getJobLogs(creds, job.id) } catch (_: Exception) { continue }
                            val parsed = LogParser.parse(logText)
                            if (parsed.hasCredentials) {
                                credentials = parsed
                                credentialSource = "logs"
                                break
                            }
                        }
                    } catch (_: Exception) { }
                }
            }
        }

        // Build DevModeData
        val devMode = DevModeData(
            runId              = run.id,
            jobId              = jobId,
            checkRunId         = checkRunId,
            workflowId         = run.workflowId,
            currentStep        = stepStatus,
            currentApiEndpoint = repo.lastEndpoint,
            rateLimit          = repo.lastRateLimit,
            lastHttpCode       = repo.lastHttpCode,
            lastPollMs         = System.currentTimeMillis(),
            credentialSource   = credentialSource,
            annotationCount    = annotationCount,
            lastETag           = lastRunETag,
        )

        _state.value = _state.value.copy(
            credentials      = credentials,
            credentialSource = credentialSource,
            stepStatus       = stepStatus,
            devMode          = devMode,
        )
    }

    // ── Background polling ────────────────────────────────────────────────────

    private fun startPolling(runId: Long) {
        pollJob?.cancel()
        credentialsFound = false
        lastRunETag = null
        lastRunUpdatedAt = null
        var backoffAttempt = 0

        pollJob = viewModelScope.launch {
            while (isActive) {
                val delayMs = if (credentialsFound) nextBackoffInterval(backoffAttempt++) else 5_000L
                delay(delayMs)
                try {
                    val creds = store.load()

                    // Conditional fetch
                    val condResult = repo.getWorkflowRunConditional(creds, runId, lastRunETag)
                    if (condResult.notModified) {
                        // Only update poll timestamp
                        _state.value = _state.value.copy(
                            devMode = _state.value.devMode.copy(
                                lastPollMs = System.currentTimeMillis(),
                                rateLimit = repo.lastRateLimit,
                                lastHttpCode = repo.lastHttpCode,
                                lastETag = lastRunETag,
                            )
                        )
                        continue
                    }

                    val run = condResult.data ?: continue
                    lastRunETag = condResult.etag

                    // Check if updated_at actually changed
                    val updatedAtChanged = run.updatedAt != lastRunUpdatedAt
                    lastRunUpdatedAt = run.updatedAt

                    _state.value = _state.value.copy(run = run)

                    if (updatedAtChanged) {
                        fetchCredentials(creds, run)
                    } else {
                        // Only update poll timestamp
                        _state.value = _state.value.copy(
                            devMode = _state.value.devMode.copy(
                                lastPollMs = System.currentTimeMillis(),
                                rateLimit = repo.lastRateLimit,
                                lastHttpCode = repo.lastHttpCode,
                                lastETag = lastRunETag,
                            )
                        )
                    }

                    if (run.status == "completed") {
                        WorkflowNotificationWorker.cancel(getApplication(), runId)
                        break
                    }
                } catch (_: Exception) { /* keep polling silently */ }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        pollJob?.cancel()
    }
}
