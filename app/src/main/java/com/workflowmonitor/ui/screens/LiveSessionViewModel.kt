package com.workflowmonitor.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.workflowmonitor.data.api.GitHubRepository
import com.workflowmonitor.data.api.SupabaseClientManager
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
import com.google.gson.JsonParser
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.PostgrestAction
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// ── UI State ──────────────────────────────────────────────────────────────────

data class LiveSessionUiState(
    val loading: Boolean = true,
    val run: WorkflowRun? = null,
    val credentials: RdpCredentials? = null,
    val stepStatus: String? = null,
    val credentialSource: String? = null,
    val developerModeEnabled: Boolean = false,
    val devMode: DevModeData = DevModeData(),
    val error: String? = null,
    val passwordVisible: Boolean = false,
    val copyMessage: String? = null,
)

// ── ViewModel ─────────────────────────────────────────────────────────────────

class LiveSessionViewModel(app: Application) : AndroidViewModel(app) {

    private val credentialStore = CredentialStore(app)
    private val repo = GitHubRepository()
    private val notifier = NotificationHelper(app)

    private val _state = MutableStateFlow(LiveSessionUiState())
    val state: StateFlow<LiveSessionUiState> = _state

    private var pollJob: Job? = null
    private var supabaseJob: Job? = null
    private var supabaseActive = false
    private var currentRunId: Long = -1L
    private var credentialsFound = false
    private var notifiedReady = false
    private var notifiedTimeoutWarning = false

    // ETag for conditional polling
    private var lastRunETag: String? = null
    private var lastRunUpdatedAt: String? = null

    // Backoff schedule after credentials are found
    private val backoffIntervals = listOf(5_000L, 5_000L, 5_000L, 10_000L, 10_000L, 15_000L, 20_000L)
    private fun nextBackoffInterval(attempt: Int): Long = backoffIntervals.getOrElse(attempt) { 30_000L }

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    fun start(runId: Long) {
        if (currentRunId == runId && pollJob?.isActive == true) return
        currentRunId = runId
        credentialsFound = false
        notifiedReady = false
        notifiedTimeoutWarning = false
        lastRunETag = null
        lastRunUpdatedAt = null
        var backoffAttempt = 0

        val creds = credentialStore.load()
        if (!creds.isConfigured) {
            _state.value = _state.value.copy(
                loading = false,
                error = "GitHub credentials not configured. Go to Setup and enter your PAT, Owner, and Repo.",
            )
            return
        }

        supabaseJob?.cancel()
        supabaseActive = false
        if (creds.isSupabaseConfigured) {
            supabaseJob = viewModelScope.launch {
                try {
                    val client = SupabaseClientManager.getClient(creds.supabaseUrl, creds.supabaseKey)
                    
                    // 1. One-time initial fetch
                    val response = client.postgrest["workflow_sessions"].select {
                        filter {
                            eq("run_id", runId)
                        }
                    }
                    val initialData = response.bodyAsText()
                    val parsedCreds = parseSupabaseCredentials(initialData)
                    if (parsedCreds != null) {
                        supabaseActive = true
                        _state.value = _state.value.copy(
                            credentials = parsedCreds,
                            credentialSource = "supabase"
                        )
                        if (parsedCreds.hasCredentials) {
                            credentialsFound = true
                        }
                        if (parsedCreds.status == "READY" && !notifiedReady) {
                            notifiedReady = true
                            notifier.notifyWorkflowReady(runId)
                        }
                    } else {
                        supabaseActive = true
                    }

                    // 2. Realtime subscription
                    val channel = client.realtime.createChannel("run_$runId")
                    val changeFlow = channel.postgresChangeFlow<PostgrestAction>(schema = "public") {
                        table = "workflow_sessions"
                        filter = "run_id=eq.$runId"
                    }
                    channel.subscribe()
                    changeFlow.collect { action ->
                        val record = when (action) {
                            is PostgrestAction.Insert -> action.record.toString()
                            is PostgrestAction.Update -> action.record.toString()
                            else -> null
                        }
                        if (record != null) {
                            val newCreds = parseSupabaseCredentials(record)
                            if (newCreds != null) {
                                supabaseActive = true
                                if (newCreds.hasCredentials) {
                                    credentialsFound = true
                                }
                                _state.value = _state.value.copy(
                                    credentials = newCreds,
                                    credentialSource = "supabase"
                                )
                                if (newCreds.status == "READY" && !notifiedReady) {
                                    notifiedReady = true
                                    notifier.notifyWorkflowReady(runId)
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    supabaseActive = false
                    _state.value = _state.value.copy(
                        error = "Supabase connection failed: ${e.message}. Using GitHub polling fallback."
                    )
                }
            }
        }

        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)

            while (isActive) {
                try {
                    // ── 1. Conditional fetch of workflow run ────────────────────
                    val condResult = repo.getWorkflowRunConditional(creds, runId, lastRunETag)
                    val run: WorkflowRun
                    val dataChanged: Boolean

                    if (condResult.notModified) {
                        // 304 — nothing changed
                        run = _state.value.run ?: continue
                        dataChanged = false
                    } else {
                        run = condResult.data ?: continue
                        lastRunETag = condResult.etag
                        val updatedAtChanged = run.updatedAt != lastRunUpdatedAt
                        lastRunUpdatedAt = run.updatedAt
                        dataChanged = updatedAtChanged
                    }

                    // ── 2. Only do heavy work if data actually changed ─────────
                    var credentials = _state.value.credentials
                    var credentialSource = _state.value.credentialSource
                    var stepStatus = _state.value.stepStatus
                    var annotationCount = _state.value.devMode.annotationCount
                    var checkRunId: Long? = _state.value.devMode.checkRunId
                    var jobId: Long? = _state.value.devMode.jobId

                    if (dataChanged || _state.value.loading) {
                        // Fetch step status from jobs
                        stepStatus = try {
                            val jobs = repo.getRunJobs(creds, runId)
                            jobId = jobs.firstOrNull { it.status == "in_progress" }?.id
                                ?: jobs.lastOrNull()?.id
                            LogParser.parseStepStatus(jobs)
                        } catch (_: Exception) { stepStatus }

                        // Fetch annotations if Supabase is NOT active
                        if (!supabaseActive) {
                            when (run.status) {
                                "in_progress", "queued" -> {
                                    if (AnnotationFlags.USE_GITHUB_ANNOTATIONS) {
                                        try {
                                            val checkRuns = repo.getCheckRunsForCommit(creds, run.headSha)
                                            val allAnnotations = mutableListOf<CheckAnnotation>()

                                            for (cr in checkRuns) {
                                                checkRunId = cr.id
                                                val anns = try {
                                                    repo.getAnnotationsForCheckRun(creds, cr.id)
                                                } catch (_: Exception) { emptyList() }
                                                annotationCount += anns.size
                                                allAnnotations.addAll(anns)
                                            }
                                            annotationCount = allAnnotations.size

                                            val parsed = LogParser.parseFromAnnotations(allAnnotations)
                                            if (parsed.hasCredentials) {
                                                credentials = parsed
                                                credentialSource = "annotations"
                                                if (!credentialsFound) {
                                                    credentialsFound = true
                                                    backoffAttempt = 0
                                                }
                                                // Fire notification once
                                                if (!notifiedReady) {
                                                    notifiedReady = true
                                                    notifier.notifyWorkflowReady(runId)
                                                }
                                            }
                                        } catch (_: Exception) { /* network hiccup */ }
                                    }
                                }

                                "completed" -> {
                                    // Clear credentials when workflow ends
                                    credentials = null
                                    credentialSource = null
                                }
                            }
                        } else {
                            if (run.status == "completed") {
                                credentials = null
                                credentialSource = null
                            }
                        }

                        // 15-min timeout warning
                        if (!notifiedTimeoutWarning && run.runStartedAt != null) {
                            val remaining = LogParser.calcRemaining(run.runStartedAt, 3600)
                            if (remaining.totalSeconds in 1..900) {
                                notifiedTimeoutWarning = true
                                notifier.notifyTimeoutWarning(runId, (remaining.totalSeconds / 60).toInt())
                            }
                        }
                    }

                    // ── 3. Build DevModeData ───────────────────────────────────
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

                    // ── 4. Publish state ───────────────────────────────────────
                    _state.value = _state.value.copy(
                        loading          = false,
                        run              = run,
                        credentials      = credentials,
                        credentialSource = credentialSource,
                        stepStatus       = stepStatus,
                        devMode          = devMode,
                        error            = null,
                    )

                    // ── 5. Schedule WorkManager on first successful poll ───────
                    if (_state.value.loading.not() && run.status == "in_progress") {
                        WorkflowNotificationWorker.schedule(
                            context = getApplication(),
                            runId = runId,
                            startedAt = run.runStartedAt,
                        )
                    }

                    // ── 6. Stop on terminal state ──────────────────────────────
                    if (run.status == "completed") {
                        WorkflowNotificationWorker.cancel(getApplication(), runId)
                        break
                    }

                } catch (e: Exception) {
                    _state.value = _state.value.copy(
                        loading = false,
                        error   = "Network error: ${e.message}",
                    )
                    delay(10_000)
                    continue
                }

                val delayMs = if (credentialsFound) nextBackoffInterval(backoffAttempt++) else 5_000L
                delay(delayMs)
            }
        }
    }

    // ── User actions ──────────────────────────────────────────────────────────

    fun togglePasswordVisible() {
        _state.value = _state.value.copy(passwordVisible = !_state.value.passwordVisible)
    }

    fun toggleDeveloperMode() {
        _state.value = _state.value.copy(developerModeEnabled = !_state.value.developerModeEnabled)
    }

    fun showCopyMessage(msg: String) {
        _state.value = _state.value.copy(copyMessage = msg)
        viewModelScope.launch {
            delay(2_000)
            _state.value = _state.value.copy(copyMessage = null)
        }
    }

    fun clearError() { _state.value = _state.value.copy(error = null) }

    private fun parseSupabaseCredentials(jsonStr: String): RdpCredentials? {
        try {
            // If the query returns a list (e.g. from select), parse the first element
            val element = JsonParser.parseString(jsonStr)
            val json = if (element.isJsonArray) {
                val array = element.asJsonArray
                if (array.size() == 0) return null
                array.get(0).asJsonObject
            } else {
                element.asJsonObject
            }

            val address = if (json.has("address") && !json.get("address").isJsonNull) json.get("address").asString else null
            val username = if (json.has("username") && !json.get("username").isJsonNull) json.get("username").asString else null
            val password = if (json.has("password") && !json.get("password").isJsonNull) json.get("password").asString else null
            val status = if (json.has("status") && !json.get("status").isJsonNull) json.get("status").asString else null
            val heartbeatCount = if (json.has("heartbeat_count") && !json.get("heartbeat_count").isJsonNull) json.get("heartbeat_count").asInt else 0
            val lastHeartbeat = if (json.has("last_heartbeat") && !json.get("last_heartbeat").isJsonNull) json.get("last_heartbeat").asString else null

            return RdpCredentials(
                address = address,
                username = username,
                password = password,
                lastHeartbeat = lastHeartbeat,
                heartbeatCount = heartbeatCount,
                hasCredentials = address != null && username != null && password != null,
                status = status
            )
        } catch (e: Exception) {
            return null
        }
    }

    override fun onCleared() {
        super.onCleared()
        pollJob?.cancel()
        supabaseJob?.cancel()
    }
}
