package com.workflowmonitor.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.workflowmonitor.data.api.GitHubRepository
import com.workflowmonitor.data.store.CredentialStore
import com.workflowmonitor.data.store.Credentials
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class SetupUiState(
    val pat: String = "",
    val owner: String = "",
    val repo: String = "",
    val branch: String = "main",
    val supabaseUrl: String = "",
    val supabaseKey: String = "",
    val showPat: Boolean = false,
    val validating: Boolean = false,
    val saving: Boolean = false,
    val validatedUser: String? = null,
    val error: String? = null,
    val saved: Boolean = false,
)

class SetupViewModel(app: Application) : AndroidViewModel(app) {

    private val store = CredentialStore(app)
    private val repo  = GitHubRepository()

    private val _state = MutableStateFlow(SetupUiState())
    val state: StateFlow<SetupUiState> = _state

    init {
        val creds = store.load()
        _state.value = _state.value.copy(
            pat         = creds.pat,
            owner       = creds.owner,
            repo        = creds.repo,
            branch      = creds.branch,
            supabaseUrl = creds.supabaseUrl,
            supabaseKey = creds.supabaseKey,
        )
    }

    fun onPatChange(v: String)         { _state.value = _state.value.copy(pat = v, validatedUser = null) }
    fun onOwnerChange(v: String)       { _state.value = _state.value.copy(owner = v) }
    fun onRepoChange(v: String)        { _state.value = _state.value.copy(repo = v) }
    fun onBranchChange(v: String)      { _state.value = _state.value.copy(branch = v) }
    fun onSupabaseUrlChange(v: String) { _state.value = _state.value.copy(supabaseUrl = v) }
    fun onSupabaseKeyChange(v: String) { _state.value = _state.value.copy(supabaseKey = v) }
    fun toggleShowPat()                { _state.value = _state.value.copy(showPat = !_state.value.showPat) }
    fun clearError()                   { _state.value = _state.value.copy(error = null) }
    fun clearSaved()                   { _state.value = _state.value.copy(saved = false) }

    fun validatePat() {
        val pat = _state.value.pat.trim()
        if (pat.isBlank()) { _state.value = _state.value.copy(error = "Please enter your GitHub PAT."); return }
        viewModelScope.launch {
            _state.value = _state.value.copy(validating = true, error = null)
            try {
                val user = repo.validatePat(pat)
                _state.value = _state.value.copy(validatedUser = user.login)
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = "Invalid PAT: ${e.message}")
            } finally {
                _state.value = _state.value.copy(validating = false)
            }
        }
    }

    fun save() {
        val s = _state.value
        if (s.pat.isBlank() || s.owner.isBlank() || s.repo.isBlank()) {
            _state.value = s.copy(error = "Please fill in all GitHub fields."); return
        }
        viewModelScope.launch {
            _state.value = s.copy(saving = true, error = null)
            try {
                store.save(
                    Credentials(
                        pat         = s.pat.trim(),
                        owner       = s.owner.trim(),
                        repo        = s.repo.trim(),
                        branch      = s.branch.trim().ifBlank { "main" },
                        supabaseUrl = s.supabaseUrl.trim(),
                        supabaseKey = s.supabaseKey.trim(),
                    )
                )
                _state.value = _state.value.copy(saved = true)
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = "Save failed: ${e.message}")
            } finally {
                _state.value = _state.value.copy(saving = false)
            }
        }
    }

    fun clear() {
        store.clear()
        _state.value = SetupUiState()
    }
}
