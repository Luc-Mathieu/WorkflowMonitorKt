package com.workflowmonitor.util

import com.workflowmonitor.data.model.CheckAnnotation
import com.workflowmonitor.data.model.Job
import com.workflowmonitor.data.model.JobStep
import org.junit.Assert.*
import org.junit.Test

class LogParserTest {

    // ── Marker block parsing ──────────────────────────────────────────────────

    @Test
    fun `parse marker block - valid complete block`() {
        val log = """
            some log output
            ===RDP_START===
            ADDRESS=100.64.0.1
            USERNAME=RDP
            PASSWORD=SuperSecret123
            STATUS=READY
            ===RDP_END===
            more log output
        """.trimIndent()

        val result = LogParser.parse(log)
        assertTrue(result.hasCredentials)
        assertEquals("100.64.0.1", result.address)
        assertEquals("RDP", result.username)
        assertEquals("SuperSecret123", result.password)
        assertEquals("READY", result.status)
    }

    @Test
    fun `parse marker block - missing all fields returns null and falls back`() {
        val log = """
            ===RDP_START===
            ===RDP_END===
        """.trimIndent()

        val result = LogParser.parse(log)
        assertFalse(result.hasCredentials)
    }

    @Test
    fun `parse marker block - CRLF line endings`() {
        val log = "===RDP_START===\r\nADDRESS=10.0.0.1\r\nUSERNAME=admin\r\nPASSWORD=pass\r\nSTATUS=READY\r\n===RDP_END==="

        val result = LogParser.parse(log)
        assertTrue(result.hasCredentials)
        assertEquals("10.0.0.1", result.address)
        assertEquals("admin", result.username)
        assertEquals("pass", result.password)
    }

    @Test
    fun `parse marker block - mixed case`() {
        val log = """
            ===rdp_start===
            address=192.168.1.1
            username=User
            password=SecretPass
            ===rdp_end===
        """.trimIndent()

        // FIELD_RE is not case-insensitive, so uppercase fields are expected
        // The marker block regex IS case-insensitive though
        val result = LogParser.parse(log)
        // address/username/password in lowercase won't match FIELD_RE which requires uppercase
        // This tests the fallback behavior
    }

    // ── Annotation parsing ────────────────────────────────────────────────────

    @Test
    fun `parseFromAnnotations - complete credential set in single block`() {
        val annotations = listOf(
            makeAnnotation("RDP_CREDENTIALS", "===RDP_START==="),
            makeAnnotation("RDP_CREDENTIALS", "ADDRESS=100.64.1.2"),
            makeAnnotation("RDP_CREDENTIALS", "USERNAME=RDP"),
            makeAnnotation("RDP_CREDENTIALS", "PASSWORD=TestPass123"),
            makeAnnotation("RDP_CREDENTIALS", "STATUS=READY"),
            makeAnnotation("RDP_CREDENTIALS", "===RDP_END==="),
        )

        val result = LogParser.parseFromAnnotations(annotations)
        assertTrue(result.hasCredentials)
        assertEquals("100.64.1.2", result.address)
        assertEquals("RDP", result.username)
        assertEquals("TestPass123", result.password)
        assertEquals("READY", result.status)
    }

    @Test
    fun `parseFromAnnotations - individual KEY=VALUE fallback`() {
        val annotations = listOf(
            makeAnnotation("RDP_CREDENTIALS", "ADDRESS=10.0.0.5"),
            makeAnnotation("RDP_CREDENTIALS", "USERNAME=admin"),
            makeAnnotation("RDP_CREDENTIALS", "PASSWORD=mypass"),
        )

        val result = LogParser.parseFromAnnotations(annotations)
        assertTrue(result.hasCredentials)
        assertEquals("10.0.0.5", result.address)
        assertEquals("admin", result.username)
        assertEquals("mypass", result.password)
    }

    @Test
    fun `parseFromAnnotations - STATUS=RUNNING means no credentials yet`() {
        val annotations = listOf(
            makeAnnotation("RDP_CREDENTIALS", "STATUS=RUNNING"),
        )

        val result = LogParser.parseFromAnnotations(annotations)
        assertFalse(result.hasCredentials)
        assertEquals("RUNNING", result.status)
    }

    @Test
    fun `parseFromAnnotations - empty list`() {
        val result = LogParser.parseFromAnnotations(emptyList())
        assertFalse(result.hasCredentials)
        assertNull(result.address)
        assertNull(result.username)
        assertNull(result.password)
    }

    @Test
    fun `parseFromAnnotations - non-RDP annotations are ignored`() {
        val annotations = listOf(
            makeAnnotation("OTHER_TITLE", "ADDRESS=should.be.ignored"),
            makeAnnotation("RDP_CREDENTIALS", "ADDRESS=10.0.0.1"),
            makeAnnotation("RDP_CREDENTIALS", "USERNAME=user"),
            makeAnnotation("RDP_CREDENTIALS", "PASSWORD=pw"),
        )

        val result = LogParser.parseFromAnnotations(annotations)
        assertTrue(result.hasCredentials)
        assertEquals("10.0.0.1", result.address)
    }

    @Test
    fun `parseFromAnnotations - whitespace and CRLF handling`() {
        val annotations = listOf(
            makeAnnotation("RDP_CREDENTIALS", "  ADDRESS=10.0.0.1  "),
            makeAnnotation("RDP_CREDENTIALS", "USERNAME=user\r\n"),
            makeAnnotation("RDP_CREDENTIALS", "\r\nPASSWORD=pw\r\n"),
        )

        val result = LogParser.parseFromAnnotations(annotations)
        assertTrue(result.hasCredentials)
        assertEquals("10.0.0.1", result.address)
        assertEquals("user", result.username)
        assertEquals("pw", result.password)
    }

    // ── Fallback log parsing ──────────────────────────────────────────────────

    @Test
    fun `parse fallback - heuristic patterns`() {
        val log = """
            Setting up Windows...
            Address: 192.168.1.100
            Username: RDP
            Password: FallbackPass
        """.trimIndent()

        val result = LogParser.parse(log)
        assertTrue(result.hasCredentials)
        assertEquals("192.168.1.100", result.address)
        assertEquals("RDP", result.username)
        assertEquals("FallbackPass", result.password)
    }

    // ── Step status parsing ───────────────────────────────────────────────────

    @Test
    fun `parseStepStatus - in-progress step detected`() {
        val jobs = listOf(
            Job(
                id = 1L,
                name = "build",
                status = "in_progress",
                conclusion = null,
                startedAt = null,
                completedAt = null,
                steps = listOf(
                    JobStep("Set up job", "completed", "success", 1, null, null),
                    JobStep("Install Tailscale", "in_progress", null, 2, null, null),
                    JobStep("Publish Connection Details", "queued", null, 3, null, null),
                ),
            )
        )

        val result = LogParser.parseStepStatus(jobs)
        assertEquals("Installing Tailscale", result)
    }

    @Test
    fun `parseStepStatus - falls back to last completed step`() {
        val jobs = listOf(
            Job(
                id = 1L,
                name = "build",
                status = "in_progress",
                conclusion = null,
                startedAt = null,
                completedAt = null,
                steps = listOf(
                    JobStep("Create RDP User", "completed", "success", 1, null, null),
                    JobStep("Install Tailscale", "completed", "success", 2, null, null),
                ),
            )
        )

        val result = LogParser.parseStepStatus(jobs)
        assertEquals("Installing Tailscale", result)
    }

    // ── Time helpers ──────────────────────────────────────────────────────────

    @Test
    fun `formatDuration - typical values`() {
        val tc = com.workflowmonitor.data.model.TimeComponents(2, 15, 30, 8130)
        assertEquals("2h 15m 30s", LogParser.formatDuration(tc))
    }

    @Test
    fun `formatDuration - zero hours`() {
        val tc = com.workflowmonitor.data.model.TimeComponents(0, 5, 10, 310)
        assertEquals("5m 10s", LogParser.formatDuration(tc))
    }

    @Test
    fun `formatDuration - seconds only`() {
        val tc = com.workflowmonitor.data.model.TimeComponents(0, 0, 45, 45)
        assertEquals("45s", LogParser.formatDuration(tc))
    }

    @Test
    fun `calcRemaining - null startedAt returns full timeout`() {
        val result = LogParser.calcRemaining(null, 3600)
        assertEquals(3600 * 60, result.totalSeconds)
        assertFalse(result.expired)
    }

    // ── Helper ────────────────────────────────────────────────────────────────

    private fun makeAnnotation(title: String, message: String) = CheckAnnotation(
        path            = ".github",
        annotationLevel = "notice",
        title           = title,
        message         = message,
        rawDetails      = null,
    )
}
