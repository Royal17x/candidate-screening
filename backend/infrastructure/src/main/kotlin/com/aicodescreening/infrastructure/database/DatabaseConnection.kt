package com.aicodescreening.infrastructure.database

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.flywaydb.core.Flyway
import com.aicodescreening.application.session.SessionRepository
import com.aicodescreening.infrastructure.session.PostgresSessionRepository
import org.jetbrains.exposed.v1.jdbc.Database
import com.aicodescreening.application.session.ActiveSessionRepository
import com.aicodescreening.application.analysis.AnalysisRepository
import com.aicodescreening.application.analysis.AiAnalysisGateway
import com.aicodescreening.infrastructure.ai.OpenAiAnalysisGateway
import com.aicodescreening.infrastructure.ai.PostgresAiBudget
import com.aicodescreening.infrastructure.analysis.PostgresAnalysisRepository
import com.aicodescreening.application.analysis.AnalysisJobRepository
import com.aicodescreening.infrastructure.analysis.PostgresAnalysisJobRepository

class DatabaseConnection(
    config: DatabaseConfig
) : AutoCloseable {
    private val pool = HikariDataSource(
        HikariConfig().apply {
            jdbcUrl = config.jdbcUrl
            username = config.user
            password = config.password
            maximumPoolSize = 5
            connectionTimeout = 10_000
            validationTimeout = 5_000
            poolName = "screening"
            addDataSourceProperty("tcpKeepAlive", "true")
        }
    )

    private val database by lazy {
        Database.connect(pool)
    }

    fun migrate() {
        Flyway.configure()
            .dataSource(pool)
            .locations("classpath:db/migration")
            .load()
            .migrate()
    }

    fun sessionRepository(): SessionRepository {
        return PostgresSessionRepository(database)
    }

    fun activeSessionRepository(): ActiveSessionRepository {
        return PostgresSessionRepository(database)
    }

    fun analysisRepository(): AnalysisRepository {
        return PostgresAnalysisRepository(database)
    }

    fun analysisJobRepository(): AnalysisJobRepository {
        return PostgresAnalysisJobRepository(database)
    }

    fun aiAnalysisGateway(environment: Map<String, String> = System.getenv()): AiAnalysisGateway? {
        val key = environment["OPENAI_API_KEY"]?.takeIf { it.isNotBlank() } ?: return null
        val model = environment["OPENAI_MODEL"]?.takeIf { it.isNotBlank() } ?: return null
        val budget = environment["AI_DAILY_TOKEN_BUDGET"]?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        return OpenAiAnalysisGateway(key, model, PostgresAiBudget(pool, budget))
    }

    override fun close() {
        pool.close()
    }
}
