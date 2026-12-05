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
 * Необязательное уточнение отчёта. Движок анализа получает результат через этот интерфейс.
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
        val response = sendRequest(requestBody(request)) ?: return null
        val answer = readAnswer(response) ?: return null
        return parse(answer, request)
    }

    private fun requestBody(request: InsightRequest): JSONObject {
        val userMessage = JSONObject()
            .put("role", "user")
            .put("content", prompt(request))
        return JSONObject()
            .put("model", model)
            .put("max_tokens", 4000)
            .put("system", SYSTEM_PROMPT)
            .put("messages", JSONArray().put(userMessage))
    }

    private suspend fun sendRequest(body: JSONObject): String? =
        withContext(io) {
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
        }

    private fun readAnswer(response: String): String? {
        val content = JSONObject(response).optJSONArray("content") ?: return null
        for (index in 0 until content.length()) {
            val block = content.optJSONObject(index) ?: continue
            if (block.optString("type") == "text") return block.optString("text")
        }
        return null
    }

    private fun parse(answer: String, request: InsightRequest): InsightResult? {
        val start = answer.indexOf('{')
        val end = answer.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val json = runCatching { JSONObject(answer.substring(start, end + 1)) }.getOrNull() ?: return null

        val hotspotFiles = request.hotspots.associate { hotspot -> hotspot.id to hotspot.fileName }
        val explanations = json.optJSONObject("whyImportant")
        return InsightResult(
            summary = json.optString("summary").takeIf { it.isNotBlank() },
            levelFit = json.optString("levelFit").takeIf { it.isNotBlank() },
            strengths = json.readNonBlankStrings("strengths"),
            weaknesses = json.readNonBlankStrings("weaknesses"),
            questions = readQuestions(json.optJSONArray("questions"), hotspotFiles),
            whyImportant = explanations?.keys()?.asSequence()
                ?.associateWith { id -> explanations.optString(id) }.orEmpty()
        )
    }

    private fun readQuestions(questionArray: JSONArray?, hotspotFiles: Map<String, String>): List<Question> {
        if (questionArray == null) return emptyList()

        val questions = mutableListOf<Question>()
        for (index in 0 until questionArray.length()) {
            if (questions.size == MAX_QUESTIONS) break
            val item = questionArray.optJSONObject(index) ?: continue
            val text = item.optString("text")
            if (text.isBlank()) continue

            val hotspotId = item.optString("hotspotId").takeIf { id -> id in hotspotFiles }
            val fileName = if (hotspotId == null) item.optString("file") else hotspotFiles.getValue(hotspotId)
            val number = questions.size + 1
            questions += Question(
                id = "q$number",
                number = number,
                text = text,
                category = item.optString("category").ifBlank { "Архитектура" },
                file = fileName,
                hotspotId = hotspotId
            )
        }
        return questions
    }

    private fun JSONObject.readNonBlankStrings(key: String): List<String> {
        val values = optJSONArray(key) ?: return emptyList()
        return (0 until values.length()).map { index -> values.optString(index) }.filter { it.isNotBlank() }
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
        const val MAX_QUESTIONS = 24
        const val SYSTEM_PROMPT =
            "Ты помогаешь техническому интервьюеру подготовиться к собеседованию по реальному коду кандидата. " +
                "Пиши по-русски, кратко и конкретно, ссылаясь на файлы и функции из присланного кода. " +
                "Сформулируй 8–18 вопросов. Не делай вывод о том, написан ли код нейросетью, " +
                "и не принимай решение о найме — это делает человек."
    }
}
