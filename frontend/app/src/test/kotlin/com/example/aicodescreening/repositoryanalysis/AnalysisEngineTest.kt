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
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Сценарии US-01: снимок коммита, матрица навыков, приватный и пустой репозиторий, лимит GitHub. */
class AnalysisEngineTest {
    private val settings = AnalysisSettings(role = Roles.default, level = Level.MIDDLE)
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
        assertEquals("android-1.0", report.rubricVersion)
        assertTrue(report.technologies.toString(), "Android" in report.technologies)
        assertTrue(report.technologies.toString(), "Jetpack Compose" in report.technologies)

        val skills = report.skills.associateBy { it.id }
        assertEquals(SkillStatus.CONFIRMED, skills.getValue("coroutines").status)
        assertEquals(SkillStatus.CONFIRMED, skills.getValue("testing").status)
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
    fun repositoryWithoutKotlinIsRejected() = runTest {
        val files = mapOf("README.md" to "# Проект на Python\n", "main.py" to "print('hi')")
        expectFailure(AnalysisFailure.Code.NO_KOTLIN, FakeGitHub(files, sha))
    }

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
            preferFileDownload: Boolean,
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
            // Как и настоящий клиент, отдаём тексты только Kotlin-файлов, скриптов сборки и README.
            val texts = files.filterKeys { it.endsWith(".kt") || it.endsWith(".kts") || it.endsWith(".toml") || it.startsWith("README") }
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
