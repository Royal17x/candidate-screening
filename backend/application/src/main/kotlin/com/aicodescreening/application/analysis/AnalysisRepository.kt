package com.aicodescreening.application.analysis

import java.time.Instant
import java.util.UUID

data class Analysis(
    val id: UUID,
    val status: String,
    val createdAt: Instant,
    val stage: String? = null,
    val progressPercent: Int = 0,
    val failureCode: String? = null
)

data class NewAnalysis(
    val ownerSessionId: UUID,
    val idempotencyKey: UUID,
    val repositoryUrl: String,
    val accessMode: String,
    val settingsJson: String
)

sealed interface CreateAnalysisResult {
    data class Accepted(val analysis: Analysis) : CreateAnalysisResult
    data object IdempotencyConflict : CreateAnalysisResult
    data object ActiveAnalysisExists : CreateAnalysisResult
    data class RateLimited(
        val code: String,
        val retryAfterSeconds: Long
    ) : CreateAnalysisResult
}

data class RepositoryTreePage(
    val commitSha: String,
    val entries: List<RepositoryTreeEntry>,
    val nextCursor: String?,
    val truncated: Boolean
)

interface AnalysisRepository {
    suspend fun create(request: NewAnalysis): CreateAnalysisResult
    suspend fun findByOwnerAndId(ownerSessionId: UUID, id: UUID): Analysis?
    suspend fun findTree(
        ownerSessionId: UUID,
        id: UUID,
        cursor: String?,
        limit: Int
    ): RepositoryTreePage?
}