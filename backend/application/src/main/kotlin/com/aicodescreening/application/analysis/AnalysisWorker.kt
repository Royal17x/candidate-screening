package com.aicodescreening.application.analysis

import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AnalysisWorker(
    private val jobs: AnalysisJobRepository,
    private val source: RepositorySnapshotSource
) {
    suspend fun processNext(): Boolean {
        val job = jobs.claimNext() ?: return false

        coroutineScope {
            val processing = launch {
                try {
                    val revision = job.revision ?: source.resolveRevision(job.repositoryUrl)
                    if (job.revision == null && !jobs.saveRevision(job, revision)) {
                        return@launch
                    }

                    val tree = source.fetchTree(job.repositoryUrl, revision.treeSha)
                    jobs.publishTree(job, tree)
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
}