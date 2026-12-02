package com.aicodescreening.infrastructure.database

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.flywaydb.core.Flyway
import com.aicodescreening.application.session.SessionRepository
import com.aicodescreening.infrastructure.session.PostgresSessionRepository
import org.jetbrains.exposed.v1.jdbc.Database
import com.aicodescreening.application.session.ActiveSessionRepository
import com.aicodescreening.application.analysis.AnalysisRepository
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

    override fun close() {
        pool.close()
    }
}