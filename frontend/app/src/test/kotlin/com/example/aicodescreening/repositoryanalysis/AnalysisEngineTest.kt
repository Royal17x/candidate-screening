package com.example.aicodescreening.repositoryanalysis

import com.example.aicodescreening.model.AnalysisSettings
import com.example.aicodescreening.model.AnalysisStatus
import com.example.aicodescreening.model.Entry
import com.example.aicodescreening.model.Level
import com.example.aicodescreening.model.Roles
import com.example.aicodescreening.model.SkillStatus
import com.example.aicodescreening.model.StageState
import com.example.aicodescreening.repositoryanalysis.github.GitHubException
import com.example.aicodescreening.repositoryanalysis.github.GitHubFailure
import com.example.aicodescreening.repositoryanalysis.github.GitHubSource
import com.example.aicodescreening.repositoryanalysis.github.RepositoryInfo
import com.example.aicodescreening.repositoryanalysis.github.RepositorySnapshot
import com.example.aicodescreening.repositoryanalysis.github.SnapshotLimits
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Сценарии US-01: снимок коммита, матрица навыков, приватный и пустой репозиторий, лимит GitHub. */
class AnalysisEngineTest {
    private val settings = AnalysisSettings(role = Roles.MOBILE, level = Level.MIDDLE)
    private val sha = "3f9c2ab8d41e07c6a5b2f0e9d8c7b6a5f4e3d2c1"

    @Test
    fun analysesKotlinRepositoryAndBuildsSkillMatrix() = runTest {
        val updates = mutableListOf<Int>()
        val result = AnalysisEngine(FakeGitHub(sampleFiles, sha)).analyze("alexdev", "shop-android", settings) {
            updates += it.progress
        }

        assertEquals(AnalysisStatus.COMPLETED, result.status)
        assertEquals(100, result.progress)
        assertTrue(result.stages.all { it.state == StageState.DONE })
        assertTrue("прогресс растёт", updates.zipWithNext().all { (a, b) -> b >= a })

        // Отчёт привязан к коммиту, ссылки ведут на тот же снимок.
        assertEquals(sha, result.repository.commitSha)
        assertTrue(result.repository.fileUrl("a.kt", 1, 2).contains("/blob/$sha/a.kt#L1-L2"))

        val report = requireNotNull(result.result)
        assertEquals("android-1.0+quality-1.0", report.rubricVersion)
        assertTrue(report.technologies.toString(), "Android" in report.technologies)
        assertTrue(report.technologies.toString(), "Jetpack Compose" in report.technologies)

        val skills = report.skills.associateBy { it.id }
        assertEquals(SkillStatus.CONFIRMED, skills.getValue("coroutines").status)
        assertEquals(SkillStatus.DISCUSS, skills.getValue("testing").status)
        val storage = skills.getValue("storage")
        assertEquals(SkillStatus.INSUFFICIENT, storage.status)
        assertTrue("причина указана", storage.reason.contains("не нулевая оценка"))

        val evidence = skills.getValue("coroutines").evidence.first()
        assertTrue(evidence.code.any { it.highlighted })
        assertTrue(evidence.startLine in 1..evidence.endLine)

        assertTrue(report.questions.any { it.id == "skill-storage" })
        assertTrue(report.questions.all { it.text.isNotBlank() && !it.text.contains("{") })
        assertEquals(report.questions.indices.map { it + 1 }, report.questions.map { it.number })
        assertTrue(report.levelFit.contains("Middle"))
    }

    @Test
    fun cancellationDuringEnrichmentDoesNotPublishACompletedReport() = runTest {
        val cancellation = CancellationException("Тестовая отмена")
        val modelClient = object : CodeAnalysisClient {
            override val isEnabled = true

            override suspend fun enrich(request: InsightRequest): InsightResult? {
                throw cancellation
            }
        }
        val github = FakeGitHub(sampleFiles, sha)
        val engine = AnalysisEngine(github, insights = modelClient)
        val statuses = mutableListOf<AnalysisStatus>()

        try {
            engine.analyze("alexdev", "shop-android", settings) { update ->
                statuses += update.status
            }
            fail("Ожидалась отмена анализа")
        } catch (error: CancellationException) {
            assertEquals(cancellation, error)
        }

        assertTrue(AnalysisStatus.COMPLETED !in statuses)
    }

    @Test
    fun privateRepositoryIsRejected() = runTest {
        expectFailure(AnalysisFailure.Code.NOT_ACCESSIBLE, FakeGitHub(sampleFiles, sha, failure = GitHubFailure.NOT_ACCESSIBLE))
    }

    @Test
    fun rateLimitIsReported() = runTest {
        expectFailure(AnalysisFailure.Code.RATE_LIMITED, FakeGitHub(sampleFiles, sha, failure = GitHubFailure.RATE_LIMITED))
    }

    @Test
    fun tooLargeRepositoryIsReported() = runTest {
        expectFailure(AnalysisFailure.Code.TOO_LARGE, FakeGitHub(sampleFiles, sha, snapshotFailure = GitHubFailure.TOO_LARGE))
    }

    @Test
    fun repositoryWithoutSupportedSourceFilesIsRejected() = runTest {
        val files = mapOf("README.md" to "# Документация проекта\n", "logo.svg" to "<svg/>")
        expectFailure(AnalysisFailure.Code.NO_SUPPORTED_CODE, FakeGitHub(files, sha))
    }

    @Test
    fun showsReadmeWithoutUsingItAsEvidenceOrForLevelFit() = runTest {
        val sourceFiles = sampleFiles - "README.md"
        val description = "Android-приложение магазина."
        val withoutReadme = analyze(sourceFiles, Roles.MOBILE)
        val withReadme = analyze(
            sourceFiles + ("ReadMe.md" to
                "<div><picture><img src=\"logo.png\"></picture></div>\n$description\n" +
                "fun process() = TODO()\n".repeat(40)),
            Roles.MOBILE
        )

        assertEquals(null, withoutReadme.readmeExcerpt)
        assertTrue(withReadme.readmeExcerpt.orEmpty().startsWith(description))
        assertFalse(withReadme.readmeExcerpt.orEmpty().contains("logo.png"))
        assertEquals(withoutReadme.skills, withReadme.skills)
        assertEquals(withoutReadme.levelFit, withReadme.levelFit)
        assertEquals(withoutReadme.weaknesses, withReadme.weaknesses)
        assertFalse(withoutReadme.weaknesses.any { "README" in it })
    }

    @Test
    fun moreFilesAndEmptyTestsDoNotIncreaseLevelFit() = runTest {
        val source = mapOf("src/Main.kt" to "fun main() = Unit")
        val filler = (1..45).associate { "src/utility/Helper$it.kt" to "fun helper$it() = Unit" }
        val padded = source + filler + mapOf(
            "tests/PlaceholderTest.kt" to "@Test fun placeholder() { assertTrue(true) }",
            "domain/Errors.kt" to "fun ignore() { try { work() } catch (error: Exception) {} }",
            "ui/Comments.kt" to "// interface InvoiceRepository\nfun render() = Unit",
            "data/Storage.kt" to "val data = emptyList<String>()",
            ".github/workflows/ci.yml" to "name: Build"
        )

        val smallReport = analyze(source, Roles.BACKEND)
        val largeReport = analyze(padded, Roles.BACKEND)
        assertTrue(largeReport.metrics.files > smallReport.metrics.files)
        assertEquals("Соответствие уровню Middle: недостаточно данных", largeReport.levelFit)
        assertEquals(smallReport.levelFit, largeReport.levelFit)
        assertEquals(smallReport.signals, largeReport.signals)
        assertTrue(largeReport.questions.take(3).all { it.file.isEmpty() })
        assertTrue(largeReport.questions.take(3).all { it.text.startsWith("Выберите в проекте") })
    }

    @Test
    fun checksArchitectureErrorHandlingAndFailureTestsFromCode() = runTest {
        val code = mapOf(
            "src/Orders.kt" to """
                interface OrderRepository { fun load(): Result<Order> }
                class LoadOrder(private val repository: OrderRepository) {
                    fun run(): Result<Order> = repository.load().onFailure { logger.error("Load failed", it) }
                }
            """.trimIndent(),
            "tests/OrdersTest.kt" to """
                @Test fun loadsOrder() { assertEquals(expectedOrder, useCase.run().getOrThrow()) }
            """.trimIndent()
        )

        val junior = analyze(code, Roles.FULL_STACK, Level.JUNIOR)
        val middle = analyze(code, Roles.FULL_STACK, Level.MIDDLE)
        val senior = analyze(code, Roles.FULL_STACK, Level.SENIOR)
        assertEquals("Соответствие уровню Junior: высокое", junior.levelFit)
        assertEquals("Соответствие уровню Middle: высокое", middle.levelFit)
        assertEquals("Соответствие уровню Senior: частичное", senior.levelFit)
        assertEquals(SkillStatus.DISCUSS, senior.skills.single { it.id == "testing" }.status)
        assertEquals(
            listOf("skill-architecture", "skill-errors", "skill-testing"),
            middle.questions.take(3).map { it.id }
        )
        val juniorArchitecture = junior.questions.first().text
        val seniorArchitecture = senior.questions.first().text
        assertTrue(juniorArchitecture.startsWith("src/Orders.kt, строки "))
        assertTrue(juniorArchitecture.contains("Проведите один запрос"))
        assertTrue(seniorArchitecture.contains("Что выиграет и потеряет команда"))
        assertTrue(middle.questions[1].text.contains("повтор безопасен"))
        assertTrue(middle.questions[2].text.startsWith("tests/OrdersTest.kt, строки "))

        val withFailureTest = code + ("tests/FailureTest.kt" to
            "@Test fun rejectsUnavailableOrder() { assertFailsWith<IOException> { useCase.run().getOrThrow() } }")
        val complete = analyze(withFailureTest, Roles.FULL_STACK, Level.SENIOR)
        assertEquals("Соответствие уровню Senior: высокое", complete.levelFit)
        val evidence = complete.skills.single { it.id == "testing" }.evidence
        assertEquals(setOf("tests/OrdersTest.kt", "tests/FailureTest.kt"), evidence.map { it.path }.toSet())
    }

    @Test
    fun keyPlacesAndTheirQuestionsFollowSelectedRole() = runTest {
        val frontendPath = "src/frontend/Orders.tsx"
        val backendPath = "src/backend/Orders.kt"
        val files = mapOf(
            frontendPath to "function Orders() { const orders = useState([]); return <form />; }",
            backendPath to "fun orders() = transaction { routing { get(\"/orders\") { call.respond(records) } } }"
        )

        val backend = analyze(files, Roles.BACKEND)
        val frontend = analyze(files, Roles.FRONTEND)
        val fullStack = analyze(files, Roles.FULL_STACK)
        assertEquals(listOf(backendPath), backend.hotspots.map { it.path })
        assertEquals(listOf(frontendPath), frontend.hotspots.map { it.path })
        assertEquals(setOf(frontendPath, backendPath), fullStack.hotspots.map { it.path }.toSet())
        assertEquals(1, backend.metrics.hotspots)
        assertTrue(backend.questions.filter { it.hotspotId != null }.all { it.file == "Orders.kt" })
    }

    @Test
    fun hotspotSearchInspectsAll904KotlinFilesIncludingTheLastSource() = runTest {
        val files = (1..903).associate { "src/Source$it.kt" to "val number$it = $it" }
        val lastSource = "src/Service.kt"
        val input = files + mapOf(
            "build.gradle.kts" to """plugins { id("org.jetbrains.kotlinx.rpc.plugin") }""",
            lastSource to "import kotlinx.rpc.annotations.Rpc\n@Rpc\ninterface ReportService"
        )
        val inspected = mutableListOf<Int>()
        val result = AnalysisEngine(FakeGitHub(input, sha)).analyze(
            "example", "large-rpc", settings.copy(role = Roles.BACKEND)
        ) { update -> inspected += update.filesProcessed }

        assertEquals(904, result.filesTotal)
        assertEquals(904, result.filesProcessed)
        assertTrue(inspected.zipWithNext().all { (before, after) -> before <= after })
        val report = requireNotNull(result.result)
        assertTrue(report.hotspots.any { it.path == lastSource })
        assertFalse(report.isPartial)
    }

    @Test
    fun reusesCompleteSnapshotOnlyWhileTheCommitIsUnchanged() = runTest {
        val source = FakeGitHub(sampleFiles, sha)
        var currentSha = sha
        val downloads = mutableListOf<String>()
        val github = object : GitHubSource by source {
            override suspend fun latestCommit(owner: String, name: String, branch: String): String = currentSha

            override suspend fun snapshot(
                owner: String, name: String, sha: String, limits: SnapshotLimits,
                repositorySizeKb: Long?, onProgress: (Long) -> Unit
            ): RepositorySnapshot {
                downloads += sha
                return source.snapshot(owner, name, sha, limits, repositorySizeKb, onProgress)
            }
        }
        val engine = AnalysisEngine(github)

        val first = engine.analyze("alexdev", "shop-android", settings) {}
        val repeat = engine.analyze("alexdev", "shop-android", settings.copy(level = Level.SENIOR)) {}
        assertEquals(listOf(sha), downloads)
        assertEquals(Level.SENIOR, repeat.level)
        assertEquals(sha, repeat.repository.commitSha)

        currentSha = "0".repeat(40)
        val recalculated = engine.analyze(
            "alexdev", "shop-android", settings.copy(level = Level.JUNIOR), source = first.repository
        ) {}
        assertEquals(listOf(sha), downloads)
        assertEquals(sha, recalculated.repository.commitSha)
        assertEquals(Level.JUNIOR, recalculated.level)
        assertTrue(recalculated.result?.questions?.first()?.text != first.result?.questions?.first()?.text)

        val updated = engine.analyze("alexdev", "shop-android", settings) {}
        assertEquals(listOf(sha, currentSha), downloads)
        assertEquals(currentSha, updated.repository.commitSha)
    }

    @Test
    fun reportsOnlyLanguagesWithSourceFilesAndSortsByNumberOfFiles() = runTest {
        val files = mapOf(
            "code/Api.kt" to "fun api() = Unit",
            "code/other.PY" to "def other(): return 0",
            "code/first.py" to "def first(): return 1",
            "code/third.py" to "def third(): return 3",
            "code/Screen.ts" to "export const title = 'Hello'",
            "code/legacy.c" to "int main() { return 0; }",
            "vendor/Generated.java" to "class Generated {}",
            "code/generated.d.ts" to "declare const generated: string",
            "README.md" to "Examples in Java, Ruby and Rust"
        )
        val report = analyze(files, Roles.FULL_STACK)
        assertEquals(
            listOf("Python" to 3, "C" to 1, "Kotlin" to 1, "TypeScript" to 1),
            report.languagesInSnapshot().map { it.name to it.count }
        )
    }

    @Test
    fun fullStackReportUsesEvidenceFromBothWebAndPython() = runTest {
        val files = mapOf(
            "web/package.json" to """{"dependencies":{"react":"19.0.0"}}""",
            "web/src/Contact.tsx" to """
                export function Contact() {
                    const [email, setEmail] = useState("");
                    const [pending, setPending] = useState(false);
                    return <form aria-label="Contact"><label htmlFor="email">Email</label></form>;
                }
            """.trimIndent(),
            "server/pyproject.toml" to """dependencies = ["fastapi"]""",
            "server/routes.py" to """
                from fastapi import FastAPI
                from pydantic import BaseModel
                class ContactRequest(BaseModel):
                    email: str
                @app.post("/contact")
                def send_contact(request: ContactRequest):
                    try:
                        persist(request)
                    except ValueError:
                        raise InvalidContact()
            """.trimIndent()
        )
        val report = analyze(files, Roles.FULL_STACK)
        assertEquals("full-stack-1.0+quality-1.0", report.rubricVersion)
        assertTrue(report.technologies.containsAll(listOf("TypeScript", "Python", "React", "FastAPI")))
        assertTrue("Kotlin" !in report.technologies)
        assertTrue(report.skills.single { it.id == "web_ui" }.evidence.all { it.path.endsWith(".tsx") })
        assertTrue(report.skills.single { it.id == "http" }.evidence.any { it.path.endsWith(".py") })
        assertTrue(report.hotspots.any { it.language == "TypeScript" && it.code.isNotEmpty() })
    }

    @Test
    fun kotlinMultiplatformRpcLibraryUsesServiceContractRubric() = runTest {
        val files = mapOf(
            "build.gradle.kts" to """plugins { id("org.jetbrains.kotlinx.rpc.plugin"); kotlin("multiplatform") }""",
            "sample/src/commonMain/kotlin/GreetingService.kt" to """
                import kotlinx.rpc.annotations.Rpc
                @Rpc
                interface GreetingService {
                    suspend fun greet(request: GreetingRequest): String
                }
                @Serializable
                data class GreetingRequest(val name: String)
            """.trimIndent()
        )
        val report = analyze(files, Roles.BACKEND)
        assertEquals("backend-rpc-1.0+quality-1.0", report.rubricVersion)
        assertTrue(report.technologies.containsAll(listOf("Kotlin", "Kotlin Multiplatform", "kotlinx.rpc")))
        assertEquals(SkillStatus.CONFIRMED, report.skills.single { it.id == "rpc" }.status)
        assertTrue(report.questions.any { it.id == "skill-rpc" })
        assertTrue(report.hotspots.any { it.code.isNotEmpty() })
    }

    @Test
    fun mobileAndDesktopUseTheirOwnRubricsAndDetectLanguages() = runTest {
        val ios = analyze(
            mapOf("MainView.swift" to "import SwiftUI\nstruct MainView: View {\n @State var ready = false\n}"),
            Roles.MOBILE
        )
        assertEquals("mobile-1.0+quality-1.0", ios.rubricVersion)
        assertEquals(SkillStatus.CONFIRMED, ios.skills.single { it.id == "mobile_ui" }.status)
        assertTrue("Swift" in ios.technologies)

        val desktop = analyze(
            mapOf("MainWindow.cs" to "class MainWindow {\n public ICommand OpenFileCommand { get; set; }\n}"),
            Roles.DESKTOP
        )
        assertEquals("desktop-1.0+quality-1.0", desktop.rubricVersion)
        assertEquals(SkillStatus.CONFIRMED, desktop.skills.single { it.id == "desktop_ui" }.status)
        assertTrue("C#" in desktop.technologies)
    }

    private suspend fun analyze(files: Map<String, String>, role: String, level: Level = settings.level) =
        requireNotNull(
            AnalysisEngine(FakeGitHub(files, sha)).analyze("example", "demo", settings.copy(role = role, level = level)) {}.result
        )

    private suspend fun expectFailure(code: AnalysisFailure.Code, github: GitHubSource) {
        try {
            AnalysisEngine(github).analyze("alexdev", "shop-android", settings) {}
            fail("Ожидалась ошибка $code")
        } catch (e: AnalysisFailure) {
            assertEquals(code, e.code)
        }
    }

    private class FakeGitHub(
        private val files: Map<String, String>,
        private val sha: String,
        private val failure: GitHubFailure? = null,
        private val snapshotFailure: GitHubFailure? = null
    ) : GitHubSource {
        override suspend fun repository(owner: String, name: String): RepositoryInfo {
            failure?.let { throw GitHubException(it, "fake") }
            return RepositoryInfo(owner, name, "main", false, 120, Instant.parse("2026-11-18T11:58:00Z"))
        }

        override suspend fun latestCommit(owner: String, name: String, branch: String): String = sha

        override suspend fun snapshot(
            owner: String,
            name: String,
            sha: String,
            limits: SnapshotLimits,
            repositorySizeKb: Long?,
            onProgress: (Long) -> Unit
        ): RepositorySnapshot {
            snapshotFailure?.let { throw GitHubException(it, "fake") }
            onProgress(512L * 1024)
            val dirs = files.keys.flatMap { path ->
                val parts = path.split('/')
                (1 until parts.size).map { parts.take(it).joinToString("/") }
            }.toSet()
            val entries = (dirs.map { Entry(it, true, 0) } + files.map { (path, text) -> Entry(path, false, text.length.toLong()) })
                .sortedBy { it.path }
            val texts = files.filterKeys {
                RepositoryHeuristics.isCodeFile(it) || TechDetector.isManifest(it) || it.startsWith("README", ignoreCase = true)
            }
            return RepositorySnapshot(entries, texts, truncated = false)
        }
    }

    private val sampleFiles = mapOf(
        "README.md" to "# Shop\n\nAndroid-приложение магазина: каталог, корзина и авторизация. " +
            "Архитектура: UI (Compose) → ViewModel → репозитории. Сборка: ./gradlew assembleDebug. ".repeat(3),
        "settings.gradle.kts" to "rootProject.name = \"shop\"\ninclude(\":app\")\n",
        "app/build.gradle.kts" to """
            plugins {
                id("com.android.application")
                id("org.jetbrains.kotlin.plugin.compose")
            }
            android { buildFeatures { compose = true } }
            dependencies {
                implementation(platform("androidx.compose:compose-bom:2026.02.01"))
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
                testImplementation("junit:junit:4.13.2")
            }
        """.trimIndent(),
        "app/src/main/java/shop/data/auth/SessionRepository.kt" to """
            package shop.data.auth

            import kotlinx.coroutines.CoroutineDispatcher
            import kotlinx.coroutines.sync.Mutex
            import kotlinx.coroutines.sync.withLock
            import kotlinx.coroutines.withContext

            interface SessionRepository {
                suspend fun refresh(): Result<Token>
            }

            class DefaultSessionRepository(
                private val api: AuthApi,
                private val io: CoroutineDispatcher
            ) : SessionRepository {
                private val lock = Mutex()

                override suspend fun refresh(): Result<Token> = lock.withLock {
                    withContext(io) {
                        runCatching { api.refresh() }
                    }
                }
            }
        """.trimIndent(),
        "app/src/main/java/shop/ui/catalog/CatalogViewModel.kt" to """
            package shop.ui.catalog

            import androidx.lifecycle.ViewModel
            import androidx.lifecycle.viewModelScope
            import kotlinx.coroutines.flow.MutableStateFlow
            import kotlinx.coroutines.flow.StateFlow
            import kotlinx.coroutines.launch

            sealed interface CatalogUiState {
                data object Loading : CatalogUiState
                data class Success(val items: List<Product>) : CatalogUiState
                data class Error(val message: String) : CatalogUiState
            }

            class CatalogViewModel(private val repository: CatalogRepository) : ViewModel() {
                private val _state = MutableStateFlow<CatalogUiState>(CatalogUiState.Loading)
                val state: StateFlow<CatalogUiState> = _state

                fun load() {
                    viewModelScope.launch {
                        try {
                            _state.value = CatalogUiState.Success(repository.products())
                        } catch (e: IOException) {
                            _state.value = CatalogUiState.Error(e.message ?: "Ошибка сети")
                        }
                    }
                }
            }
        """.trimIndent(),
        "app/src/main/java/shop/ui/catalog/CatalogScreen.kt" to """
            package shop.ui.catalog

            import androidx.compose.runtime.Composable
            import androidx.compose.runtime.LaunchedEffect
            import androidx.compose.runtime.remember
            import androidx.lifecycle.compose.collectAsStateWithLifecycle

            @Composable
            fun CatalogScreen(viewModel: CatalogViewModel) {
                val state = viewModel.state.collectAsStateWithLifecycle()
                val formatter = remember { PriceFormatter() }
                LaunchedEffect(Unit) { viewModel.load() }
                CatalogContent(state.value, formatter)
            }
        """.trimIndent(),
        "app/src/test/java/shop/ui/catalog/CatalogViewModelTest.kt" to """
            package shop.ui.catalog

            import kotlinx.coroutines.test.runTest
            import org.junit.Assert.assertTrue
            import org.junit.Test

            class CatalogViewModelTest {
                private class FakeCatalogRepository : CatalogRepository {
                    override suspend fun products() = listOf(Product("1", "Чай"))
                }

                @Test
                fun loadsProducts() = runTest {
                    val viewModel = CatalogViewModel(FakeCatalogRepository())
                    viewModel.load()
                    assertTrue(viewModel.state.value is CatalogUiState.Success)
                }
            }
        """.trimIndent()
    )
}
