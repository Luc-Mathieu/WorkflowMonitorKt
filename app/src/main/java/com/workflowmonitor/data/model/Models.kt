package com.workflowmonitor.data.model

import com.google.gson.annotations.SerializedName

data class Workflow(
    val id: Long,
    val name: String,
    val path: String,
    val state: String,
)

data class WorkflowsResponse(
    @SerializedName("total_count") val totalCount: Int,
    val workflows: List<Workflow>,
)

data class WorkflowRun(
    val id: Long,
    val name: String?,
    @SerializedName("run_number") val runNumber: Int,
    val status: String,
    val conclusion: String?,
    val event: String,
    @SerializedName("head_branch") val headBranch: String,
    @SerializedName("head_sha") val headSha: String,
    @SerializedName("run_started_at") val runStartedAt: String?,
    @SerializedName("created_at") val createdAt: String,
    @SerializedName("updated_at") val updatedAt: String,
    @SerializedName("workflow_id") val workflowId: Long,
)

data class WorkflowRunsResponse(
    @SerializedName("total_count") val totalCount: Int,
    @SerializedName("workflow_runs") val workflowRuns: List<WorkflowRun>,
)

data class Job(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String?,
    @SerializedName("started_at") val startedAt: String?,
    @SerializedName("completed_at") val completedAt: String?,
    val steps: List<JobStep> = emptyList(),
)

/** Individual step within a job, used for live step-status display. */
data class JobStep(
    val name: String,
    val status: String,
    val conclusion: String?,
    val number: Int,
    @SerializedName("started_at") val startedAt: String?,
    @SerializedName("completed_at") val completedAt: String?,
)

data class JobsResponse(
    @SerializedName("total_count") val totalCount: Int,
    val jobs: List<Job>,
)

data class GitHubUser(
    val login: String,
    val name: String?,
    @SerializedName("avatar_url") val avatarUrl: String,
)

data class DispatchRequest(val ref: String)

data class RdpCredentials(
    val address: String?,
    val username: String?,
    val password: String?,
    val lastHeartbeat: String?,
    val heartbeatCount: Int,
    val hasCredentials: Boolean,
    /** STATUS field from annotations: "READY" | "RUNNING" | null */
    val status: String? = null,
)

data class TimeComponents(
    val hours: Long,
    val minutes: Long,
    val seconds: Long,
    val totalSeconds: Long,
    val expired: Boolean = false,
)

/** GitHub API rate-limit info extracted from response headers. */
data class RateLimitInfo(
    val remaining: Int,
    val limit: Int,
    val resetEpochSeconds: Long,
)

/** Aggregated debug data for the expanded Developer Mode panel. */
data class DevModeData(
    val runId: Long? = null,
    val jobId: Long? = null,
    val checkSuiteId: Long? = null,
    val checkRunId: Long? = null,
    val workflowId: Long? = null,
    val currentStep: String? = null,
    val currentApiEndpoint: String? = null,
    val rateLimit: RateLimitInfo? = null,
    val lastHttpCode: Int? = null,
    val lastPollMs: Long = 0L,
    val credentialSource: String? = null,
    val annotationCount: Int = 0,
    val lastETag: String? = null,
)

// Checks API models
data class CheckRunsResponse(
    @SerializedName("total_count") val totalCount: Int,
    @SerializedName("check_runs") val checkRuns: List<CheckRun>,
)

data class CheckRun(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String?,
    @SerializedName("started_at") val startedAt: String?,
    @SerializedName("completed_at") val completedAt: String?,
)

data class CheckAnnotation(
    val path: String,
    @SerializedName("annotation_level") val annotationLevel: String,
    val title: String?,
    val message: String,
    @SerializedName("raw_details") val rawDetails: String?,
)
