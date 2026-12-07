package com.example.aicodescreening.repositoryanalysis

import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.AnalysisSettings

internal fun interface RepositoryAnalyzer {
    suspend fun analyze(
        owner: String,
        name: String,
        settings: AnalysisSettings,
        onUpdate: (Analysis) -> Unit
    ): Analysis
}
