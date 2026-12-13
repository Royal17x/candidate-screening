package com.example.aicodescreening.backend

import com.example.aicodescreening.storage.HistoryItem
import com.example.aicodescreening.storage.HistoryRecord

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal class BackendFailure(
    message: String,
    val httpStatus: Int? = null,
    val errorCode: String? = null
) : Exception(message)

/** HTTP-контракт Ktor. Все операции с сетью выполняются вне главного потока. */
internal class BackendApi(private val baseUrl: String) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun createSession(): BackendSession = request("POST", "/v1/sessions")

    suspend fun login(email: String, password: String): AccountLogin =
        request("POST", "/v1/accounts/login", body = json.encodeToString(AccountLoginRequest(email, password)))

    suspend fun register(email: String, password: String, name: String): AccountLogin =
        request("POST", "/v1/accounts", body = json.encodeToString(AccountRegistration(email, password, name, "2026-12-11")))

    suspend fun resetPassword(email: String, code: String, password: String): AccountRecoveryResponse =
        request("POST", "/v1/accounts/recover", body = json.encodeToString(AccountPasswordReset(email, code, password)))

    suspend fun profile(session: BackendSession): AccountProfile = request("GET", "/v1/account", session)

    suspend fun updateProfile(session: BackendSession, name: String, avatar: String, photo: String?): AccountProfile =
        request("PUT", "/v1/account", session, json.encodeToString(AccountProfileUpdate(name, avatar, photo)))

    suspend fun changePassword(session: BackendSession, current: String, replacement: String) {
        request<Unit>("PUT", "/v1/account/password", session, json.encodeToString(AccountPasswordChange(current, replacement)))
    }

    suspend fun deleteAccount(session: BackendSession, password: String) {
        request<Unit>("DELETE", "/v1/account", session, json.encodeToString(AccountPasswordConfirmation(password)))
    }

    suspend fun logout(session: BackendSession) {
        request<Unit>("POST", "/v1/account/logout", session)
    }

    suspend fun history(session: BackendSession): List<HistoryItem> = request("GET", "/v1/account/history", session)

    suspend fun historyRecord(session: BackendSession, id: String): HistoryRecord =
        request("GET", historyPath(id), session)

    suspend fun saveHistory(session: BackendSession, item: HistoryItem, record: HistoryRecord) {
        request<Unit>("PUT", historyPath(item.id), session, json.encodeToString(AccountHistoryUpload(item, record)))
    }

    suspend fun deleteHistory(session: BackendSession, id: String) {
        request<Unit>("DELETE", historyPath(id), session)
    }

    suspend fun personalGigaChat(session: BackendSession): PersonalGigaChatResponse =
        request("GET", "/v1/account/gigachat", session)

    suspend fun gigaChatBalance(session: BackendSession): GigaChatBalanceResponse =
        request("GET", "/v1/account/gigachat/balance", session, readTimeoutMillis = 25_000)

    suspend fun updateGigaChatBudget(session: BackendSession, tokens: Long): PersonalGigaChatResponse =
        request("PUT", "/v1/account/gigachat/budget", session, json.encodeToString(GigaChatBudgetRequest(tokens)))

    suspend fun connectGigaChat(session: BackendSession, key: String, scope: String): PersonalGigaChatResponse =
        request("PUT", "/v1/account/gigachat", session, json.encodeToString(GigaChatKeyRequest(key, scope)), readTimeoutMillis = 35_000)

    suspend fun disconnectGigaChat(session: BackendSession) {
        request<Unit>("DELETE", "/v1/account/gigachat", session)
    }

    private fun historyPath(id: String) = "/v1/account/history/${URLEncoder.encode(id, "UTF-8")}"

    suspend fun checkGigaChat(session: BackendSession): BackendGigaChatStatus =
        request("POST", "/v1/ai/gigachat/check", session, readTimeoutMillis = 35_000)

    suspend fun startAnalysis(
        session: BackendSession,
        key: UUID,
        analysis: CreateBackendAnalysis
    ): BackendAnalysisCreated = request(
        method = "POST",
        path = "/v1/analyses",
        session = session,
        body = json.encodeToString(analysis),
        idempotencyKey = key
    )

    suspend fun status(session: BackendSession, id: UUID): BackendAnalysisStatus =
        request("GET", "/v1/analyses/$id", session)

    suspend fun report(session: BackendSession, id: UUID): BackendAnalysisReport =
        request("GET", "/v1/analyses/$id/report", session)

    suspend fun tree(session: BackendSession, id: UUID, cursor: String?): BackendAnalysisTree {
        val page = cursor?.let { "&cursor=${URLEncoder.encode(it, "UTF-8")}" }.orEmpty()
        return request("GET", "/v1/analyses/$id/tree?limit=500$page", session)
    }

    suspend fun cancel(session: BackendSession, id: UUID) {
        request<BackendAnalysisStatus>("POST", "/v1/analyses/$id/cancel", session)
    }

    private suspend inline fun <reified Response> request(
        method: String,
        path: String,
        session: BackendSession? = null,
        body: String? = null,
        idempotencyKey: UUID? = null,
        readTimeoutMillis: Int = 10_000
    ): Response = withContext(Dispatchers.IO) {
        try {
            val response = exchange(method, path, session, body, idempotencyKey, readTimeoutMillis)
            json.decodeFromString<Response>(response)
        } catch (_: IOException) {
            throw BackendFailure(
                "Не удалось связаться с сервером анализа. Проверьте подключение и адрес сервера.",
                errorCode = "NETWORK_ERROR"
            )
        } catch (_: SerializationException) {
            throw BackendFailure("Сервер анализа вернул ответ в неподдерживаемом формате.")
        }
    }

    private fun exchange(
        method: String,
        path: String,
        session: BackendSession?,
        body: String?,
        idempotencyKey: UUID?,
        readTimeoutMillis: Int
    ): String {
        val connection = URL(baseUrl + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5_000
            connection.readTimeout = readTimeoutMillis
            connection.setRequestProperty("Accept", "application/json")
            session?.let { connection.setRequestProperty("Authorization", "Bearer ${it.sessionToken}") }
            idempotencyKey?.let { connection.setRequestProperty("Idempotency-Key", it.toString()) }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }

            val status = connection.responseCode
            if (status !in 200..299) {
                val errorBody = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                throw responseError(status, errorBody)
            }
            if (status == HttpURLConnection.HTTP_NO_CONTENT) return "{}"
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun responseError(status: Int, body: String?): BackendFailure {
        val error = body?.let { response ->
            try {
                json.decodeFromString<BackendError>(response)
            } catch (_: SerializationException) {
                null
            }
        }
        val message = error?.fieldErrors?.firstOrNull()?.message ?: error?.message
        return BackendFailure(message ?: "Сервер анализа вернул ошибку HTTP $status.", status, error?.code)
    }
}
