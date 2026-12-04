package com.example.aicodescreening

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.aicodescreening.presentation.AppViewModel
import com.example.aicodescreening.presentation.Screen
import com.example.aicodescreening.presentation.Tab
import com.example.aicodescreening.presentation.components.BottomNavBar
import com.example.aicodescreening.presentation.screens.DetailScreen
import com.example.aicodescreening.presentation.screens.HistoryScreen
import com.example.aicodescreening.presentation.screens.NewAnalysisScreen
import com.example.aicodescreening.presentation.screens.OnboardingScreen
import com.example.aicodescreening.presentation.screens.PlacesFilter
import com.example.aicodescreening.presentation.screens.PlacesScreen
import com.example.aicodescreening.presentation.screens.ProgressScreen
import com.example.aicodescreening.presentation.screens.QuestionsScreen
import com.example.aicodescreening.presentation.screens.ResultScreen
import com.example.aicodescreening.presentation.screens.SettingsScreen
import com.example.aicodescreening.presentation.screens.SkillDetailScreen
import com.example.aicodescreening.presentation.screens.SkillsScreen
import com.example.aicodescreening.presentation.screens.StructureScreen
import com.example.aicodescreening.presentation.theme.AICodeScreeningTheme
import com.example.aicodescreening.presentation.theme.Background

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AICodeScreeningTheme {
                AppRoot()
            }
        }
    }
}

@Composable
fun AppRoot(vm: AppViewModel = viewModel()) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }
    BackHandler(enabled = vm.canGoBack) { vm.back() }

    val screen = vm.currentScreen
    val analysis = vm.analysis
    val selectedTab = when (screen) {
        Screen.Result -> Tab.Analysis
        Screen.Places, is Screen.Detail, Screen.Structure -> Tab.Places
        Screen.Skills, is Screen.SkillDetail -> Tab.Analysis
        Screen.Questions -> Tab.Questions
        Screen.Settings -> if (analysis?.result != null) Tab.Settings else null
        else -> null
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Background)
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                ScreenContent(vm, screen)
            }
            if (selectedTab != null && analysis?.result != null) {
                BottomNavBar(selectedTab) { tab ->
                    if (tab == Tab.Places) vm.openPlaces() else vm.selectTab(tab)
                }
            }
        }
        SnackbarHost(
            snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 96.dp)
        )
    }
}

@Composable
private fun ScreenContent(vm: AppViewModel, screen: Screen) {
    val analysis = vm.analysis
    val back: () -> Unit = { vm.back() }
    // Системный диалог «Сохранить как» (Storage Access Framework): разрешения на память не нужны.
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) vm.exportPdf(uri)
    }
    when (screen) {
        Screen.Onboarding -> OnboardingScreen(onStart = vm::finishOnboarding)

        Screen.NewAnalysis -> NewAnalysisScreen(
            repositoryUrl = vm.repositoryUrl,
            onRepositoryUrlChange = vm::updateRepositoryUrl,
            settings = vm.settings,
            onSettingsChange = vm::updateSettings,
            problem = vm.startProblem,
            onBack = if (vm.canGoBack) back else null,
            onHistory = vm::openHistory,
            onStart = vm::startAnalysis
        )

        Screen.Progress -> if (analysis != null) {
            ProgressScreen(analysis, onBack = back, onCancel = vm::cancelAndReturn)
        }

        Screen.Result -> if (analysis?.result != null) {
            ResultScreen(
                analysis = analysis,
                onBack = vm::newAnalysis,
                onSearch = { vm.openPlaces(search = true) },
                onPlaces = { vm.openPlaces() },
                onComplexPlaces = { vm.openPlaces(PlacesFilter.COMPLEX) },
                onQuestions = { vm.selectTab(Tab.Questions) },
                onStructure = { vm.navigate(Screen.Structure) },
                onSkills = { vm.navigate(Screen.Skills) },
                onExportPdf = { pdfLauncher.launch(vm.pdfFileName()) },
                onNewAnalysis = vm::newAnalysis
            )
        }

        Screen.Places -> if (analysis?.result != null) {
            PlacesScreen(
                analysis = analysis,
                initialFilter = vm.placesFilter,
                startWithSearch = vm.placesSearch,
                onBack = back,
                onOpen = { vm.navigate(Screen.Detail(it.id)) }
            )
        }

        is Screen.Detail -> {
            val hotspot = analysis?.result?.hotspots?.firstOrNull { it.id == screen.hotspotId }
            if (analysis != null && hotspot != null) {
                DetailScreen(
                    analysis = analysis,
                    hotspot = hotspot,
                    onBack = back,
                    onOpenHotspot = { vm.navigate(Screen.Detail(it.id)) },
                    onCopied = vm::showMessage
                )
            }
        }

        Screen.Questions -> if (analysis?.result != null) {
            QuestionsScreen(
                analysis = analysis,
                notes = vm.notes,
                onNoteChange = vm::updateNote,
                onBack = back,
                onOpenHotspot = { vm.navigate(Screen.Detail(it)) },
                onCopied = vm::showMessage
            )
        }

        Screen.Structure -> if (analysis?.result != null) {
            StructureScreen(
                analysis = analysis,
                onBack = back,
                onOpenHotspot = { vm.navigate(Screen.Detail(it.id)) }
            )
        }

        Screen.Skills -> if (analysis?.result != null) {
            SkillsScreen(
                analysis = analysis,
                onBack = back,
                onOpenSkill = { vm.navigate(Screen.SkillDetail(it.id)) }
            )
        }

        is Screen.SkillDetail -> {
            val skill = analysis?.result?.skills?.firstOrNull { it.id == screen.skillId }
            if (analysis != null && skill != null) {
                SkillDetailScreen(analysis = analysis, skill = skill, onBack = back, onCopied = vm::showMessage)
            }
        }

        Screen.History -> HistoryScreen(
            items = vm.history,
            onBack = back,
            onOpen = vm::openFromHistory,
            onDelete = vm::deleteHistory
        )

        Screen.Settings -> SettingsScreen(
            settings = vm.settings,
            onSettingsChange = vm::updateSettings,
            onBack = if (vm.canGoBack) back else null,
            onSave = vm::saveSettings
        )
    }
}
