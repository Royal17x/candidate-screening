package com.example.aicodescreening.repositoryanalysis

import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.AnalysisSettings
import com.example.aicodescreening.model.RepositoryInfo

internal fun interface RepositoryAnalyzer {
    suspend fun analyze(
        owner: String,
        name: String,
        settings: AnalysisSettings,
        source: RepositoryInfo?,
        onUpdate: (Analysis) -> Unit
    ): Analysis
}
