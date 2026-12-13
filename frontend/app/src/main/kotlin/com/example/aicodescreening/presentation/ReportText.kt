package com.example.aicodescreening.presentation

internal fun placesWord(count: Int): String =
    pluralForm(count, one = "участок", few = "участка", many = "участков")

internal fun questionsWord(count: Int): String =
    pluralForm(count, one = "вопрос", few = "вопроса", many = "вопросов")

internal fun roleDirection(role: String): String {
    val withoutHyphenatedSuffix = role.substringBefore("-разработчик")
    val direction = withoutHyphenatedSuffix.substringBefore(" разработчик").trim()
    return direction.ifBlank { role }
}

private fun pluralForm(count: Int, one: String, few: String, many: String): String {
    val lastTwoDigits = count % 100
    val lastDigit = count % 10
    return when {
        lastTwoDigits in 11..14 -> many
        lastDigit == 1 -> one
        lastDigit in 2..4 -> few
        else -> many
    }
}
