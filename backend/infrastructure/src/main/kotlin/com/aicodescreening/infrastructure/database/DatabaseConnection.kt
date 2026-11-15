package com.aicodescreening.infrastructure.database

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.flywaydb.core.Flyway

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

    fun migrate() {
        Flyway.configure()
            .dataSource(pool)
            .locations("classpath:db/migration")
            .load()
            .migrate()
    }

    override fun close() {
        pool.close()
    }
}