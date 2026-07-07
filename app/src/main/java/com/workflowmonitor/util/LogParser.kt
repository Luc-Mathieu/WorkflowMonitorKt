package com.workflowmonitor.util

import com.workflowmonitor.data.model.CheckAnnotation
import com.workflowmonitor.data.model.RdpCredentials
import com.workflowmonitor.data.model.TimeComponents
import java.time.Instant
import java.time.temporal.ChronoUnit

object LogParser {

    // ── Marker-based parsing (primary, used with annotations and logs) ────────
    // Workflow must emit:
    //   echo "::notice title=RDP_CREDENTIALS::===RDP_START==="
    //   echo "::notice title=RDP_CREDENTIALS::ADDRESS=1.2.3.4"
    //   echo "::notice title=RDP_CREDENTIALS::USERNAME=RDP"
    //   echo "::notice title=RDP_CREDENTIALS::PASSWORD=secret"
    //   echo "::notice title=RDP_CREDENTIALS::===RDP_END==="
    private val MARKER_BLOCK_RE = Regex(
        """===RDP_START===(.*?)===RDP_END===""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val FIELD_RE = Regex("""^(ADDRESS|USERNAME|PASSWORD|STATUS)=(.+)$""", RegexOption.MULTILINE)

    // ── Fallback log-based patterns (used when marker block not found) ────────
    private val ADDRESS_RE  = Regex("""(?:^|\n)[^\n]*Address[:\s]+([0-9]{1,3}(?:\.[0-9]{1,3}){3}(?::[0-9]+)?)""", RegexOption.IGNORE_CASE)
    private val USERNAME_RE = Regex("""(?:^|\n)[^\n]*Username[:\s]+(\S+)""", RegexOption.IGNORE_CASE)
    private val PASSWORD_RE = Regex("""(?:^|\n)[^\n]*Password[:\s]+(?:User:\s*RDP\s*\|\s*Password:\s*)?(\S+)""", RegexOption.IGNORE_CASE)
    private val HEARTBEAT_RE = Regex("""\[(\d{2}/\d{2}/\d{4}\s+\d{2}:\d{2}:\d{2})\]\s*RDP\s*Active""", RegexOption.IGNORE_CASE)

    /**
     * Parse RDP credentials from GitHub job log text.
     * Tries marker-based parsing first, falls back to heuristic patterns.
     */
    fun parse(logText: String): RdpCredentials {
        val creds = parseMarkerBlock(logText) ?: parseFallback(logText)
        val heartbeats = HEARTBEAT_RE.findAll(logText).toList()
        return creds.copy(
            lastHeartbeat  = heartbeats.lastOrNull()?.groupValues?.get(1),
            heartbeatCount = heartbeats.size,
            hasCredentials = creds.address != null && creds.username != null && creds.password != null,
        )
    }

    /**
     * Parse RDP credentials from GitHub Checks API annotations.
     * Looks for annotations with title "RDP_CREDENTIALS" and assembles the block.
     * Handles CRLF, LF, leading/trailing whitespace, and STATUS field.
     */
    fun parseFromAnnotations(annotations: List<CheckAnnotation>): RdpCredentials {
        val rdpMessages = annotations
            .filter { it.title?.uppercase() == "RDP_CREDENTIALS" }
            .map { it.message.trim().replace("\r\n", "\n").replace("\r", "\n") }

        if (rdpMessages.isEmpty()) {
            return RdpCredentials(null, null, null, null, 0, false)
        }

        // Join all messages into one block and try marker parsing first
        val combined = rdpMessages.joinToString("\n")
        val fromMarker = parseMarkerBlock(combined)
        if (fromMarker != null) {
            return fromMarker.copy(
                hasCredentials = fromMarker.address != null &&
                    fromMarker.username != null &&
                    fromMarker.password != null,
            )
        }

        // Fallback: each CheckAnnotation message may be a single KEY=VALUE line
        var address: String? = null
        var username: String? = null
        var password: String? = null
        var status: String? = null
        for (msg in rdpMessages) {
            val trimmed = msg.trim()
            when {
                trimmed.startsWith("ADDRESS=", ignoreCase = true)  -> address  = trimmed.substringAfter("=").trim()
                trimmed.startsWith("USERNAME=", ignoreCase = true) -> username = trimmed.substringAfter("=").trim()
                trimmed.startsWith("PASSWORD=", ignoreCase = true) -> password = trimmed.substringAfter("=").trim()
                trimmed.startsWith("STATUS=", ignoreCase = true)   -> status   = trimmed.substringAfter("=").trim()
            }
        }
        return RdpCredentials(
            address        = address,
            username       = username,
            password       = password,
            lastHeartbeat  = null,
            heartbeatCount = 0,
            hasCredentials = address != null && username != null && password != null,
            status         = status,
        )
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private fun parseMarkerBlock(text: String): RdpCredentials? {
        // Normalise CRLF/CR before regex so DOT_MATCHES_ALL works across platforms
        val normalised = text.replace("\r\n", "\n").replace("\r", "\n")
        val block = MARKER_BLOCK_RE.find(normalised)?.groupValues?.get(1) ?: return null
        var address: String? = null
        var username: String? = null
        var password: String? = null
        var status: String? = null
        FIELD_RE.findAll(block).forEach { m ->
            when (m.groupValues[1].uppercase()) {
                "ADDRESS"  -> address  = m.groupValues[2].trim()
                "USERNAME" -> username = m.groupValues[2].trim()
                "PASSWORD" -> password = m.groupValues[2].trim()
                "STATUS"   -> status   = m.groupValues[2].trim()
            }
        }
        if (address == null && username == null && password == null) return null
        return RdpCredentials(address, username, password, null, 0, false, status)
    }

    private fun parseFallback(text: String): RdpCredentials {
        val address  = ADDRESS_RE.find(text)?.groupValues?.get(1)?.trim()
        val username = USERNAME_RE.find(text)?.groupValues?.get(1)?.trim()
        val password = PASSWORD_RE.find(text)?.groupValues?.get(1)?.trim()
        return RdpCredentials(address, username, password, null, 0, false)
    }

    // ── Step-status helpers ───────────────────────────────────────────────────

    /**
     * Given the list of jobs for a workflow run, return a human-readable string
     * for the currently executing step (used in the live session UI).
     */
    fun parseStepStatus(jobs: List<com.workflowmonitor.data.model.Job>): String? {
        // First: find an in_progress job with an in_progress step
        for (job in jobs) {
            if (job.status != "in_progress") continue
            val runningStep = job.steps.firstOrNull { it.status == "in_progress" }
            if (runningStep != null) return mapStepName(runningStep.name)
        }
        // Fallback: return the last completed step name
        for (job in jobs) {
            val lastDone = job.steps.lastOrNull { it.conclusion != null }
            if (lastDone != null) return mapStepName(lastDone.name)
        }
        return null
    }

    private fun mapStepName(name: String): String {
        val lower = name.lowercase()
        return when {
            "publish" in lower && ("credential" in lower || "connection" in lower || "detail" in lower)
                -> "Publishing Credentials"
            "verify" in lower && "rdp" in lower  -> "Verifying RDP"
            "tailscale" in lower && ("ip" in lower || "get" in lower || "obtain" in lower)
                -> "Obtaining IP"
            "tailscale" in lower                 -> "Installing Tailscale"
            "user" in lower && ("create" in lower || "rdp" in lower)
                -> "Creating User"
            "maintain" in lower                  -> "Maintaining Connection"
            "configure" in lower || ("set up" in lower && "window" in lower)
                -> "Configuring Windows"
            "ready" in lower && "rdp" in lower   -> "Ready"
            else -> name
        }
    }

    // ── Time helpers ──────────────────────────────────────────────────────────

    fun calcElapsed(startedAt: String?): TimeComponents {
        if (startedAt == null) return TimeComponents(0, 0, 0, 0)
        val start = Instant.parse(startedAt)
        val totalSeconds = ChronoUnit.SECONDS.between(start, Instant.now()).coerceAtLeast(0)
        return secondsToHMS(totalSeconds)
    }

    fun calcRemaining(startedAt: String?, timeoutMinutes: Long = 3600): TimeComponents {
        if (startedAt == null) return secondsToHMS(timeoutMinutes * 60)
        val start = Instant.parse(startedAt)
        val elapsed = ChronoUnit.SECONDS.between(start, Instant.now())
        val remaining = timeoutMinutes * 60 - elapsed
        if (remaining <= 0) return TimeComponents(0, 0, 0, 0, expired = true)
        return secondsToHMS(remaining)
    }

    fun formatDuration(t: TimeComponents): String = buildString {
        if (t.hours > 0) append("${t.hours}h ")
        if (t.minutes > 0) append("${t.minutes}m ")
        append("${t.seconds}s")
    }.trim()

    private fun secondsToHMS(total: Long): TimeComponents {
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return TimeComponents(h, m, s, total)
    }
}
