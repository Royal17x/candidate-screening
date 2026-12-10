package com.example.aicodescreening.presentation

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.aicodescreening.BuildConfig
import com.example.aicodescreening.backend.BackendApi
import com.example.aicodescreening.backend.BackendFailure
import com.example.aicodescreening.backend.ServerAnalysisEngine
import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.AnalysisSettings
import com.example.aicodescreening.model.AnalysisStatus
import com.example.aicodescreening.model.QuestionNote
import com.example.aicodescreening.model.Roles
import com.example.aicodescreening.model.ThemeMode
import com.example.aicodescreening.pdf.PdfReportWriter
import com.example.aicodescreening.presentation.navigation.Screen
import com.example.aicodescreening.presentation.navigation.Tab
import com.example.aicodescreening.presentation.screens.PlacesFilter
import com.example.aicodescreening.repositoryanalysis.AnalysisEngine
import com.example.aicodescreening.repositoryanalysis.AnalysisFailure
import com.example.aicodescreening.repositoryanalysis.AnthropicAnalysisClient
import com.example.aicodescreening.repositoryanalysis.HeuristicOnlyClient
import com.example.aicodescreening.repositoryanalysis.RepositoryAnalyzer
import com.example.aicodescreening.repositoryanalysis.RepositoryUrlValidator
import com.example.aicodescreening.repositoryanalysis.github.GitHubRestClient
import com.example.aicodescreening.repositoryanalysis.runningAnalysis
import com.example.aicodescreening.storage.AppPreferences
import com.example.aicodescreening.storage.AccountSessionStore
import com.example.aicodescreening.storage.HistoryItem
import com.example.aicodescreening.storage.HistoryRecord
import com.example.aicodescreening.storage.HistoryStore
import java.io.File
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Ошибка запуска, которую показываем под полем ссылки на экране «Новый анализ». */
data class StartProblem(val message: String, val example: String? = null)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = AppPreferences(application)

    private val api = BuildConfig.BACKEND_URL.takeIf { it.isNotBlank() }?.let(::BackendApi)
    internal val account = api?.let { AccountState(it, AccountSessionStore(application), viewModelScope, ::accountChanged) }
    private val server = api?.let { ServerAnalysisEngine(it) { account?.session } }
    private val engine = createRepositoryAnalyzer(server)
    private var analysisJob: Job? = null
    private val historyStore = HistoryStore(File(application.filesDir, "history"))
    private val saveLock = Mutex()
    private var analysisLaunchSettings: AnalysisSettings? = null

    private var backStack by mutableStateOf(
        if (prefs.onboardingDone) listOf<Screen>(Screen.NewAnalysis) else listOf(Screen.Onboarding)
    )

    var settings by mutableStateOf(prefs.settings)
        private set
    var themeMode by mutableStateOf(prefs.themeMode)
        private set
    var repositoryUrl by mutableStateOf(prefs.lastRepositoryUrl)
        private set
    var startProblem by mutableStateOf<StartProblem?>(null)
        private set
    var analysis by mutableStateOf<Analysis?>(null)
        private set
    var analysisStartedAt by mutableStateOf<TimeMark?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    val hasServer: Boolean get() = server != null
    var isCheckingGigaChat by mutableStateOf(false)
        private set
    var gigaChatStatus by mutableStateOf("Подключение ещё не проверено.")
        private set

    /** Заметки интервьюера к вопросам текущего отчёта (id вопроса → заметка). */
    var notes by mutableStateOf<Map<String, QuestionNote>>(emptyMap())
        private set
    var history by mutableStateOf<List<HistoryItem>>(emptyList())
        private set

    /** Как открыть «Ключевые места»: с фильтром и/или сразу с поиском. */
    var placesFilter by mutableStateOf(PlacesFilter.ALL)
        private set
    var placesSearch by mutableStateOf(false)
        private set

    val currentScreen: Screen get() = backStack.last()
    val canGoBack: Boolean get() = backStack.size > 1

    init {
        account?.restore()
    }

    private fun accountChanged() {
        cancelAnalysisJob()
        analysis = null
        analysisLaunchSettings = null
        settings = settings.copy(useGigaChat = false)
        history = emptyList()
        notes = emptyMap()
        val screen = currentScreen.takeIf { it == Screen.Account || it == Screen.Onboarding }
        backStack = listOf(Screen.NewAnalysis) + listOfNotNull(screen)
    }

    fun openAccount() {
        account?.restore()
        navigate(Screen.Account)
    }

    // ---------- Навигация ----------

    fun navigate(screen: Screen) {
        backStack = backStack + screen
    }

    fun back(): Boolean {
        if (backStack.size <= 1) return false
        if (backStack.last() == Screen.Progress) {
            cancelAndReturn()
            return true
        }
        backStack = backStack.dropLast(1)
        return true
    }

    /** Переключение вкладок: всё выше экрана «Результат» заменяется выбранной вкладкой. */
    fun selectTab(tab: Tab) {
        val base = backStack.takeWhile { it != Screen.Result } + Screen.Result
        backStack = when (tab) {
            Tab.Analysis -> base
            Tab.Places -> base + Screen.Places
            Tab.Questions -> base + Screen.Questions
            Tab.Settings -> base + Screen.Settings
        }
    }

    fun openPlaces(filter: PlacesFilter = PlacesFilter.ALL, search: Boolean = false) {
        placesFilter = filter
        placesSearch = search
        selectTab(Tab.Places)
    }

    fun selectBottomTab(tab: Tab) {
        if (tab == Tab.Places) openPlaces() else selectTab(tab)
    }

    fun showMessage(text: String) {
        message = text
    }

    fun consumeMessage() {
        message = null
    }

    fun finishOnboarding() {
        prefs.onboardingDone = true
        backStack = listOf(Screen.Onboarding, Screen.NewAnalysis)
    }

    // ---------- Форма «Новый анализ» и настройки ----------

    fun updateRepositoryUrl(value: String) {
        repositoryUrl = value
        startProblem = null
    }

    fun updateSettings(value: AnalysisSettings) {
        settings = value
    }

    fun updateThemeMode(value: ThemeMode) {
        themeMode = value
        prefs.themeMode = value
    }

    fun saveSettings() {
        prefs.settings = settings
        message = "Настройки сохранены — применятся к следующему анализу"
    }

    fun setGigaChatEnabled(enabled: Boolean) {
        settings = settings.copy(useGigaChat = enabled)
        prefs.useGigaChat = enabled
    }

    fun checkGigaChat() {
        val server = server ?: return
        if (isCheckingGigaChat) return
        isCheckingGigaChat = true
        viewModelScope.launch {
            try {
                gigaChatStatus = when (server.checkGigaChat().status) {
                    "READY" -> "Подключено. Модель доступна."
                    "NOT_CONFIGURED" -> "Ключ GigaChat ещё не задан на сервере."
                    "AI_AUTH_FAILED" -> "Сервер GigaChat отклонил ключ или тип доступа."
                    "AI_TLS_ERROR" -> "Серверу нужно настроить доверие к сертификатам GigaChat."
                    "AI_MODEL_UNAVAILABLE" -> "Модель недоступна для этого ключа."
                    "AI_RATE_LIMITED" -> "GigaChat ограничил запросы. Попробуйте позже."
                    "AI_BUDGET_EXCEEDED" -> "Квота GigaChat исчерпана."
                    "AI_TIMEOUT" -> "GigaChat не ответил вовремя."
                    else -> "Не удалось подключиться к GigaChat."
                }
            } catch (error: BackendFailure) {
                gigaChatStatus = error.message ?: "Не удалось связаться с сервером анализа."
            } finally {
                isCheckingGigaChat = false
            }
        }
    }

    /** «Запустить анализ»: проверяем ссылку и сразу открываем экран загрузки. */
    fun startAnalysis() {
        RepositoryUrlValidator.validate(repositoryUrl)?.let {
            startProblem = StartProblem(it, example = RepositoryUrlValidator.EXAMPLE)
            return
        }
        val (owner, name) = RepositoryUrlValidator.parse(repositoryUrl) ?: run {
            startProblem = StartProblem("Неверная ссылка", example = RepositoryUrlValidator.EXAMPLE)
            return
        }
        startProblem = null
        prefs.lastRepositoryUrl = repositoryUrl.trim()
        prefs.settings = settings

        val requestedSettings = settings
        cancelAnalysisJob()
        val startedAt = TimeSource.Monotonic.markNow()
        analysisStartedAt = startedAt
        analysis = runningAnalysis(owner, name, requestedSettings)
        analysisLaunchSettings = requestedSettings
        notes = emptyMap()
        backStack = beforeAnalysisScreens() + Screen.Progress
        analysisJob = viewModelScope.launch {
            runAnalysis(owner, name, requestedSettings, startedAt)
        }
    }

    private suspend fun runAnalysis(
        owner: String, name: String, requestedSettings: AnalysisSettings, startedAt: TimeMark
    ) {
        try {
            val analysisContext = currentCoroutineContext()
            val finished = engine.analyze(owner, name, requestedSettings) { update ->
                analysisContext.ensureActive()
                viewModelScope.launch {
                    if (analysisStartedAt == startedAt && analysisContext.isActive) analysis = update
                }
            }
            analysis = finished.copy(elapsedSeconds = startedAt.elapsedNow().inWholeSeconds)
            when (finished.status) {
                AnalysisStatus.COMPLETED -> {
                    persist()
                    backStack = beforeAnalysisScreens() + Screen.Result
                }
                AnalysisStatus.CANCELLED -> returnToForm(StartProblem("Сервер отменил анализ."))
                else -> Unit
            }
        } catch (e: AnalysisFailure) {
            currentCoroutineContext().ensureActive()
            returnToForm(StartProblem(e.message ?: "Анализ не удался"))
        } catch (e: BackendFailure) {
            currentCoroutineContext().ensureActive()
            returnToForm(StartProblem(e.message ?: "Ошибка сервера анализа"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            returnToForm(StartProblem("Не удалось завершить анализ: ${e.message ?: e::class.simpleName}"))
        }
    }

    // ---------- Заметки, история и экспорт ----------

    fun updateNote(questionId: String, note: QuestionNote) {
        notes = notes + (questionId to note)
        persist()
    }

    fun openHistory() {
        navigate(Screen.History)
        refreshHistory()
    }

    fun openFromHistory(item: HistoryItem) {
        viewModelScope.launch {
            val record = loadHistoryRecord(item.id)
            if (record?.analysis?.result == null) {
                message = "Не удалось открыть отчёт"
                refreshHistory()
                return@launch
            }
            cancelAnalysisJob()
            analysis = record.analysis
            analysisLaunchSettings = record.launchSettings
            notes = record.notes
            backStack = backStack.takeWhile { it != Screen.History && it != Screen.Result } + Screen.Result
        }
    }

    fun repeatFromHistory(item: HistoryItem) {
        viewModelScope.launch {
            val record = loadHistoryRecord(item.id)
            if (currentScreen != Screen.History) return@launch
            if (record == null) {
                message = "Не удалось загрузить настройки анализа."
                refreshHistory()
                return@launch
            }
            val saved = record.launchSettings
            val role = Roles.fromSavedTitle(saved?.role ?: record.analysis.role)
            settings = saved?.copy(role = role) ?: AnalysisSettings(role = role, level = record.analysis.level)
            repositoryUrl = record.analysis.repository.url
            startProblem = null
            val previous = backStack.dropLast(1)
            backStack = if (previous.lastOrNull() == Screen.NewAnalysis) previous else previous + Screen.NewAnalysis
            message = when {
                saved == null -> "В старом отчёте сохранены только ссылка, роль и уровень. Проверьте остальные настройки."
                saved.requestsKotlinServer && saved.useGigaChat -> "Настройки восстановлены. Для этого анализа включён GigaChat."
                else -> "Настройки предыдущего анализа восстановлены."
            }
        }
    }

    fun deleteHistory(item: HistoryItem) {
        viewModelScope.launch {
            val session = account?.session
            try {
                saveLock.withLock {
                    if (session == null) withContext(Dispatchers.IO) { historyStore.delete(item.id) }
                    else checkNotNull(api).deleteHistory(session, item.id)
                }
                message = "Отчёт удалён"
            } catch (error: BackendFailure) {
                message = error.message
            }
            refreshHistory()
        }
    }

    private suspend fun loadHistoryRecord(id: String): HistoryRecord? {
        val session = account?.session
        return try {
            if (session == null) withContext(Dispatchers.IO) { historyStore.load(id) }
            else checkNotNull(api).historyRecord(session, id)
        } catch (_: BackendFailure) {
            null
        }
    }

    /** Сохраняет отчёт в PDF по адресу, который выбрал пользователь (Storage Access Framework). */
    fun exportPdf(uri: Uri) {
        val current = analysis?.takeIf { it.result != null } ?: return
        val currentNotes = notes
        viewModelScope.launch {
            message = try {
                withContext(Dispatchers.IO) {
                    val stream = requireNotNull(getApplication<Application>().contentResolver.openOutputStream(uri)) {
                        "Файл недоступен для записи"
                    }
                    stream.use { PdfReportWriter().write(current, currentNotes, it) }
                }
                "PDF сохранён"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Не удалось сохранить PDF: ${e.message ?: e::class.simpleName}"
            }
        }
    }

    /** Имя файла по умолчанию: репозиторий и короткий SHA коммита. */
    fun pdfFileName(): String {
        val repo = analysis?.repository ?: return "report.pdf"
        return listOfNotNull(repo.owner, repo.name, repo.shortSha).joinToString("-") + ".pdf"
    }

    private fun refreshHistory() {
        val session = account?.session
        viewModelScope.launch {
            try {
                val items = if (session == null) withContext(Dispatchers.IO) { historyStore.list() }
                else checkNotNull(api).history(session).sortedByDescending { it.createdAt }
                if (account?.session == session) history = items
            } catch (error: BackendFailure) {
                if (account?.session == session) message = error.message
            }
        }
    }

    private fun persist() {
        val current = analysis?.takeIf { it.result != null } ?: return
        val record = HistoryRecord(current, notes, analysisLaunchSettings)
        val session = account?.session
        viewModelScope.launch {
            // Сохранения идут по очереди, чтобы быстрые правки заметок не перезаписали друг друга.
            saveLock.withLock {
                try {
                    if (session == null) withContext(Dispatchers.IO) { historyStore.save(record) }
                    else checkNotNull(api).saveHistory(session, historyStore.toHistoryItem(record), record)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (account?.session == session) message = "Не удалось сохранить отчёт в истории."
                }
            }
        }
    }

    /** Кнопка «Отменить анализ» и системная «Назад» на экране загрузки. */
    fun cancelAndReturn() {
        cancelAnalysisJob()
        backStack = backStack.takeWhile { it != Screen.Progress }.ifEmpty { listOf(Screen.NewAnalysis) }
    }

    fun newAnalysis() {
        cancelAnalysisJob()
        val previousScreens = beforeAnalysisScreens()
        backStack = if (previousScreens.lastOrNull() == Screen.NewAnalysis) {
            previousScreens
        } else {
            previousScreens + Screen.NewAnalysis
        }
    }

    private fun returnToForm(problem: StartProblem) {
        startProblem = problem
        backStack = beforeAnalysisScreens().ifEmpty { listOf(Screen.NewAnalysis) }
    }

    private fun cancelAnalysisJob() {
        analysisJob?.cancel()
        analysisJob = null
        analysisStartedAt = null
    }

    private fun beforeAnalysisScreens(): List<Screen> =
        backStack.takeWhile { it != Screen.Result && it != Screen.Progress }

}

private fun createRepositoryAnalyzer(server: ServerAnalysisEngine?): RepositoryAnalyzer {
    val githubToken = BuildConfig.GITHUB_TOKEN.ifBlank { null }
    val modelKey = BuildConfig.LLM_API_KEY.ifBlank { null }
    val modelClient = if (modelKey == null) {
        HeuristicOnlyClient
    } else {
        AnthropicAnalysisClient(modelKey, BuildConfig.LLM_MODEL, Dispatchers.IO)
    }
    val localEngine = AnalysisEngine(
        github = GitHubRestClient(io = Dispatchers.IO, token = githubToken),
        insights = modelClient
    )
    return RepositoryAnalyzer { owner, name, settings, onUpdate ->
        if (server != null && settings.requestsKotlinServer) {
            server.analyze(owner, name, settings, onUpdate)
        } else {
            withContext(Dispatchers.Default) { localEngine.analyze(owner, name, settings, onUpdate) }
        }
    }
}
