package com.workflowmonitor.util

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Smart RDP launcher with Play Store fallback.
 *
 * Flow:
 * 1. Try launching via `rdp://` URI scheme
 * 2. Try launching the Microsoft Remote Desktop app directly
 * 3. Open Play Store listing for Microsoft Remote Desktop
 * 4. Fallback to Play Store web URL
 */
object RdpLauncher {

    private const val RDP_PACKAGE = "com.microsoft.rdc.androidx"

    enum class LaunchResult {
        /** Successfully launched RDP connection via rdp:// intent */
        LAUNCHED,
        /** Opened the RDP app but couldn't pass the address */
        LAUNCHED_APP_ONLY,
        /** Redirected to Play Store to install the app */
        OPENED_PLAY_STORE,
    }

    fun launch(context: Context, address: String): LaunchResult {
        // 1. Try rdp:// URI scheme (Microsoft Remote Desktop handles this)
        try {
            val rdpUri = Uri.parse("rdp://full%20address=s:$address")
            val rdpIntent = Intent(Intent.ACTION_VIEW, rdpUri).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            @Suppress("DEPRECATION")
            if (rdpIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(rdpIntent)
                return LaunchResult.LAUNCHED
            }
        } catch (_: Exception) { /* intent resolution failed */ }

        // 2. Try launching Microsoft Remote Desktop directly
        try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(RDP_PACKAGE)
            if (launchIntent != null) {
                launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                context.startActivity(launchIntent)
                return LaunchResult.LAUNCHED_APP_ONLY
            }
        } catch (_: Exception) { /* package not found */ }

        // 3. Open Play Store
        try {
            val playUri = Uri.parse("market://details?id=$RDP_PACKAGE")
            val playIntent = Intent(Intent.ACTION_VIEW, playUri).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            @Suppress("DEPRECATION")
            if (playIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(playIntent)
                return LaunchResult.OPENED_PLAY_STORE
            }
        } catch (_: Exception) { /* no Play Store */ }

        // 4. Fallback to Play Store web
        val webUri = Uri.parse("https://play.google.com/store/apps/details?id=$RDP_PACKAGE")
        context.startActivity(Intent(Intent.ACTION_VIEW, webUri).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        })
        return LaunchResult.OPENED_PLAY_STORE
    }
}
