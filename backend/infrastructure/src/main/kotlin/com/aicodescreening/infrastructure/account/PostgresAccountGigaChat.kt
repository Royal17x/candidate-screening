package com.aicodescreening.infrastructure.account

import com.aicodescreening.application.account.AccountException
import com.aicodescreening.application.account.AccountGigaChat
import com.aicodescreening.application.account.PersonalGigaChatStatus
import com.aicodescreening.application.analysis.GigaChatGateway
import com.aicodescreening.infrastructure.ai.GigaChatAnalysisGateway
import java.net.http.HttpClient
import java.security.SecureRandom
import java.sql.Connection
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.sql.DataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class PostgresAccountGigaChat(
    private val pool: DataSource,
    encryptionKey: ByteArray,
    private val http: HttpClient,
    private val model: String
) : AccountGigaChat {
    private val encryption = SecretKeySpec(encryptionKey, "AES")
    private val random = SecureRandom()

    override suspend fun status(accountId: UUID): PersonalGigaChatStatus = query { connection ->
        connection.prepareStatement("SELECT scope, used_tokens FROM account_gigachat WHERE account_id = ?").use { sql ->
            sql.setObject(1, accountId)
            sql.executeQuery().use { rows ->
                if (rows.next()) PersonalGigaChatStatus(rows.getString(1), rows.getLong(2))
                else PersonalGigaChatStatus()
            }
        }
    }

    override suspend fun connect(accountId: UUID, key: String, scope: String): PersonalGigaChatStatus {
        val normalized = key.trim()
        if (scope !in SCOPES || !KEY.matches(normalized)) {
            throw AccountException("INVALID_GIGACHAT_KEY", "Введите ключ авторизации из Сбер Studio и выберите тип доступа.")
        }
        gateway(normalized, scope).checkConnection()
        val nonce = ByteArray(12).also(random::nextBytes)
        val encrypted = nonce + cipher(Cipher.ENCRYPT_MODE, nonce, accountId).doFinal(normalized.encodeToByteArray())
        query { connection ->
            connection.prepareStatement(
                """INSERT INTO account_gigachat (account_id, secret, scope) VALUES (?, ?, ?)
                   ON CONFLICT (account_id) DO UPDATE SET secret = EXCLUDED.secret, scope = EXCLUDED.scope"""
            ).use { sql ->
                sql.setObject(1, accountId)
                sql.setBytes(2, encrypted)
                sql.setString(3, scope)
                sql.executeUpdate()
            }
        }
        return status(accountId)
    }

    override suspend fun disconnect(accountId: UUID): Unit = query { connection ->
        connection.prepareStatement("DELETE FROM account_gigachat WHERE account_id = ?").use { sql ->
            sql.setObject(1, accountId)
            sql.executeUpdate()
        }
    }

    override suspend fun gatewayForSession(sessionId: UUID): GigaChatGateway? = query { connection ->
        connection.prepareStatement(
            """SELECT g.account_id, g.secret, g.scope FROM account_gigachat g
               JOIN sessions s ON s.account_id = g.account_id WHERE s.id = ? AND NOT s.revoked"""
        ).use { sql ->
            sql.setObject(1, sessionId)
            sql.executeQuery().use { rows ->
                if (!rows.next()) return@query null
                val accountId = rows.getObject(1, UUID::class.java)
                val secret = rows.getBytes(2)
                val nonce = secret.copyOfRange(0, 12)
                val key = cipher(Cipher.DECRYPT_MODE, nonce, accountId).doFinal(secret, 12, secret.size - 12).decodeToString()
                gateway(key, rows.getString(3)) { used -> recordUsage(accountId, secret, used) }
            }
        }
    }

    private suspend fun recordUsage(accountId: UUID, secret: ByteArray, used: Long): Unit = query { connection ->
        connection.prepareStatement(
            "UPDATE account_gigachat SET used_tokens = used_tokens + ? WHERE account_id = ? AND secret = ?"
        ).use { sql ->
            sql.setLong(1, used)
            sql.setObject(2, accountId)
            sql.setBytes(3, secret)
            sql.executeUpdate()
        }
    }

    private fun gateway(key: String, scope: String, usage: suspend (Long) -> Unit = {}) =
        GigaChatAnalysisGateway(key, scope, model, { true }, http, recordUsage = usage)

    private fun cipher(mode: Int, nonce: ByteArray, accountId: UUID) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, encryption, GCMParameterSpec(128, nonce))
        updateAAD(accountId.toString().encodeToByteArray())
    }

    private suspend fun <T> query(action: (Connection) -> T): T = withContext(Dispatchers.IO) {
        pool.connection.use(action)
    }

    companion object {
        private val SCOPES = setOf("GIGACHAT_API_PERS", "GIGACHAT_API_B2B", "GIGACHAT_API_CORP")
        private val KEY = Regex("[A-Za-z0-9+/=_-]{16,512}")
    }
}
