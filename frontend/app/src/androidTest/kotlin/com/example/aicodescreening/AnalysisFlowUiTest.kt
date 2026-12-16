package com.example.aicodescreening

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.aicodescreening.presentation.AppViewModel
import com.example.aicodescreening.presentation.navigation.AppRoot
import com.example.aicodescreening.presentation.theme.AICodeScreeningTheme
import com.example.aicodescreening.preview.SampleData
import com.example.aicodescreening.repositoryanalysis.RepositoryAnalyzer
import com.example.aicodescreening.storage.AccountSessionStore
import com.example.aicodescreening.storage.AppPreferences
import com.example.aicodescreening.storage.HistoryStore
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class AnalysisFlowUiTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var directory: File
    private lateinit var preferences: AppPreferences
    private lateinit var history: HistoryStore
    private lateinit var analyzer: RepositoryAnalyzer
    private var scenario: ActivityScenario<ComponentActivity>? = null

    @Before
    fun setUp() {
        directory = Files.createTempDirectory(application.cacheDir.toPath(), "analysis-ui-").toFile()
        preferences = AppPreferences(application.getSharedPreferences(directory.name, Context.MODE_PRIVATE))
        history = HistoryStore(File(directory, "history"))
        analyzer = RepositoryAnalyzer { _, _, _, _, _ -> error("Unexpected analysis request") }
    }

    @After
    fun tearDown() {
        scenario?.close()
        application.deleteSharedPreferences(directory.name)
        directory.deleteRecursively()
    }

    @Test
    fun guestCanAnalyzeRepositoryAndOpenInterviewQuestions() {
        returnFixtureFromAnalyzer()
        launchApp()

        compose.onNodeWithText("Начать").performClick()
        compose.onNodeWithText("Продолжить как гость").performClick()
        enterRepositoryAndStart(SampleData.repository.url)

        waitForText("Результат анализа")
        compose.onNodeWithText(SampleData.repository.name).assertIsDisplayed()
        compose.onNodeWithText("Вопросы").performClick()
        compose.onNodeWithText("Вопросы для интервью").assertIsDisplayed()
        compose.onNodeWithText(SampleData.result.questions.first().text).assertIsDisplayed()
    }

    @Test
    fun invalidLinkShowsAnErrorAndDoesNotCallAnalyzer() {
        val requests = AtomicInteger()
        analyzer = RepositoryAnalyzer { _, _, _, _, _ ->
            requests.incrementAndGet()
            SampleData.completed
        }
        preferences.onboardingDone = true
        launchApp()

        enterRepositoryAndStart("https://example.org/team/project")

        compose.onNodeWithText("Поддерживаются только репозитории GitHub.", substring = true)
            .assertIsDisplayed()
        compose.onNodeWithText("Новый анализ").assertIsDisplayed()
        assertEquals(0, requests.get())
    }

    @Test
    fun savedReportReopensFromHistoryAfterClosingAndLaunchingApp() {
        returnFixtureFromAnalyzer()
        preferences.onboardingDone = true
        launchApp()
        enterRepositoryAndStart(SampleData.repository.url)
        waitForText("Результат анализа")
        compose.waitUntil(10_000) { history.load(SampleData.completed.id) != null }

        scenario?.close()
        analyzer = RepositoryAnalyzer { _, _, _, _, _ -> error("Opening history must not reanalyze the repository") }
        launchApp()
        compose.onNodeWithContentDescription("Проанализированные репозитории").performClick()
        val repository = SampleData.repository
        waitForText("${repository.owner}/${repository.name}")
        compose.onNodeWithText("${repository.owner}/${repository.name}").performClick()

        waitForText("Результат анализа")
        compose.onNodeWithText(repository.name).assertIsDisplayed()
        compose.onNodeWithText("коммит ${repository.shortSha}", substring = true).assertIsDisplayed()
    }

    private fun returnFixtureFromAnalyzer() {
        analyzer = RepositoryAnalyzer { owner, name, _, _, _ ->
            assertEquals(SampleData.repository.owner, owner)
            assertEquals(SampleData.repository.name, name)
            SampleData.completed
        }
    }

    private fun launchApp() {
        scenario = ActivityScenario.launch(ComponentActivity::class.java).also {
            it.onActivity { activity ->
                activity.setContent {
                    val vm: AppViewModel = viewModel {
                        AppViewModel(
                            application, analyzer, preferences, history,
                            "http://127.0.0.1:1", AccountSessionStore(File(directory, "session"))
                        )
                    }
                    AICodeScreeningTheme { AppRoot(vm) }
                }
            }
        }
    }

    private fun enterRepositoryAndStart(url: String) {
        compose.onNode(hasSetTextAction()).performTextInput(url)
        compose.onNodeWithText("Запустить анализ").performScrollTo().performClick()
    }

    private fun waitForText(text: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text).assertIsDisplayed()
    }
}
