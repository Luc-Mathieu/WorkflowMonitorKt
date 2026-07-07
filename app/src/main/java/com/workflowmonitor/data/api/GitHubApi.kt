package com.workflowmonitor.data.api

import com.workflowmonitor.data.model.*
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*

interface GitHubApi {

    @GET("user")
    suspend fun getUser(): GitHubUser

    @GET("repos/{owner}/{repo}/actions/workflows")
    suspend fun listWorkflows(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
    ): WorkflowsResponse

    @GET("repos/{owner}/{repo}/actions/workflows/{workflowId}/runs")
    suspend fun getWorkflowRuns(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("workflowId") workflowId: Long,
        @Query("per_page") perPage: Int = 10,
    ): WorkflowRunsResponse

    /** Returns full Response so callers can read ETag + rate-limit headers. */
    @GET("repos/{owner}/{repo}/actions/runs/{runId}")
    suspend fun getWorkflowRun(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("runId") runId: Long,
        @Header("If-None-Match") etag: String? = null,
    ): Response<WorkflowRun>

    /** Returns full Response for header access. */
    @GET("repos/{owner}/{repo}/actions/runs/{runId}/jobs")
    suspend fun getRunJobs(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("runId") runId: Long,
    ): Response<JobsResponse>

    @GET("repos/{owner}/{repo}/actions/jobs/{jobId}/logs")
    suspend fun getJobLogs(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("jobId") jobId: Long,
    ): ResponseBody

    /** Returns full Response for header access. */
    @GET("repos/{owner}/{repo}/commits/{ref}/check-runs")
    suspend fun getCheckRuns(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("ref") ref: String,
        @Query("per_page") perPage: Int = 100,
    ): Response<CheckRunsResponse>

    @GET("repos/{owner}/{repo}/check-runs/{checkRunId}/annotations")
    suspend fun getCheckRunAnnotations(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("checkRunId") checkRunId: Long,
        @Query("per_page") perPage: Int = 100,
    ): List<CheckAnnotation>

    @POST("repos/{owner}/{repo}/actions/workflows/{workflowId}/dispatches")
    suspend fun triggerWorkflow(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("workflowId") workflowId: Long,
        @Body body: DispatchRequest,
    ): Response<Unit>

    @POST("repos/{owner}/{repo}/actions/runs/{runId}/rerun")
    suspend fun rerunWorkflow(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("runId") runId: Long,
    ): Response<Unit>

    @POST("repos/{owner}/{repo}/actions/runs/{runId}/cancel")
    suspend fun cancelRun(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("runId") runId: Long,
    ): Response<Unit>
}
