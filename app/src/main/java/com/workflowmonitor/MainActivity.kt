package com.workflowmonitor

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.workflowmonitor.data.store.SettingsStore
import com.workflowmonitor.debug.AnnotationTesterScreen
import com.workflowmonitor.notification.NotificationHelper
import com.workflowmonitor.ui.screens.DashboardScreen
import com.workflowmonitor.ui.screens.RunDetailScreen
import com.workflowmonitor.ui.screens.SettingsScreen
import com.workflowmonitor.ui.screens.SetupScreen
import com.workflowmonitor.ui.screens.WorkflowSessionScreen
import com.workflowmonitor.ui.theme.WorkflowMonitorTheme

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* granted or denied */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Create notification channel (idempotent)
        NotificationHelper(this).createChannel()

        // Request notification permission on Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val settingsStore = SettingsStore(this)

        setContent {
            val settings by settingsStore.settings
                .collectAsStateWithLifecycle(initialValue = com.workflowmonitor.data.store.AppSettings())

            WorkflowMonitorTheme(darkTheme = settings.darkMode) {
                val navController = rememberNavController()

                NavHost(navController = navController, startDestination = "dashboard") {

                    composable("dashboard") {
                        DashboardScreen(
                            onNavigateSetup = { navController.navigate("setup") },
                            onNavigateSettings = { navController.navigate("settings") },
                            onNavigateRunDetail = { runId, workflowId ->
                                navController.navigate("run_detail/$runId/$workflowId")
                            },
                            onNavigateLiveSession = { runId ->
                                navController.navigate("live_session/$runId")
                            },
                        )
                    }

                    composable("setup") {
                        SetupScreen(
                            onSaved = { navController.popBackStack() },
                            onNavigateAnnotationTester = { navController.navigate("annotation_tester") },
                        )
                    }

                    composable("settings") {
                        SettingsScreen(
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable("annotation_tester") {
                        AnnotationTesterScreen(
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(
                        route = "run_detail/{runId}/{workflowId}",
                        arguments = listOf(
                            navArgument("runId")      { type = NavType.LongType },
                            navArgument("workflowId") { type = NavType.LongType },
                        ),
                    ) { backStack ->
                        val runId      = backStack.arguments!!.getLong("runId")
                        val workflowId = backStack.arguments!!.getLong("workflowId")
                        RunDetailScreen(
                            runId      = runId,
                            workflowId = workflowId,
                            onBack     = { navController.popBackStack() },
                        )
                    }

                    composable(
                        route = "live_session/{runId}",
                        arguments = listOf(
                            navArgument("runId") { type = NavType.LongType },
                        ),
                    ) { backStack ->
                        val runId = backStack.arguments!!.getLong("runId")
                        WorkflowSessionScreen(
                            runId  = runId,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
        }
    }
}
