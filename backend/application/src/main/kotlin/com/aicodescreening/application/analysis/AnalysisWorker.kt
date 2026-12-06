package com.aicodescreening.application.analysis

import java.util.UUID
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class AnalysisWorker(
    private val jobs: AnalysisJobRepository,
    private val sources: RepositorySourceProvider,
    private val reports: RepositoryReportBuilder
) {
    suspend fun processNext(): Boolean {
        val job = jobs.claimNext() ?: return false

        coroutineScope {
            val processing = launch {
                try {
                    val finished = withTimeoutOrNull(300_000) {
                        process(job)
                        true
                    }
                    if (finished == null) jobs.fail(job, "ANALYSIS_TIMEOUT")
                } catch (error: RepositoryFetchException) {
                    jobs.fail(job, error.code)
                }
            }

            val heartbeat = launch {
                while (isActive) {
                    delay(15_000)
                    if (!jobs.renew(job)) {
                        processing.cancel()
                        break
                    }
                }
            }

            try {
                processing.join()
            } finally {
                heartbeat.cancelAndJoin()
            }
        }

        return true
    }

    private suspend fun process(job: ClaimedAnalysisJob) {
        val source = sources.resolve(job.ownerSessionId, job.githubConnectionId)
        val revision = job.revision ?: source.resolveRevision(job.repositoryUrl)
        if (job.revision == null && !jobs.saveRevision(job, revision)) return
        val fetched = source.fetchTree(job.repositoryUrl, revision.treeSha)
        val tree = fetched.copy(entries = fetched.entries.map { entry ->
            entry.copy(fileId = UUID.nameUUIDFromBytes("${job.analysisId}:${entry.path}".encodeToByteArray()))
        })
        if (!jobs.markReportStarted(job)) return
        val report = reports.build(job, revision, tree, source)
        jobs.publishTree(job, tree, report)
    }
}
