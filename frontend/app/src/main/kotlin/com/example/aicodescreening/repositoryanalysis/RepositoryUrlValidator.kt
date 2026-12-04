package com.example.aicodescreening.repositoryanalysis

/**
 * Быстрая проверка ссылки до запроса к серверу (сервер проверяет ещё раз).
 * Возвращает текст ошибки или null, если ссылка похожа на GitHub-репозиторий.
 */
object RepositoryUrlValidator {
    const val EXAMPLE = "github.com/owner/repository"

    private val pattern = Regex(
        "^(?:(?:https?://)?(?:www\\.)?github\\.com/|git@github\\.com:)" +
            "([A-Za-z0-9](?:[A-Za-z0-9-]{0,38}))/([A-Za-z0-9_.-]{1,100}?)(?:\\.git)?(?:[/?#].*)?$",
        RegexOption.IGNORE_CASE
    )

    fun validate(url: String): String? {
        val value = url.trim()
        return when {
            value.isEmpty() -> "Укажите ссылку на репозиторий"
            !value.contains("github.com", ignoreCase = true) -> "Поддерживаются только репозитории GitHub"
            !pattern.matches(value) -> "Неверная ссылка. Пример: $EXAMPLE"
            else -> null
        }
    }

    /** Владелец и имя репозитория из ссылки или null, если ссылка неверная. */
    fun parse(url: String): Pair<String, String>? =
        pattern.matchEntire(url.trim())?.let { it.groupValues[1] to it.groupValues[2] }

    /** «shop-dashboard» из «github.com/alexdev/shop-dashboard». */
    fun repositoryName(url: String): String? =
        pattern.matchEntire(url.trim())?.groupValues?.getOrNull(2)
}
