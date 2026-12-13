package com.example.aicodescreening.backend

import kotlinx.serialization.Serializable

@Serializable
internal data class BackendSession(val sessionToken: String, val expiresAt: String)

@Serializable
internal data class CreateBackendAnalysis(
    val repositoryUrl: String,
    val roleText: String,
    val roleProfile: String,
    val level: String,
    val options: BackendAnalysisOptions,
    val accessMode: String = "PUBLIC",
    val aiConsent: BackendAiConsent = BackendAiConsent()
)

@Serializable
internal data class BackendAnalysisOptions(
    val analyzeReadme: Boolean,
    val analyzeStructure: Boolean,
    val analyzeTechnologies: Boolean,
    val analyzeKeyPlaces: Boolean,
    val analyzeAiSignals: Boolean = false
)

@Serializable
internal data class BackendAiConsent(val granted: Boolean = false, val noticeVersion: String = "1")

@Serializable
internal data class BackendGigaChatStatus(val status: String)

@Serializable
internal data class BackendAnalysisCreated(val analysisId: String, val createdAt: String)

@Serializable
internal enum class BackendAnalysisState { QUEUED, RUNNING, COMPLETED, PARTIAL, FAILED, CANCELLED }

@Serializable
internal data class BackendAnalysisStatus(
    val status: BackendAnalysisState,
    val stage: String?,
    val progressPercent: Int,
    val warnings: List<String>,
    val failureCode: String? = null
)

@Serializable
internal data class BackendAnalysisTree(
    val commitSha: String,
    val entries: List<BackendTreeEntry>,
    val nextCursor: String?,
    val truncated: Boolean
)

@Serializable
internal data class BackendTreeEntry(val path: String, val kind: String, val sizeBytes: Long?)

@Serializable
internal data class BackendAnalysisReport(
    val commitSha: String,
    val branch: String,
    val rubricVersion: String,
    val summary: String,
    val fileCount: Int,
    val inspectedFileCount: Int,
    val technologies: List<BackendTechnology>,
    val keyPlaces: List<BackendKeyPlace>,
    val questions: List<BackendQuestion>,
    val aiSignals: List<BackendSignal>,
    val components: Map<String, String>,
    val warnings: List<String>
)

@Serializable
internal data class BackendEvidence(
    val path: String,
    val fromLine: Int,
    val toLine: Int,
    val lines: List<String>
)

@Serializable
internal data class BackendTechnology(val name: String)

@Serializable
internal data class BackendKeyPlace(
    val id: String,
    val title: String,
    val topic: String,
    val ruleId: String,
    val relevanceScore: Int,
    val complexity: String,
    val evidence: BackendEvidence,
    val targetEvidence: BackendEvidence? = null
)

@Serializable
internal data class BackendQuestion(
    val id: String,
    val text: String,
    val topic: String,
    val keyPlaceId: String,
    val evidence: BackendEvidence
)

@Serializable
internal data class BackendSignal(val observation: String, val alternativeExplanation: String)

@Serializable
internal data class BackendError(
    val code: String,
    val message: String,
    val fieldErrors: List<BackendFieldError> = emptyList()
)

@Serializable
internal data class BackendFieldError(val message: String)
