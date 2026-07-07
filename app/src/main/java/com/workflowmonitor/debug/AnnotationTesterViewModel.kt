package com.workflowmonitor.debug

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.workflowmonitor.data.api.GitHubRepository
import com.workflowmonitor.data.model.CheckAnnotation
import com.workflowmonitor.data.store.CredentialStore
import com.workflowmonitor.data.store.Credentials
import com.workflowmonitor.util.LogParser
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// ── UI State ──────────────────────────────────────────────────────────────────

data class CheckRunSummary(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String?,
    val annotationCount: Int,
)

data class LogEntry(
    val time: String,
    val message: String,
    val isError: Boolean = false,
    val isSuccess: Boolean = false,
)

data class AnnotationTesterUiState(
    // Inputs (pre-filled from CredentialStore)
    val pat: String = "",
    val owner: String = "",
    val repo: String = "",
    val commitSha: String = "",

    // Poll state
    val running: Boolean = false,
    val autoPolling: Boolean = false,
    val pollCount: Int = 0,

    // Results
    val checkRuns: List<CheckRunSummary> = emptyList(),
    val rawAnnotations: List<CheckAnnotation> = emptyList(),
    val rdpAnnotations: List<CheckAnnotation> = emptyList(),
    val parserResult: String = "",
    val hasCredentials: Boolean = false,

    // Activity log (capped at 200 lines)
    val log: List<LogEntry> = emptyList(),
    val error: String? = null,
)

// ── ViewModel ─────────────────────────────────────────────────────────────────

class AnnotationTesterViewModel(app: Application) : AndroidViewModel(app) {

    private val credentialStore = CredentialStore(app)
    private val gitHub = GitHubRepository()

    private val _state = MutableStateFlow(AnnotationTesterUiState())
    val state: StateFlow<AnnotationTesterUiState> = _state

    private var pollJob: Job? = null
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())

    init {
        val saved = credentialStore.load()
        _state.value = _state.value.copy(
            pat   = saved.pat,
            owner = saved.owner,
            repo  = saved.repo,
        )
    }

    // ── Input handlers ────────────────────────────────────────────────────────

    fun onPatChange(v: String)       { _state.value = _state.value.copy(pat = v) }
    fun onOwnerChange(v: String)     { _state.value = _state.value.copy(owner = v) }
    fun onRepoChange(v: String)      { _state.value = _state.value.copy(repo = v) }
    fun onCommitShaChange(v: String) { _state.value = _state.value.copy(commitSha = v.trim()) }
    fun clearError()                 { _state.value = _state.value.copy(error = null) }

    // ── Single poll ───────────────────────────────────────────────────────────

    fun runOnce() {
        val s = _state.value
        if (!validateInputs(s)) return
        viewModelScope.launch {
            _state.value = _state.value.copy(running = true, error = null)
            try {
                performPoll(buildCreds(s), s.commitSha.trim())
            } catch (e: Exception) {
                addLog("ERROR: ${e.message}", isError = true)
                _state.value = _state.value.copy(error = e.message, running = false)
            }
        }
    }

    // ── Auto-poll every 5 seconds ─────────────────────────────────────────────

    fun startAutoPoll() {
        val s = _state.value
        if (!validateInputs(s)) return
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            _state.value = _state.value.copy(autoPolling = true, pollCount = 0, error = null)
            val creds = buildCreds(s)
            val sha   = s.commitSha.trim()
            while (isActive) {
                try {
                    performPoll(creds, sha)
                } catch (e: Exception) {
                    addLog("Poll error: ${e.message}", isError = true)
                }
                if (_state.value.hasCredentials) {
                    addLog("✅ Credentials confirmed — stopping auto-poll.", isSuccess = true)
                    break
                }
                delay(5_000)
            }
            _state.value = _state.value.copy(autoPolling = false, running = false)
        }
    }

    fun stopAutoPoll() {
        pollJob?.cancel()
        _state.value = _state.value.copy(autoPolling = false, running = false)
        addLog("Auto-poll stopped by user.")
    }

    fun clearLog() {
        _state.value = _state.value.copy(log = emptyList())
    }

    // ── Core logic ────────────────────────────────────────────────────────────

    private suspend fun performPoll(creds: Credentials, sha: String) {
        val pollNum = _state.value.pollCount + 1
        _state.value = _state.value.copy(running = true, pollCount = pollNum)

        addLog("")
        addLog("─── Poll #$pollNum @ ${now()} ───")

        // 1. List check runs for this commit SHA
        val endpoint = "GET /repos/${creds.owner}/${creds.repo}/commits/${sha.take(7)}…/check-runs"
        addLog(endpoint)

        val checkRunList = try {
            gitHub.getCheckRunsForCommit(creds, sha)
        } catch (e: Exception) {
            addLog("  ✗ ${e.message}", isError = true)
            _state.value = _state.value.copy(running = false)
            return
        }

        if (checkRunList.isEmpty()) {
            addLog("  → 0 check runs found. Has the workflow started yet?", isError = true)
            _state.value = _state.value.copy(running = false, checkRuns = emptyList())
            return
        }

        addLog("  → ${checkRunList.size} check run(s):")
        checkRunList.forEach { cr ->
            addLog("    [${cr.id}] \"${cr.name}\"  status=${cr.status}  conclusion=${cr.conclusion ?: "—"}")
        }

        // 2. Fetch annotations for each check run
        val allAnnotations  = mutableListOf<CheckAnnotation>()
        val summaries       = mutableListOf<CheckRunSummary>()

        for (cr in checkRunList) {
            addLog("  GET /check-runs/${cr.id}/annotations")
            val annotations = try {
                gitHub.getAnnotationsForCheckRun(creds, cr.id)
            } catch (e: Exception) {
                addLog("    ✗ ${e.message}", isError = true)
                emptyList()
            }
            addLog("    → ${annotations.size} annotation(s) on this check run")
            annotations.forEach { ann ->
                addLog("      title=${ann.title ?: "null"}  msg=\"${ann.message.take(80)}\"")
            }
            allAnnotations.addAll(annotations)
            summaries.add(
                CheckRunSummary(
                    id              = cr.id,
                    name            = cr.name,
                    status          = cr.status,
                    conclusion      = cr.conclusion,
                    annotationCount = annotations.size,
                )
            )
        }

        // 3. Filter RDP-specific annotations
        val rdpAnnotations = allAnnotations.filter {
            it.title?.uppercase() == "RDP_CREDENTIALS"
        }
        addLog("  RDP_CREDENTIALS annotations: ${rdpAnnotations.size} / ${allAnnotations.size} total")

        // 4. Parse
        val parsed = LogParser.parseFromAnnotations(allAnnotations)
        val parserText = buildString {
            appendLine("hasCredentials : ${parsed.hasCredentials}")
            appendLine("address        : ${parsed.address ?: "null"}")
            appendLine("username       : ${parsed.username ?: "null"}")
            appendLine("password       : ${if (parsed.password != null) "****** (present, ${parsed.password.length} chars)" else "null"}")
        }.trimEnd()

        if (parsed.hasCredentials) {
            addLog("  ✅ PARSER SUCCESS — credentials are live!", isSuccess = true)
        } else if (rdpAnnotations.isNotEmpty()) {
            addLog("  ⚠️  RDP annotations present but incomplete — waiting for all fields.", isError = true)
        } else {
            addLog("  ⏳ No RDP_CREDENTIALS annotations yet.")
        }

        _state.value = _state.value.copy(
            running          = false,
            checkRuns        = summaries,
            rawAnnotations   = allAnnotations,
            rdpAnnotations   = rdpAnnotations,
            parserResult     = parserText,
            hasCredentials   = parsed.hasCredentials,
        )
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private fun validateInputs(s: AnnotationTesterUiState): Boolean {
        return if (s.pat.isBlank() || s.owner.isBlank() || s.repo.isBlank() || s.commitSha.isBlank()) {
            _state.value = s.copy(error = "Fill in PAT, Owner, Repo, and Commit SHA.")
            false
        } else true
    }

    private fun buildCreds(s: AnnotationTesterUiState) =
        Credentials(pat = s.pat.trim(), owner = s.owner.trim(), repo = s.repo.trim())

    private fun now(): String = timeFmt.format(Instant.now())

    private fun addLog(message: String, isError: Boolean = false, isSuccess: Boolean = false) {
        val entry   = LogEntry(time = now(), message = message, isError = isError, isSuccess = isSuccess)
        val current = _state.value.log
        val updated = if (current.size >= 200) current.drop(1) + entry else current + entry
        _state.value = _state.value.copy(log = updated)
    }

    override fun onCleared() {
        super.onCleared()
        pollJob?.cancel()
    }
}
