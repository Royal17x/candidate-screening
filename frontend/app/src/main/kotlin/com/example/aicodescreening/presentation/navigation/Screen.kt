package com.example.aicodescreening.presentation.navigation

sealed interface Screen {
    data object Onboarding : Screen
    data object NewAnalysis : Screen
    data object Account : Screen
    data object AccountGigaChat : Screen
    data object About : Screen
    data object Privacy : Screen
    data object Terms : Screen
    data object Progress : Screen
    data object Result : Screen
    data object Places : Screen
    data class Detail(val hotspotId: String) : Screen
    data class RelationshipSource(val hotspotId: String, val target: Boolean) : Screen
    data object Questions : Screen
    data object Structure : Screen
    data object Settings : Screen
    data object GigaChat : Screen
    data object Skills : Screen
    data class SkillDetail(val skillId: String) : Screen
    data object History : Screen
}

enum class Tab { Analysis, Places, Questions, Settings }

internal fun Screen.selectedTab(): Tab? = when (this) {
    Screen.Result, Screen.Skills, is Screen.SkillDetail -> Tab.Analysis
    Screen.Places, is Screen.Detail, is Screen.RelationshipSource, Screen.Structure -> Tab.Places
    Screen.Questions -> Tab.Questions
    Screen.Settings, Screen.GigaChat -> Tab.Settings
    else -> null
}
