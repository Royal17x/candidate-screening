package com.example.aicodescreening.backend

import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.AnalysisSettings
import com.example.aicodescreening.model.AnalysisStatus
import com.example.aicodescreening.repositoryanalysis.RoleProfile
import com.example.aicodescreening.repositoryanalysis.github.GitHubRestClient
import com.example.aicodescreening.repositoryanalysis.github.isRootReadme
import com.example.aicodescreening.repositoryanalysis.runningAnalysis
import java.time.Instant
import java.util.UUID
import kotlin.time.TimeSource
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Ведёт анализ в сессии аккаунта или гостя и возвращает данные для экранов Android. */
internal class ServerAnalysisEngine(
    private val api: BackendApi,
    private val github: GitHubRestClient,
    private val accountSession: () -> BackendSession? = { null }
) {
    private val analysisLock = Mutex()
    private var currentSession: BackendSession? = null

    suspend fun checkGigaChat(): BackendGigaChatStatus = analysisLock.withLock {
        withSessionRetry(api::checkGigaChat)
    }

    suspend fun analyze(
        owner: String,
        name: String,
        settings: AnalysisSettings,
        onUpdate: (Analysis) -> Unit
    ): Analysis = analysisLock.withLock {
        val initial = runningAnalysis(owner, name, settings)
        val request = initial.toBackendRequest(settings)
        val key = UUID.randomUUID()

        // Если пользователь нажал «Отменить» во время POST, сначала получаем ID задачи.
        val (session, created) = withContext(NonCancellable) {
            startAnalysis(request, key)
        }
        val analysisId = UUID.fromString(created.analysisId)
        val snapshot = initial.copy(id = analysisId.toString(), createdAt = created.createdAt)
        var terminalStatusReceived = false
        try {
            currentCoroutineContext().ensureActive()
            val status = pollStatus(session, analysisId, snapshot, onUpdate)
            terminalStatusReceived = true
            when (status.status) {
                BackendAnalysisState.CANCELLED -> snapshot.copy(status = AnalysisStatus.CANCELLED)
                BackendAnalysisState.COMPLETED, BackendAnalysisState.PARTIAL -> {
                    val report = loadReport(session, analysisId, status.status)
                    val tree = loadTree(session, analysisId)
                    val readmePath = tree.entries.firstOrNull { it.kind == "blob" && isRootReadme(it.path) }?.path
                    val excerpt = readmePath?.let { github.readRepositoryReadme(owner, name, tree.commitSha, it) }
                    snapshot.withBackendResult(status, report, tree, excerpt)
                }
                else -> throw BackendFailure(status.failureMessage())
            }
        } finally {
            if (!terminalStatusReceived) {
                withContext(NonCancellable) {
                    // При обрыве связи сохраняем исходную ошибку запроса.
                    try {
                        api.cancel(session, analysisId)
                    } catch (_: BackendFailure) {
                        Unit
                    }
                }
            }
        }
    }

    private suspend fun startAnalysis(
        request: CreateBackendAnalysis,
        key: UUID
    ): Pair<BackendSession, BackendAnalysisCreated> = withSessionRetry { session ->
        session to submitAnalysis(session, key, request)
    }

    private suspend fun <T> withSessionRetry(action: suspend (BackendSession) -> T): T {
        accountSession()?.let { return action(it) }
        val session = currentSession
            ?.takeIf { Instant.parse(it.expiresAt).isAfter(Instant.now()) }
            ?: createSession()
        try {
            return action(session)
        } catch (error: BackendFailure) {
            if (error.httpStatus != 401) throw error
            return action(createSession())
        }
    }

    private suspend fun submitAnalysis(
        session: BackendSession,
        key: UUID,
        request: CreateBackendAnalysis
    ): BackendAnalysisCreated {
        try {
            return api.startAnalysis(session, key, request)
        } catch (error: BackendFailure) {
            if (error.httpStatus != null || error.errorCode != "NETWORK_ERROR") throw error
            // Повтор отправляется с исходным ключом идемпотентности.
            return api.startAnalysis(session, key, request)
        }
    }

    private suspend fun createSession(): BackendSession = api.createSession().also { currentSession = it }

    private suspend fun pollStatus(
        session: BackendSession,
        analysisId: UUID,
        snapshot: Analysis,
        onUpdate: (Analysis) -> Unit
    ): BackendAnalysisStatus {
        val startedAt = TimeSource.Monotonic.markNow()
        while (startedAt.elapsedNow().inWholeSeconds < 360) {
            val status = api.status(session, analysisId)
            if (status.status != BackendAnalysisState.QUEUED && status.status != BackendAnalysisState.RUNNING) {
                return status
            }
            val elapsedSeconds = startedAt.elapsedNow().inWholeSeconds
            onUpdate(snapshot.withBackendProgress(status, elapsedSeconds))
            delay(1_000)
        }
        throw BackendFailure("Сервер не завершил анализ за отведённое время. Попробуйте ещё раз.")
    }

    private suspend fun loadReport(
        session: BackendSession,
        id: UUID,
        state: BackendAnalysisState
    ): BackendAnalysisReport? {
        try {
            return api.report(session, id)
        } catch (error: BackendFailure) {
            if (state == BackendAnalysisState.PARTIAL && error.errorCode == "REPORT_NOT_AVAILABLE") return null
            throw error
        }
    }

    private suspend fun loadTree(session: BackendSession, id: UUID): BackendAnalysisTree {
        val firstPage = api.tree(session, id, cursor = null)
        val entries = firstPage.entries.toMutableList()
        val seenCursors = mutableSetOf<String>()
        var page = firstPage
        var truncated = firstPage.truncated
        while (page.nextCursor != null) {
            val cursor = checkNotNull(page.nextCursor)
            if (!seenCursors.add(cursor)) {
                throw BackendFailure("Сервер повторил страницу дерева репозитория.")
            }
            page = api.tree(session, id, cursor)
            if (page.commitSha != firstPage.commitSha) {
                throw BackendFailure("Сервер вернул страницы дерева из разных коммитов.")
            }
            entries += page.entries
            truncated = truncated || page.truncated
        }
        return firstPage.copy(entries = entries, nextCursor = null, truncated = truncated)
    }
}

private fun Analysis.toBackendRequest(settings: AnalysisSettings): CreateBackendAnalysis {
    val options = BackendAnalysisOptions(
        // README скачивается отдельно, без участия в серверном анализе исходников.
        analyzeReadme = false,
        analyzeStructure = settings.factors.structure,
        analyzeTechnologies = settings.factors.technologies,
        analyzeKeyPlaces = settings.factors.roleHotspots
    )
    return CreateBackendAnalysis(
        repositoryUrl = repository.url,
        roleText = settings.role,
        roleProfile = RoleProfile.from(settings.role).key.uppercase(),
        level = settings.level.name,
        options = options,
        aiConsent = if (settings.useGigaChat) BackendAiConsent(granted = true, noticeVersion = "2")
        else BackendAiConsent()
    )
}

private fun BackendAnalysisStatus.failureMessage(): String = warnings.firstOrNull() ?: when (failureCode) {
    "ANALYSIS_TIMEOUT" -> "Сервер не успел завершить анализ."
    "GITHUB_ACCESS_LIMITED" -> "GitHub ограничил число запросов. Попробуйте позже."
    "GITHUB_UNAVAILABLE", "GITHUB_TIMEOUT" -> "GitHub временно недоступен. Попробуйте позже."
    else -> "Сервер не смог завершить анализ. Проверьте ссылку и доступ к репозиторию."
}
