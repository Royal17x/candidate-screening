package com.example.aicodescreening.presentation.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.aicodescreening.BuildConfig
import com.example.aicodescreening.presentation.AppViewModel
import com.example.aicodescreening.presentation.components.BottomNavBar
import com.example.aicodescreening.presentation.screens.AboutScreen
import com.example.aicodescreening.presentation.screens.AccountScreen
import com.example.aicodescreening.presentation.screens.PersonalGigaChatScreen
import com.example.aicodescreening.presentation.screens.DetailScreen
import com.example.aicodescreening.presentation.screens.GigaChatScreen
import com.example.aicodescreening.presentation.screens.HistoryScreen
import com.example.aicodescreening.presentation.screens.InterviewSummaryScreen
import com.example.aicodescreening.presentation.screens.NewAnalysisScreen
import com.example.aicodescreening.presentation.screens.OnboardingScreen
import com.example.aicodescreening.presentation.screens.PlacesFilter
import com.example.aicodescreening.presentation.screens.PlacesScreen
import com.example.aicodescreening.presentation.screens.ProgressScreen
import com.example.aicodescreening.presentation.screens.PrivacyScreen
import com.example.aicodescreening.presentation.screens.QuestionsScreen
import com.example.aicodescreening.presentation.screens.RelationshipSourceScreen
import com.example.aicodescreening.presentation.screens.ResultScreen
import com.example.aicodescreening.presentation.screens.SettingsScreen
import com.example.aicodescreening.presentation.screens.SkillDetailScreen
import com.example.aicodescreening.presentation.screens.SkillsScreen
import com.example.aicodescreening.presentation.screens.TermsScreen
import com.example.aicodescreening.presentation.screens.StructureScreen
import com.example.aicodescreening.presentation.screens.PracticeScreen
import com.example.aicodescreening.presentation.theme.Background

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
    val selectedTab = screen.selectedTab()?.takeIf { vm.showReportTabs && vm.analysis?.result != null }

    Box(
        Modifier
            .fillMaxSize()
            .background(Background)
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                ScreenContent(vm, screen)
            }
            if (selectedTab != null) {
                BottomNavBar(selectedTab, onSelect = vm::selectBottomTab)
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
    val practiceState = key(analysis?.id) { rememberSaveableStateHolder() }
    val back: () -> Unit = { vm.back() }
    // Системный диалог «Сохранить как» (Storage Access Framework): разрешения на память не нужны.
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) vm.exportPdf(uri)
    }
    when (screen) {
        Screen.Onboarding -> OnboardingScreen(onStart = vm::startOnboardingAccount)

        Screen.NewAnalysis -> NewAnalysisScreen(
            repositoryUrl = vm.repositoryUrl,
            onRepositoryUrlChange = vm::updateRepositoryUrl,
            settings = vm.settings,
            onSettingsChange = vm::updateSettings,
            problem = vm.startProblem,
            onBack = if (vm.canGoBack) back else null,
            onHistory = vm::openHistory,
            onInformation = { vm.navigate(Screen.About) },
            onStart = rememberServerAction(vm, Screen.NewAnalysis, vm::startAnalysis),
            onSettings = { vm.navigate(Screen.Settings) },
            onAccount = vm.account?.let { rememberServerAction(vm, Screen.NewAnalysis, vm::openAccount) }
        )

        Screen.Account -> vm.account?.let { account ->
            if (vm.isFirstRunAccount) {
                LaunchedEffect(account.profile, account.recoveryCode) {
                    if (account.profile != null && account.recoveryCode == null) vm.finishOnboarding()
                }
            }
            AccountScreen(
                account,
                back,
                onGuest = if (vm.isFirstRunAccount) vm::finishOnboarding else back,
                onTerms = { vm.navigate(Screen.Terms) },
                onPrivacy = { vm.navigate(Screen.Privacy) }
            ) {
                account.loadGigaChat()
                vm.navigate(Screen.AccountGigaChat)
            }
        }

        Screen.AccountGigaChat -> vm.account?.let { account ->
            PersonalGigaChatScreen(account, back) { vm.navigate(Screen.GigaChat) }
        }

        Screen.About -> AboutScreen(
            onPrivacy = { vm.navigate(Screen.Privacy) },
            onTerms = { vm.navigate(Screen.Terms) },
            onBack = back
        )

        Screen.Privacy -> PrivacyScreen(onBack = back)

        Screen.Terms -> TermsScreen(onBack = back)

        Screen.Progress -> if (analysis != null) {
            ProgressScreen(analysis, onBack = back, onCancel = vm::cancelAndReturn, startedAt = vm.analysisStartedAt)
        }

        Screen.Result -> if (analysis?.result != null) {
            ResultScreen(
                analysis = analysis,
                onBack = vm::newAnalysis,
                onSearch = { vm.openPlaces(search = true) },
                onPlaces = { vm.openPlaces() },
                onComplexPlaces = { vm.openPlaces(PlacesFilter.COMPLEX) },
                onQuestions = { vm.selectTab(Tab.Questions) },
                onPractice = { vm.navigate(Screen.Practice) },
                onStructure = { vm.navigate(Screen.Structure) },
                onSkills = { vm.navigate(Screen.Skills) },
                onExportPdf = { pdfLauncher.launch(vm.pdfFileName()) },
                onNewAnalysis = vm::newAnalysis
            )
        }

        Screen.Practice -> if (analysis?.result != null) {
            practiceState.SaveableStateProvider(Screen.Practice.toString()) {
                PracticeScreen(
                    result = analysis.result,
                    onBack = back,
                    onOpenSource = { vm.navigate(Screen.RelationshipSource(it.id, target = false)) }
                )
            }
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
                    onCopied = vm::showMessage,
                    onOpenRelationshipSource = { target -> vm.navigate(Screen.RelationshipSource(hotspot.id, target)) }
                )
            }
        }

        is Screen.RelationshipSource -> {
            val hotspot = analysis?.result?.hotspots?.firstOrNull { it.id == screen.hotspotId }
            val fragment = if (screen.target) hotspot?.targetFragment else hotspot?.sourceFragment
            if (analysis != null && fragment != null) {
                RelationshipSourceScreen(analysis.repository, fragment, screen.target, back, vm::showMessage)
            }
        }

        Screen.Questions -> if (analysis?.result != null) {
            QuestionsScreen(
                analysis = analysis,
                notes = vm.notes,
                onNoteChange = vm::updateNote,
                onBack = back,
                onOpenHotspot = { vm.navigate(Screen.Detail(it)) },
                onCopied = vm::showMessage,
                onSummary = { vm.navigate(Screen.InterviewSummary) }
            )
        }

        Screen.InterviewSummary -> if (analysis?.result != null) {
            InterviewSummaryScreen(
                analysis = analysis,
                notes = vm.notes,
                review = vm.interview,
                onBack = back,
                onSave = { review ->
                    vm.updateInterview(review)
                    back()
                }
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
            onOpen = { vm.openFromHistory(it) },
            onAnswers = { vm.openFromHistory(it, showAnswers = true) },
            onDelete = vm::deleteHistory,
            onRepeat = vm::repeatFromHistory,
            synced = vm.account?.session != null
        )

        Screen.Settings -> SettingsScreen(
            settings = vm.settings,
            onSettingsChange = vm::updateSettings,
            themeMode = vm.themeMode,
            onThemeChange = vm::updateThemeMode,
            onBack = if (vm.canGoBack) back else null,
            onSave = vm::saveSettings,
            onGigaChat = if (vm.hasServer) ({ vm.navigate(Screen.GigaChat) }) else null,
            recalculateReport = vm.willRecalculateReport
        )

        Screen.GigaChat -> GigaChatScreen(
            status = vm.gigaChatStatus,
            checking = vm.isCheckingGigaChat,
            enabled = vm.settings.useGigaChat,
            onEnabledChange = vm::setGigaChatEnabled,
            onCheck = rememberServerAction(vm, Screen.GigaChat, vm::checkGigaChat),
            onBack = back
        )
    }
}

@Composable
private fun rememberServerAction(vm: AppViewModel, screen: Screen, action: () -> Unit): () -> Unit {
    if (Build.VERSION.SDK_INT < 37 || !BuildConfig.BACKEND_URL.startsWith("http://")) {
        return action
    }

    val context = LocalContext.current
    val permission = Manifest.permission.ACCESS_LOCAL_NETWORK
    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && vm.currentScreen == screen) {
            action()
        } else if (!granted) {
            vm.showMessage("Разрешите доступ к локальной сети для подключения к серверу.")
        }
    }

    return {
        val serverAction = screen != Screen.NewAnalysis || vm.settings.requestsKotlinServer
        if (!serverAction || ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
            action()
        } else {
            requestPermission.launch(permission)
        }
    }
}
