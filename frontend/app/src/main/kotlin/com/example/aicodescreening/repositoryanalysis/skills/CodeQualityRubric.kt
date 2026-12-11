package com.example.aicodescreening.repositoryanalysis.skills

import com.example.aicodescreening.model.Evidence
import com.example.aicodescreening.model.Level

/** Наблюдаемые признаки качества для всех ролей. Источники и границы проверки описаны в README. */
internal object CodeQualityRubric {
    const val VERSION = "quality-1.0"

    private const val DEPENDENCY_TYPE = """\w*(?:Repository|Service|UseCase|Gateway|Port|DataSource|Client|Adapter)"""

    val skills = listOf(
        SkillRule(
            id = "architecture",
            title = "Архитектура",
            description = "Границы ответственности и передача зависимостей между частями приложения.",
            criteria = listOf(
                Criterion(
                    "Контракт между компонентами",
                    anyOf(
                        """\b(?:interface|protocol|trait)\s+$DEPENDENCY_TYPE\b""",
                        """\bclass\s+\w+\s*\(\s*Protocol\s*\)""",
                        """\btype\s+\w+\s+interface\s*\{"""
                    ),
                    "Найден отдельный контракт компонента. Стоит проверить, что входит в его ответственность.",
                    "Где в {file} проходит граница ответственности и что изменится при замене реализации?"
                ),
                Criterion(
                    "Передача зависимости снаружи",
                    anyOf(
                        """\b(?:val|var)\s+\w+\s*:\s*(?:$DEPENDENCY_TYPE|\w*Api)\b""",
                        """@(?:Inject|Autowired|Binds|Provides)\b""",
                        """\b(?:Depends|inject)\s*\(\s*\w""",
                        """\b(?:constructor|__init__|init)\s*\([^)]{0,180}\b$DEPENDENCY_TYPE\b"""
                    ),
                    "Найдена явная передача или сборка зависимости.",
                    "Как зависимость из {file} подменяется в тесте и кто отвечает за её создание?"
                )
            ),
            fallbackQuestion = "Покажите на примере из проекта, как разделена ответственность и как можно подменить внешнюю зависимость."
        ),
        SkillRule(
            id = "errors",
            title = "Обработка ошибок",
            description = "Явное представление сбоя и предусмотренная реакция на него.",
            criteria = listOf(
                Criterion(
                    "Явный результат сбоя",
                    anyOf(
                        """\b(?:Result|Either|ApiResult|Outcome)\s*<""",
                        """\bResult\.(?:failure|err)\s*\(|\b(?:Err|ProblemDetails)\s*\(""",
                        """\b\w*State\.(?:Error|Failed)\b"""
                    ),
                    "Сбой можно отличить от успешного результата по типу или состоянию.",
                    "Как вызывающий код {file} отличает сбой от успешного результата и получает причину ошибки?"
                ),
                Criterion(
                    "Предусмотрена реакция на сбой",
                    anyOf(
                        """\b(?:getOrElse|recoverCatching|recoverWith|onErrorResume|catchError)\s*[({]""",
                        """\.\s*(?:recover|onFailure)\s*[({]""",
                        """\b(?:logger|log)\.(?:exception|error)\s*\(""",
                        """\b(?:badRequest|notFound|unprocessableEntity)\s*\(""",
                        """\braise\b[^{}]{0,100}\bfrom\s+\w+"""
                    ),
                    "Найдена ветка восстановления, диагностическое сообщение или явный ответ об ошибке.",
                    "Что получит пользователь при сбое в {file} и как сохранить причину для диагностики?"
                )
            ),
            fallbackQuestion = "Покажите, как проект передаёт ошибку от места сбоя до вызывающего кода или пользователя."
        ),
        SkillRule(
            id = "testing",
            title = "Тесты",
            description = "Проверки ожидаемого поведения и негативных сценариев.",
            criteria = listOf(
                Criterion(
                    "Проверяется результат выполнения",
                    anyOf(
                        """\b(?:assertEquals|assertNotEquals|assertEqual|assertThat|assertIs|assertNotNull|assertArrayEquals|XCTAssertEqual|XCTAssertNotNil)\s*[(<]""",
                        """\bassert(?:True|False)\s*\(\s*(?!(?:true|false)\s*\))\S""",
                        """\bassert\s+\w[^\n]{0,160}(?:==|!=|\bis\b|\bin\b)""",
                        """\)\s*\.(?:toBe|toEqual|toStrictEqual|toMatchObject|toHaveTextContent|toHaveBeenCalledWith)\s*\(""",
                        """\b(?:assert|require)\.(?:Equal|NotEqual|NoError|Contains)\s*\("""
                    ),
                    "Тест содержит проверку результата, состояния или взаимодействия.",
                    "Какой дефект в поведении вызовет падение этой проверки в {file}?",
                    testsOnly = true
                ),
                Criterion(
                    "Проверяется ошибка или отказ",
                    anyOf(
                        """\b(?:assertThrows|assertFailsWith|assertRaises|assertRaisesRegex|XCTAssertThrowsError|toThrow|assertRejects)\s*[(<]""",
                        """\bpytest\.raises\s*\(|\.\s*rejects\s*\.\s*\w+""",
                        """\b(?:assert|require)\.Error(?:Is|As)?\s*\("""
                    ),
                    "Тест явно проверяет ожидаемую ошибку или отклонение операции.",
                    "Какой отказ проверяется в {file} и какие граничные случаи ещё стоит проверить?",
                    testsOnly = true
                )
            ),
            fallbackQuestion = "Какими тестами вы бы проверили основное поведение, сбой зависимости и граничное значение?"
        )
    )

    private val interviewQuestions = mapOf(
        "architecture" to mapOf(
            Level.JUNIOR to "За что отвечает этот компонент? Проведите один запрос или действие пользователя через код.",
            Level.MIDDLE to "Какие части кода придётся изменить при замене зависимости? Что в предложенном решении упростит эту замену?",
            Level.SENIOR to "Предложите две границы ответственности для этого сценария. Что выиграет и потеряет команда при каждом варианте? Как проверите переход?"
        ),
        "errors" to mapOf(
            Level.JUNIOR to "Что произойдёт при ошибке в этом сценарии? Какой результат увидит вызывающий код или пользователь?",
            Level.MIDDLE to "Внешняя зависимость не ответила вовремя. Как отличите временный сбой от постоянного и как проверите, что повтор безопасен?",
            Level.SENIOR to "Операция частично выполнилась, но ответ потерялся. Какие гарантии нужны для повторного запроса и как проверите восстановление без дублирования?"
        ),
        "testing" to mapOf(
            Level.JUNIOR to "Назовите входные данные и ожидаемый результат одной проверки. При каком дефекте она должна упасть?",
            Level.MIDDLE to "Какую границу входных данных и какой сбой зависимости стоит проверить? Что подмените и на какой результат сделаете проверку?",
            Level.SENIOR to "Как распределите проверки между юнит-тестом и интеграционным тестом? Какие сценарии оставите на каждом уровне и какой риск сохранится?"
        )
    )

    fun interviewQuestion(skillId: String, level: Level, evidence: Evidence?): String? {
        val question = interviewQuestions[skillId]?.get(level) ?: return null
        val context = if (evidence == null) {
            "Выберите в проекте один сценарий для примера."
        } else {
            "${evidence.path}, строки ${evidence.startLine}–${evidence.endLine}."
        }
        return "$context $question"
    }

    private fun anyOf(vararg patterns: String): Regex = Regex(patterns.joinToString("|"))
}
