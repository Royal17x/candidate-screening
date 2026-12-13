package com.example.aicodescreening.preview

import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.AnalysisResult
import com.example.aicodescreening.model.AnalysisStatus
import com.example.aicodescreening.model.CodeLine
import com.example.aicodescreening.model.Complexity
import com.example.aicodescreening.model.Entry
import com.example.aicodescreening.model.Evidence
import com.example.aicodescreening.model.Hotspot
import com.example.aicodescreening.model.Level
import com.example.aicodescreening.model.Metrics
import com.example.aicodescreening.model.Question
import com.example.aicodescreening.model.RepositoryInfo
import com.example.aicodescreening.model.Roles
import com.example.aicodescreening.model.Signal
import com.example.aicodescreening.model.SkillAssessment
import com.example.aicodescreening.model.SkillStatus
import com.example.aicodescreening.model.Stage
import com.example.aicodescreening.model.StageState
import com.example.aicodescreening.model.Tone

/**
 * Демонстрационные данные (Kotlin-проект alexdev/shop-android) для @Preview.
 */
object SampleData {
    private fun code(start: Int, highlighted: Set<Int>, vararg lines: String) =
        lines.mapIndexed { i, text -> CodeLine(start + i, text, i in highlighted) }

    private val sessionCode = code(
        34,
        setOf(4, 5),
        "class SessionRepository @Inject constructor(",
        "    private val api: AuthApi,",
        "    private val store: TokenStore",
        ") {",
        "    private val refreshLock = Mutex()",
        "    suspend fun refresh(): Token = refreshLock.withLock {",
        "        store.token()?.takeIf { !it.isExpired } ?: api.refresh().also { store.save(it) }",
        "    }",
        "}"
    )

    val hotspots = listOf(
        Hotspot(
            id = "h1",
            title = "Обновление сессии",
            path = "app/src/main/java/shop/data/auth/SessionRepository.kt",
            description = "Обновление токена под Mutex и сохранение в хранилище.",
            whyImportant = "Проверяет понимание конкурентных запросов и структурированной конкурентности.",
            complexity = Complexity.HIGH,
            roleRelevance = 96,
            language = "Kotlin",
            startLine = 34,
            endLine = 42,
            code = sessionCode,
            topics = listOf("Корутины и конкурентность")
        ),
        Hotspot(
            id = "h2",
            title = "Состояние экрана каталога",
            path = "app/src/main/java/shop/ui/catalog/CatalogViewModel.kt",
            description = "StateFlow с UiState и обработкой ошибок загрузки.",
            whyImportant = "Показывает, как кандидат строит однонаправленный поток данных.",
            complexity = Complexity.MEDIUM,
            roleRelevance = 90,
            language = "Kotlin",
            startLine = 18,
            endLine = 24,
            code = code(
                18,
                setOf(1, 2),
                "class CatalogViewModel(private val repo: CatalogRepository) : ViewModel() {",
                "    val state: StateFlow<CatalogUiState> = repo.products()",
                "        .map<List<Product>, CatalogUiState> { CatalogUiState.Success(it) }",
                "        .catch { emit(CatalogUiState.Error(it.message)) }",
                "        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CatalogUiState.Loading)",
                "}"
            ),
            topics = listOf("Flow и состояние")
        )
    )

    val questions = listOf(
        Question("skill-coroutines", 1, "Почему refresh() в SessionRepository.kt защищён Mutex и что будет без него?", "Корутины", "SessionRepository.kt", null),
        Question("q2", 2, "Зачем в CatalogViewModel.kt используется WhileSubscribed(5_000)?", "Flow и состояние", "CatalogViewModel.kt", "h2"),
        Question("skill-testing", 3, "Как бы вы протестировали ViewModel с StateFlow и корутинами?", "Тестирование", "", null)
    )

    val skills = listOf(
        SkillAssessment(
            id = "coroutines",
            title = "Корутины",
            description = "Структурированная конкурентность, диспетчеры, синхронизация.",
            status = SkillStatus.CONFIRMED,
            reason = "Найдено свидетельств: 2 из 3 критериев.",
            evidence = listOf(
                Evidence(
                    criterion = "Синхронизация общего состояния",
                    explanation = "Mutex защищает обновление токена от параллельных запросов.",
                    path = hotspots[0].path,
                    startLine = 34,
                    endLine = 42,
                    code = sessionCode,
                    question = questions[0].text
                )
            )
        ),
        SkillAssessment(
            id = "compose",
            title = "Jetpack Compose",
            description = "Состояние, recomposition, state hoisting.",
            status = SkillStatus.DISCUSS,
            reason = "Найдено свидетельство только по критерию «Composable-функции». Уточните остальное на интервью.",
            evidence = emptyList()
        ),
        SkillAssessment(
            id = "testing",
            title = "Тестирование",
            description = "Unit-тесты, тесты корутин и Flow.",
            status = SkillStatus.INSUFFICIENT,
            reason = "В 48 Kotlin-файлах не найдено признаков: unit-тесты; тесты корутин. Это не нулевая оценка — уточните навык на интервью.",
            evidence = emptyList()
        )
    )

    private val paths = listOf(
        "app/", "app/src/", "app/src/main/", "app/src/main/java/", "app/src/main/java/shop/",
        "app/src/main/java/shop/data/", "app/src/main/java/shop/data/auth/",
        "app/src/main/java/shop/data/auth/SessionRepository.kt", "app/src/main/java/shop/ui/",
        "app/src/main/java/shop/ui/catalog/", "app/src/main/java/shop/ui/catalog/CatalogViewModel.kt",
        "app/build.gradle.kts", "gradle/", "gradle/libs.versions.toml", "settings.gradle.kts", "README.md"
    )

    val entries = paths.map { Entry(it.trimEnd('/'), it.endsWith('/'), if (it.endsWith('/')) 0 else 2400) }

    val result = AnalysisResult(
        rubricVersion = "android-1.0",
        skills = skills,
        summary = "Модульная структура с понятными слоями. На интервью стоит проверить корутины, состояние экранов и тестирование.",
        levelFit = "Соответствие уровню Middle: частичное",
        strengths = listOf("модульная структура с понятными слоями"),
        weaknesses = listOf("нет автотестов"),
        signals = listOf(Signal("Архитектура: сильная", Tone.POSITIVE), Signal("Тесты: нет", Tone.WARNING)),
        technologies = listOf("Kotlin", "Android", "Jetpack Compose", "Coroutines", "Hilt"),
        metrics = Metrics(files = 96, directories = 21, sizeBytes = 480_000, hotspots = 2, complexHotspots = 1, questions = 3),
        hotspots = hotspots,
        questions = questions,
        estimatedInterviewMinutes = 10,
        entries = entries,
        usedLanguageModel = false
    )

    val stages = listOf(
        Stage("clone", "Снимок коммита", "Снимок коммита 3f9c2ab получен", StageState.DONE),
        Stage("structure", "Анализ структуры", "Kotlin-файлов: 48; определены модули и зависимости", StageState.DONE),
        Stage("code", "Матрица навыков", "Проверяем Jetpack Compose, Coroutines с учётом роли", StageState.ACTIVE),
        Stage("hotspots", "Поиск ключевых участков", "Сопоставим сложность и влияние", StageState.PENDING),
        Stage("questions", "Формирование вопросов", "Создадим сценарий технического интервью", StageState.PENDING)
    )

    val repository = RepositoryInfo(
        owner = "alexdev",
        name = "shop-android",
        url = "https://github.com/alexdev/shop-android",
        branch = "main",
        pushedAt = null,
        commitSha = "3f9c2ab8d41e07c6a5b2f0e9d8c7b6a5f4e3d2c1"
    )

    val inProgress = Analysis(
        id = "demo",
        status = AnalysisStatus.RUNNING,
        progress = 62,
        filesTotal = 48,
        filesProcessed = 30,
        elapsedSeconds = 18,
        repository = repository,
        role = Roles.default,
        level = Level.MIDDLE,
        stages = stages,
        liveInsight = "Корутины — подтверждено кодом.",
        error = null,
        result = null,
        createdAt = "2026-11-19T10:00:00Z"
    )

    val completed = inProgress.copy(
        status = AnalysisStatus.COMPLETED,
        progress = 100,
        filesProcessed = 48,
        stages = stages.map { it.copy(state = StageState.DONE) },
        result = result
    )
}
