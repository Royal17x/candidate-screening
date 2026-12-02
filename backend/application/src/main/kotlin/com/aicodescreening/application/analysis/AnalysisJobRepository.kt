package com.aicodescreening.application.analysis

import java.util.UUID

data class ClaimedAnalysisJob(
    val analysisId: UUID,
    val leaseToken: UUID
)

interface AnalysisJobRepository {
    suspend fun claimNext(): ClaimedAnalysisJob?
}