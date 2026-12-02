package com.aicodescreening.infrastructure.analysis

import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.java.javaUUID
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone
import org.jetbrains.exposed.v1.json.jsonb

internal object AnalysesTable : Table("analyses") {
    val id = javaUUID("id")
    val ownerSessionId = javaUUID("owner_session_id")
    val repositoryUrl = text("repository_url")
    val accessMode = text("access_mode")
    val settingsSnapshot = jsonb<String>("settings_snapshot", { it }, { it })
    val status = text("status")
    val createdAt = timestampWithTimeZone("created_at")
}

internal object AnalysisJobsTable : Table("analysis_jobs") {
    val analysisId = javaUUID("analysis_id")
    val status = text("status")
    val nextAttemptAt = timestampWithTimeZone("next_attempt_at")
    val attempts = integer("attempts").default(0)
    val leaseUntil = timestampWithTimeZone("lease_until").nullable()
    val leaseToken = javaUUID("lease_token").nullable()
    val cancelRequestedAt = timestampWithTimeZone("cancel_requested_at").nullable()
}

internal object IdempotencyRecordsTable : Table("idempotency_records") {
    val ownerSessionId = javaUUID("owner_session_id")
    val key = javaUUID("idempotency_key")
    val analysisId = javaUUID("analysis_id")
    val requestHash = binary("request_hash")
}