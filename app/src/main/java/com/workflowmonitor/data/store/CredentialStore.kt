package com.workflowmonitor.data.store

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

data class Credentials(
    val pat: String = "",
    val owner: String = "",
    val repo: String = "",
    val branch: String = "main",
) {
    val isConfigured get() = pat.isNotBlank() && owner.isNotBlank() && repo.isNotBlank()
}

class CredentialStore(context: Context) {

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "workflow_monitor_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun save(credentials: Credentials) {
        prefs.edit()
            .putString(KEY_PAT, credentials.pat)
            .putString(KEY_OWNER, credentials.owner)
            .putString(KEY_REPO, credentials.repo)
            .putString(KEY_BRANCH, credentials.branch)
            .apply()
    }

    fun load(): Credentials = Credentials(
        pat    = prefs.getString(KEY_PAT, "") ?: "",
        owner  = prefs.getString(KEY_OWNER, "") ?: "",
        repo   = prefs.getString(KEY_REPO, "") ?: "",
        branch = prefs.getString(KEY_BRANCH, "main") ?: "main",
    )

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_PAT    = "github_pat"
        private const val KEY_OWNER  = "github_owner"
        private const val KEY_REPO   = "github_repo"
        private const val KEY_BRANCH = "github_branch"
    }
}
