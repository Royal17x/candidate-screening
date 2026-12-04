package com.example.aicodescreening.presentation

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.aicodescreening.BuildConfig
import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.AnalysisSettings
import com.example.aicodescreening.model.AnalysisStatus
import com.example.aicodescreening.model.QuestionNote
import com.example.aicodescreening.model.RepositoryInfo
import com.example.aicodescreening.model.Stage
import com.example.aicodescreening.model.StageState
import com.example.aicodescreening.pdf.PdfReportWriter
import com.example.aicodescreening.presentation.screens.PlacesFilter
import com.example.aicodescreening.repositoryanalysis.AnalysisEngine
import com.example.aicodescreening.repositoryanalysis.AnalysisFailure
import com.example.aicodescreening.repositoryanalysis.AnthropicAnalysisClient
import com.example.aicodescreening.repositoryanalysis.HeuristicOnlyClient
import com.example.aicodescreening.repositoryanalysis.RepositoryUrlValidator
import com.example.aicodescreening.repositoryanalysis.github.GitHubRestClient
import com.example.aicodescreening.storage.AppPreferences
import com.example.aicodescreening.storage.HistoryItem
import com.example.aicodescreening.storage.HistoryRecord
import com.example.aicodescreening.storage.HistoryStore
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Экраны приложения. */
sealed interface Screen {
    data object Onboarding : Screen
    data object NewAnalysis : Screen
    data object Progress : Screen
    data object Result : Screen
    data object Places : Screen
    data class Detail(val hotspotId: String) : Screen
    data object Questions : Screen
    data object Structure : Screen
    data object Settings : Screen
    data object Skills : Screen
    data class SkillDetail(val skillId: String) : Screen
    data object History : Screen
}

/** Вкладки нижней навигации. */
enum class Tab { Analysis, Places, Questions, Settings }

/** Ошибка запуска, которую показываем под полем ссылки на экране «Новый анализ». */
data class StartProblem(val message: String, val example: String? = null)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = AppPreferences(application)

    // Этап 1: анализ выполняется на устройстве — GitHub REST API + эвристики,
    // а при наличии ключа в local.properties вывод уточняет языковая модель.
    private val engine = AnalysisEngine(
        github = GitHubRestClient(io = Dispatchers.IO, token = BuildConfig.GITHUB_TOKEN.ifBlank { null }),
        insights = if (BuildConfig.LLM_API_KEY.isNotBlank()) {
            AnthropicAnalysisClient(BuildConfig.LLM_API_KEY, BuildConfig.LLM_MODEL, Dispatchers.IO)
        } else {
            HeuristicOnlyClient
        }
    )
    private var analysisJob: Job? = null
    private val historyStore = HistoryStore(File(application.filesDir, "history"))
    private val saveLock = Mutex()

    var backStack by mutableStateOf(
        if (prefs.onboardingDone) listOf<Screen>(Screen.NewAnalysis) else listOf(Screen.Onboarding)
    )
        private set

    var settings by mutableStateOf(prefs.settings)
        private set
    var repositoryUrl by mutableStateOf(prefs.lastRepositoryUrl)
        private set
    var startProblem by mutableStateOf<StartProblem?>(null)
        private set
    var analysis by mutableStateOf<Analysis?>(null)
        private set
    var message by mutableStateOf<String?>(null)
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

    fun saveSettings() {
        prefs.settings = settings
        message = "Настройки сохранены — применятся к следующему анализу"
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

        analysisJob?.cancel()
        analysis = placeholder(owner, name)
        notes = emptyMap()
        showProgress()
        analysisJob = viewModelScope.launch {
            try {
                val finished = engine.analyze(owner, name, settings) { analysis = it }
                analysis = finished
                if (finished.status == AnalysisStatus.COMPLETED) {
                    persist()
                    showResult()
                }
            } catch (e: AnalysisFailure) {
                returnToForm(StartProblem(e.message ?: "Анализ не удался"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                returnToForm(StartProblem("Не удалось завершить анализ: ${e.message ?: e::class.simpleName}"))
            }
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
            val record = withContext(Dispatchers.IO) { historyStore.load(item.id) }
            if (record?.analysis?.result == null) {
                message = "Не удалось открыть отчёт"
                refreshHistory()
                return@launch
            }
            analysisJob?.cancel()
            analysis = record.analysis
            notes = record.notes
            backStack = backStack.takeWhile { it != Screen.History && it != Screen.Result } + Screen.Result
        }
    }

    fun deleteHistory(item: HistoryItem) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { historyStore.delete(item.id) }
            message = "Отчёт удалён"
            refreshHistory()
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
        viewModelScope.launch {
            history = withContext(Dispatchers.IO) { historyStore.list() }
        }
    }

    private fun persist() {
        val current = analysis?.takeIf { it.result != null } ?: return
        val record = HistoryRecord(current, notes)
        viewModelScope.launch(Dispatchers.IO) {
            // Сохранения идут по очереди, чтобы быстрые правки заметок не перезаписали друг друга.
            saveLock.withLock { runCatching { historyStore.save(record) } }
        }
    }

    /** Кнопка «Отменить анализ» и системная «Назад» на экране загрузки. */
    fun cancelAndReturn() {
        analysisJob?.cancel()
        analysisJob = null
        backStack = backStack.takeWhile { it != Screen.Progress }.ifEmpty { listOf(Screen.NewAnalysis) }
    }

    fun newAnalysis() {
        analysisJob?.cancel()
        backStack = backStack.takeWhile { it != Screen.Result && it != Screen.Progress }
            .ifEmpty { listOf(Screen.NewAnalysis) }
            .let { if (it.last() == Screen.NewAnalysis) it else it + Screen.NewAnalysis }
    }

    private fun returnToForm(problem: StartProblem) {
        startProblem = problem
        backStack = backStack.takeWhile { it != Screen.Progress && it != Screen.Result }
            .ifEmpty { listOf(Screen.NewAnalysis) }
    }

    private fun showProgress() {
        backStack = backStack.takeWhile { it != Screen.Result && it != Screen.Progress } + Screen.Progress
    }

    private fun showResult() {
        backStack = backStack.takeWhile { it != Screen.Result && it != Screen.Progress } + Screen.Result
    }

    /** Состояние экрана загрузки до первого ответа GitHub. */
    private fun placeholder(owner: String, name: String) = Analysis(
        id = "pending",
        status = AnalysisStatus.RUNNING,
        progress = 0,
        filesTotal = 0,
        filesProcessed = 0,
        elapsedSeconds = 0,
        repository = RepositoryInfo(owner, name, "https://github.com/$owner/$name", null, null),
        role = settings.role,
        level = settings.level,
        stages = listOf(
            Stage("clone", "Снимок коммита", "Зафиксируем коммит и скачаем код", StageState.ACTIVE),
            Stage("structure", "Анализ структуры", "Определим модули, зависимости и стек", StageState.PENDING),
            Stage("code", "Матрица навыков", "Сверим код с рубрикой роли", StageState.PENDING),
            Stage("hotspots", "Поиск ключевых участков", "Сопоставим сложность и влияние", StageState.PENDING),
            Stage("questions", "Формирование вопросов", "Создадим сценарий технического интервью", StageState.PENDING)
        ),
        liveInsight = null,
        error = null,
        result = null,
        createdAt = ""
    )
}
