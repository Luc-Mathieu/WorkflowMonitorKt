package com.workflowmonitor.data.api

import com.workflowmonitor.data.model.*
import com.workflowmonitor.data.store.Credentials
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Result of a conditional GET (ETag-aware).
 * [data] is null when the server returned 304 Not Modified.
 */
data class ConditionalResult<T>(
    val data: T?,
    val etag: String?,
    val notModified: Boolean,
)

class GitHubRepository {

    // ── Cached Retrofit instance (reused while PAT stays the same) ────────────
    private var cachedPat: String? = null
    private var cachedApi: GitHubApi? = null

    private fun getApi(pat: String): GitHubApi {
        if (pat == cachedPat && cachedApi != null) return cachedApi!!
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .addHeader("Authorization", "Bearer $pat")
                    .addHeader("Accept", "application/vnd.github+json")
                    .addHeader("X-GitHub-Api-Version", "2022-11-28")
                    .build()
                chain.proceed(req)
            }
            .followRedirects(true)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()

        val api = Retrofit.Builder()
            .baseUrl("https://api.github.com/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(GitHubApi::class.java)

        cachedPat = pat
        cachedApi = api
        return api
    }

    // ── Debug metadata — read by ViewModels for Developer Mode ─────────────────

    /** Rate-limit info from the most recent API response. */
    @Volatile var lastRateLimit: RateLimitInfo? = null
        private set

    /** HTTP status code of the most recent API call. */
    @Volatile var lastHttpCode: Int? = null
        private set

    /** URL path of the most recent API call. */
    @Volatile var lastEndpoint: String? = null
        private set

    private fun <T> extractMeta(response: Response<T>) {
        lastHttpCode = response.code()
        lastEndpoint = response.raw().request.url.encodedPath

        val headers = response.headers()
        val remaining = headers["X-RateLimit-Remaining"]?.toIntOrNull()
        val limit = headers["X-RateLimit-Limit"]?.toIntOrNull()
        val reset = headers["X-RateLimit-Reset"]?.toLongOrNull()
        if (remaining != null && limit != null && reset != null) {
            lastRateLimit = RateLimitInfo(remaining, limit, reset)
        }
    }

    // ── Public API methods ────────────────────────────────────────────────────

    suspend fun validatePat(pat: String): GitHubUser =
        getApi(pat).getUser()

    suspend fun listWorkflows(creds: Credentials): List<Workflow> =
        getApi(creds.pat).listWorkflows(creds.owner, creds.repo).workflows

    suspend fun getWorkflowRuns(creds: Credentials, workflowId: Long, perPage: Int = 10): List<WorkflowRun> =
        getApi(creds.pat).getWorkflowRuns(creds.owner, creds.repo, workflowId, perPage).workflowRuns

    /**
     * Fetch a single workflow run. Always returns the full object (non-conditional).
     */
    suspend fun getWorkflowRun(creds: Credentials, runId: Long): WorkflowRun {
        val response = getApi(creds.pat).getWorkflowRun(creds.owner, creds.repo, runId)
        extractMeta(response)
        return response.body() ?: throw RuntimeException("Failed to fetch run $runId (HTTP ${response.code()})")
    }

    /**
     * Conditional fetch: pass the previous ETag and get back a [ConditionalResult].
     * If the server returns 304, [ConditionalResult.data] will be null and
     * [ConditionalResult.notModified] will be true.
     */
    suspend fun getWorkflowRunConditional(
        creds: Credentials,
        runId: Long,
        etag: String?,
    ): ConditionalResult<WorkflowRun> {
        val response = getApi(creds.pat).getWorkflowRun(creds.owner, creds.repo, runId, etag)
        extractMeta(response)
        val newETag = response.headers()["ETag"]
        return if (response.code() == 304) {
            ConditionalResult(data = null, etag = etag, notModified = true)
        } else {
            ConditionalResult(
                data = response.body(),
                etag = newETag ?: etag,
                notModified = false,
            )
        }
    }

    suspend fun getRunJobs(creds: Credentials, runId: Long): List<Job> {
        val response = getApi(creds.pat).getRunJobs(creds.owner, creds.repo, runId)
        extractMeta(response)
        return response.body()?.jobs ?: emptyList()
    }

    suspend fun getJobLogs(creds: Credentials, jobId: Long): String =
        getApi(creds.pat).getJobLogs(creds.owner, creds.repo, jobId).string()

    /** Fetch annotations for all check runs on a given commit SHA. */
    suspend fun getAnnotationsForCommit(creds: Credentials, commitSha: String): List<CheckAnnotation> {
        val api = getApi(creds.pat)
        val response = api.getCheckRuns(creds.owner, creds.repo, commitSha)
        extractMeta(response)
        val checkRuns = response.body()?.checkRuns ?: emptyList()
        return checkRuns.flatMap { cr ->
            try { api.getCheckRunAnnotations(creds.owner, creds.repo, cr.id) }
            catch (_: Exception) { emptyList() }
        }
    }

    /** Step 1: list check runs for a commit SHA. */
    suspend fun getCheckRunsForCommit(creds: Credentials, commitSha: String): List<CheckRun> {
        val response = getApi(creds.pat).getCheckRuns(creds.owner, creds.repo, commitSha)
        extractMeta(response)
        return response.body()?.checkRuns ?: emptyList()
    }

    /** Step 2: fetch annotations for a specific check run ID. */
    suspend fun getAnnotationsForCheckRun(creds: Credentials, checkRunId: Long): List<CheckAnnotation> =
        getApi(creds.pat).getCheckRunAnnotations(creds.owner, creds.repo, checkRunId)

    suspend fun triggerWorkflow(creds: Credentials, workflowId: Long, ref: String = "main") {
        getApi(creds.pat).triggerWorkflow(creds.owner, creds.repo, workflowId, DispatchRequest(ref))
    }

    suspend fun cancelRun(creds: Credentials, runId: Long) {
        getApi(creds.pat).cancelRun(creds.owner, creds.repo, runId)
    }
}
