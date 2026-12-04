package com.example.aicodescreening.repositoryanalysis

import com.example.aicodescreening.model.Hotspot
import com.example.aicodescreening.model.Level
import com.example.aicodescreening.model.Question
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Что передаётся языковой модели: только код выбранного репозитория и параметры роли. */
data class InsightRequest(
    val repository: String,
    val role: String,
    val level: Level,
    val technologies: List<String>,
    val readme: String?,
    val hotspots: List<Hotspot>,
    val draftSummary: String
)

data class InsightResult(
    val summary: String?,
    val levelFit: String?,
    val strengths: List<String>,
    val weaknesses: List<String>,
    val questions: List<Question>,
    val whyImportant: Map<String, String>
)

/**
 * Уточнение вывода языковой моделью. Провайдер не зафиксирован: чтобы сменить его,
 * достаточно новой реализации интерфейса (принципы O и D из SOLID).
 */
interface CodeAnalysisClient {
    val isEnabled: Boolean

    /** Возвращает null, если модель недоступна — тогда используется эвристический результат. */
    suspend fun enrich(request: InsightRequest): InsightResult?
}

/** Без ключа API анализ полностью выполняется эвристиками на устройстве. */
object HeuristicOnlyClient : CodeAnalysisClient {
    override val isEnabled: Boolean = false
    override suspend fun enrich(request: InsightRequest): InsightResult? = null
}

/**
 * Реализация на Anthropic Messages API (https://docs.anthropic.com/en/api/messages).
 * Ключ берётся из local.properties (llm.apiKey) через BuildConfig — только для прототипа:
 * ключ внутри APK можно извлечь, на этапе 2 вызов переедет на сервер.
 */
class AnthropicAnalysisClient(
    private val apiKey: String,
    private val model: String,
    private val io: CoroutineDispatcher
) : CodeAnalysisClient {
    override val isEnabled: Boolean = apiKey.isNotBlank()

    override suspend fun enrich(request: InsightRequest): InsightResult? {
        if (!isEnabled) return null
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 4000)
            .put("system", SYSTEM_PROMPT)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt(request))))

        val text = withContext(io) {
            val connection = (URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 90_000
                doOutput = true
                setRequestProperty("x-api-key", apiKey)
                setRequestProperty("anthropic-version", "2023-06-01")
                setRequestProperty("content-type", "application/json")
            }
            try {
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                if (connection.responseCode != 200) return@withContext null
                connection.inputStream.bufferedReader().use { it.readText() }
            } catch (e: IOException) {
                null
            } finally {
                connection.disconnect()
            }
        } ?: return null

        val content = JSONObject(text).optJSONArray("content") ?: return null
        val answer = (0 until content.length())
            .mapNotNull { content.optJSONObject(it) }
            .firstOrNull { it.optString("type") == "text" }
            ?.optString("text") ?: return null
        return parse(answer, request)
    }

    private fun parse(answer: String, request: InsightRequest): InsightResult? {
        val start = answer.indexOf('{')
        val end = answer.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val json = runCatching { JSONObject(answer.substring(start, end + 1)) }.getOrNull() ?: return null
        val files = request.hotspots.associate { it.id to it.fileName }

        val questionsJson = json.optJSONArray("questions") ?: JSONArray()
        val questions = (0 until questionsJson.length())
            .mapNotNull { questionsJson.optJSONObject(it) }
            .mapNotNull { q -> q.optString("text").takeIf { it.isNotBlank() }?.let { q to it } }
            .take(24)
            .mapIndexed { index, (q, questionText) ->
                val hotspotId = q.optString("hotspotId").takeIf { it in files }
                Question(
                    id = "q${index + 1}",
                    number = index + 1,
                    text = questionText,
                    category = q.optString("category").ifBlank { "Архитектура" },
                    file = hotspotId?.let { files[it] } ?: q.optString("file"),
                    hotspotId = hotspotId
                )
            }

        fun strings(key: String): List<String> {
            val array = json.optJSONArray(key) ?: return emptyList()
            return (0 until array.length()).map { array.optString(it) }.filter { it.isNotBlank() }
        }

        val why = json.optJSONObject("whyImportant")
        return InsightResult(
            summary = json.optString("summary").takeIf { it.isNotBlank() },
            levelFit = json.optString("levelFit").takeIf { it.isNotBlank() },
            strengths = strings("strengths"),
            weaknesses = strings("weaknesses"),
            questions = questions,
            whyImportant = why?.keys()?.asSequence()?.associateWith { why.optString(it) }.orEmpty()
        )
    }

    private fun prompt(request: InsightRequest): String = buildString {
        appendLine("Репозиторий: ${request.repository}")
        appendLine("Должность: ${request.role}")
        appendLine("Уровень кандидата: ${request.level.title}")
        appendLine("Стек: ${request.technologies.joinToString().ifBlank { "не определён" }}")
        appendLine("Черновой вывод: ${request.draftSummary}")
        request.readme?.let { appendLine("README (фрагмент):\n${it.take(3000)}") }
        appendLine()
        appendLine("Ключевые участки кода:")
        request.hotspots.forEach { hotspot ->
            appendLine("--- ${hotspot.id}: ${hotspot.title} (${hotspot.path}, строки ${hotspot.startLine}–${hotspot.endLine})")
            hotspot.code.forEach { appendLine("${it.number}: ${it.text}") }
        }
        appendLine()
        append(
            "Ответь строго JSON: {\"summary\": \"2–3 предложения\", " +
                "\"levelFit\": \"Соответствие уровню ${request.level.title}: высокое | частичное | низкое\", " +
                "\"strengths\": [\"...\"], \"weaknesses\": [\"...\"], " +
                "\"questions\": [{\"text\": \"...\", \"category\": \"...\", \"hotspotId\": \"h1\"}], " +
                "\"whyImportant\": {\"h1\": \"...\"}}"
        )
    }

    private companion object {
        const val SYSTEM_PROMPT =
            "Ты помогаешь техническому интервьюеру подготовиться к собеседованию по реальному коду кандидата. " +
                "Пиши по-русски, кратко и конкретно, ссылаясь на файлы и функции из присланного кода. " +
                "Сформулируй 8–18 вопросов. Не делай вывод о том, написан ли код нейросетью, " +
                "и не принимай решение о найме — это делает человек."
    }
}
