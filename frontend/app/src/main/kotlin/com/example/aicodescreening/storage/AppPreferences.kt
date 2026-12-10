package com.example.aicodescreening.storage

import android.content.Context
import androidx.core.content.edit
import com.example.aicodescreening.model.AnalysisFactors
import com.example.aicodescreening.model.AnalysisSettings
import com.example.aicodescreening.model.Level
import com.example.aicodescreening.model.Roles
import com.example.aicodescreening.model.ThemeMode

/** Локальные настройки: пройден ли онбординг, последняя ссылка и параметры анализа. */
class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("ai_code_screening", Context.MODE_PRIVATE)

    var onboardingDone: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING, false)
        set(value) = prefs.edit { putBoolean(KEY_ONBOARDING, value) }

    var lastRepositoryUrl: String
        get() = prefs.getString(KEY_REPO, "").orEmpty()
        set(value) = prefs.edit { putString(KEY_REPO, value) }

    var themeMode: ThemeMode
        get() {
            val saved = prefs.getString(KEY_THEME, null)
            return ThemeMode.entries.firstOrNull { it.name == saved } ?: ThemeMode.SYSTEM
        }
        set(value) = prefs.edit { putString(KEY_THEME, value.name) }

    var useGigaChat: Boolean
        get() = prefs.getBoolean("use_gigachat_v2", false)
        set(value) = prefs.edit { putBoolean("use_gigachat_v2", value) }

    var settings: AnalysisSettings
        get() = AnalysisSettings(
            role = Roles.fromSavedTitle(prefs.getString("role", null)),
            level = Level.entries.firstOrNull { it.name == prefs.getString("level", null) } ?: Level.MIDDLE,
            analyzeReadme = prefs.getBoolean("readme", true),
            useGigaChat = useGigaChat,
            factors = AnalysisFactors(
                structure = prefs.getBoolean("f_structure", true),
                technologies = prefs.getBoolean("f_tech", true),
                roleHotspots = prefs.getBoolean("f_hotspots", true)
            ),
            useKotlinServer = prefs.getBoolean("use_kotlin_server", false)
        )
        set(value) = prefs.edit {
            putString("role", value.role)
            putString("level", value.level.name)
            putBoolean("readme", value.analyzeReadme)
            putBoolean("f_structure", value.factors.structure)
            putBoolean("f_tech", value.factors.technologies)
            putBoolean("f_hotspots", value.factors.roleHotspots)
            putBoolean("use_kotlin_server", value.useKotlinServer)
            putBoolean("use_gigachat_v2", value.useGigaChat)
        }

    private companion object {
        const val KEY_ONBOARDING = "onboarding_done"
        const val KEY_REPO = "last_repository"
        const val KEY_THEME = "theme_mode"
    }
}
