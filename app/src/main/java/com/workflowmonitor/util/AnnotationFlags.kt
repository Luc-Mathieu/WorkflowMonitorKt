package com.workflowmonitor.util

/**
 * Feature flags for the GitHub Checks API annotations strategy.
 *
 * Flip [USE_GITHUB_ANNOTATIONS] to false for an emergency rollback to the
 * legacy log-parsing approach. Delete this file once the annotation strategy
 * is confirmed working end-to-end.
 */
object AnnotationFlags {
    /**
     * When true, credential retrieval uses the GitHub Checks API annotations
     * endpoint as the primary source (works while the "Publish Connection Details"
     * step has completed within an in_progress job).
     *
     * When false, falls back to the legacy job-log parser (only works after
     * the entire job completes and logs are flushed by GitHub).
     */
    const val USE_GITHUB_ANNOTATIONS = true
}
