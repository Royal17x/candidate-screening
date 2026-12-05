package com.example.aicodescreening.repositoryanalysis

import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.AnalysisSettings
import com.example.aicodescreening.model.AnalysisStatus
import com.example.aicodescreening.model.RepositoryInfo
import com.example.aicodescreening.model.Stage
import com.example.aicodescreening.model.StageState

/** Ключи этапов сохраняются в отчётах, как и их порядок. */
internal enum class AnalysisStep(
    val key: String,
    private val title: String,
    private val description: String
) {
    SNAPSHOT("clone", "Снимок коммита", "Зафиксируем коммит и скачаем код"),
    STRUCTURE("structure", "Анализ структуры", "Определим модули, зависимости и стек"),
    SKILLS("code", "Матрица навыков", "Сверим код с рубрикой роли"),
    HOTSPOTS("hotspots", "Поиск ключевых участков", "Сопоставим сложность и влияние"),
    QUESTIONS("questions", "Формирование вопросов", "Создадим сценарий технического интервью");

    fun toStage(state: StageState) = Stage(key, title, description, state)
}

internal fun runningAnalysis(
    owner: String,
    name: String,
    settings: AnalysisSettings,
    id: String = "pending",
    createdAt: String = "",
    progress: Int = 0
): Analysis = Analysis(
    id = id,
    status = AnalysisStatus.RUNNING,
    progress = progress,
    filesTotal = 0,
    filesProcessed = 0,
    elapsedSeconds = 0,
    repository = RepositoryInfo(owner, name, "https://github.com/$owner/$name", null, null),
    role = settings.role,
    level = settings.level,
    stages = AnalysisStep.entries.map { step ->
        step.toStage(if (step == AnalysisStep.SNAPSHOT) StageState.ACTIVE else StageState.PENDING)
    },
    liveInsight = null,
    error = null,
    result = null,
    createdAt = createdAt
)

internal fun Analysis.withStage(
    step: AnalysisStep,
    state: StageState,
    description: String? = null
): Analysis = copy(
    stages = stages.map { stage ->
        if (stage.key == step.key) {
            stage.copy(state = state, description = description ?: stage.description)
        } else {
            stage
        }
    }
)
