package com.workflowmonitor.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
    onSaved: () -> Unit,
    onNavigateAnnotationTester: () -> Unit = {},
    vm: SetupViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.saved) {
        if (state.saved) { vm.clearSaved(); onSaved() }
    }

    if (state.error != null) {
        AlertDialog(
            onDismissRequest = vm::clearError,
            title = { Text("Error") },
            text  = { Text(state.error ?: "") },
            confirmButton = { TextButton(onClick = vm::clearError) { Text("OK") } },
        )
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Setup") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            Text("Configure your GitHub repository connection.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)

            // PAT
            Spacer(Modifier.height(8.dp))
            Text("GitHub Personal Access Token",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = state.pat,
                onValueChange = vm::onPatChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("ghp_xxxxxxxxxxxxxxxxxxxx") },
                visualTransformation = if (state.showPat) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = vm::toggleShowPat) {
                        Icon(
                            if (state.showPat) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (state.showPat) "Hide" else "Show",
                        )
                    }
                },
                singleLine = true,
            )
            OutlinedButton(
                onClick = vm::validatePat,
                enabled = !state.validating,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.validating) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text("Validate Token")
            }
            if (state.validatedUser != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        "Authenticated as @${state.validatedUser}",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            // Owner
            Spacer(Modifier.height(4.dp))
            Text("Repository Owner",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = state.owner,
                onValueChange = vm::onOwnerChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("e.g. octocat") },
                singleLine = true,
            )

            // Repo
            Text("Repository Name",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = state.repo,
                onValueChange = vm::onRepoChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("e.g. my-rdp-repo") },
                singleLine = true,
            )

            // Branch
            Text("Default Branch",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = state.branch,
                onValueChange = vm::onBranchChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("main") },
                singleLine = true,
            )

            // Supabase Config
            Spacer(Modifier.height(4.dp))
            HorizontalDivider()
            Spacer(Modifier.height(4.dp))
            Text("Supabase Integration (Optional)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary)
            Text("Using Supabase bypasses GitHub API rate limits and updates in real-time.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)

            Spacer(Modifier.height(4.dp))
            Text("Supabase URL",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = state.supabaseUrl,
                onValueChange = vm::onSupabaseUrlChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("e.g. https://xyz.supabase.co") },
                singleLine = true,
            )

            Text("Supabase Anon Key",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = state.supabaseKey,
                onValueChange = vm::onSupabaseKeyChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("your-anon-key") },
                singleLine = true,
            )

            // Annotation Tester shortcut
            Spacer(Modifier.height(4.dp))
            HorizontalDivider()
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick  = onNavigateAnnotationTester,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("🔬 Test Annotations API")
            }
            Text(
                "Verify that GitHub Checks API annotations are readable for a given commit SHA.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Save
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = vm::save,
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                if (state.saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                else Text("Save Configuration")
            }

            TextButton(
                onClick = vm::clear,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Clear Saved Credentials", color = MaterialTheme.colorScheme.error)
            }

            Text(
                "Your PAT is stored securely using Android EncryptedSharedPreferences.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}
