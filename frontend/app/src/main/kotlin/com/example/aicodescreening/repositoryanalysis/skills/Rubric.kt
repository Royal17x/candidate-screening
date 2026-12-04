package com.example.aicodescreening.repositoryanalysis.skills

import com.example.aicodescreening.model.CodeLine
import com.example.aicodescreening.model.Evidence
import com.example.aicodescreening.model.SkillAssessment
import com.example.aicodescreening.model.SkillStatus
import com.example.aicodescreening.repositoryanalysis.RepositoryHeuristics
import com.example.aicodescreening.repositoryanalysis.RoleProfile

/** Критерий навыка: что ищем в коде, как это объяснить и о чём спросить. */
internal data class Criterion(
    val title: String,
    val pattern: Regex,
    val explanation: String,
    /** Вопрос по найденному фрагменту; `{file}` заменяется именем файла. */
    val question: String,
    /** Искать только в тестовых файлах. */
    val testsOnly: Boolean = false
)

internal data class SkillRule(
    val id: String,
    val title: String,
    val description: String,
    val criteria: List<Criterion>,
    /** Теоретический вопрос, если свидетельств в коде нет. */
    val fallbackQuestion: String
)

/** Рубрика навыков для роли. Версия попадает в отчёт, чтобы вывод можно было воспроизвести (NFR-06). */
internal data class Rubric(val version: String, val skills: List<SkillRule>)

private fun rx(pattern: String) = Regex(pattern)

/** Общие для всех Kotlin-ролей навыки. */
private object CommonSkills {
    val coroutines = SkillRule(
        id = "coroutines",
        title = "Корутины",
        description = "Структурированная конкурентность, выбор диспетчера, отмена.",
        criteria = listOf(
            Criterion(
                "Объявлены suspend-функции",
                rx("""\bsuspend\s+fun\b"""),
                "Асинхронные операции оформлены как suspend-функции, а не колбэки.",
                "Почему эта операция в {file} сделана suspend-функцией? Что произойдёт при её отмене?"
            ),
            Criterion(
                "Корутины запускаются в ограниченном scope",
                rx("""\b(viewModelScope|lifecycleScope|coroutineScope|supervisorScope)\b"""),
                "Корутины привязаны к жизненному циклу или к родительскому scope.",
                "Почему в {file} выбран именно этот CoroutineScope? Что будет с корутиной, когда scope завершится?"
            ),
            Criterion(
                "Явное управление диспетчерами",
                rx("""\bwithContext\s*\(|\bDispatchers\.(IO|Default|Main)\b"""),
                "Блокирующая или тяжёлая работа переносится на подходящий диспетчер.",
                "Зачем в {file} нужен переход на другой диспетчер? Как подменить его в тестах?"
            )
        ),
        fallbackQuestion = "В проекте нет примеров корутин. Как бы вы организовали загрузку данных с отменой при уходе с экрана?"
    )

    val errors = SkillRule(
        id = "errors",
        title = "Обработка ошибок",
        description = "Типизированные результаты, перехват исключений, отмена.",
        criteria = listOf(
            Criterion(
                "Типизированный результат или ошибка",
                rx("""\bsealed\s+(interface|class)\s+\w*(Result|Error|Failure|State)\b|\bResult<"""),
                "Ошибки выражены в типах, а не только исключениями.",
                "Почему ошибки в {file} представлены именно так? Как UI узнаёт о каждом варианте?"
            ),
            Criterion(
                "Перехват исключений вокруг ввода-вывода",
                rx("""catch\s*\(\s*\w+\s*:\s*\w*(Exception|Throwable)\b|\brunCatching\s*\{"""),
                "Сбои внешних источников перехватываются и обрабатываются.",
                "Какие исключения перехватываются в {file}? Не перехватывается ли случайно CancellationException?"
            )
        ),
        fallbackQuestion = "В проекте не найдена явная обработка ошибок. Как вы сообщаете пользователю о сбое сети?"
    )

    val testing = SkillRule(
        id = "testing",
        title = "Тестирование",
        description = "Автотесты, тесты корутин, подмена зависимостей.",
        criteria = listOf(
            Criterion(
                "Есть unit-тесты",
                rx("""@Test\b"""),
                "В проекте есть автотесты.",
                "Что проверяет тест в {file} и какой случай в нём не покрыт?",
                testsOnly = true
            ),
            Criterion(
                "Тестируются корутины",
                rx("""\brunTest\s*\{|\brunBlocking\s*\{|StandardTestDispatcher|UnconfinedTestDispatcher"""),
                "Асинхронный код проверяется в управляемом тестовом окружении.",
                "Как в {file} контролируется время и диспетчеры в тестах корутин?",
                testsOnly = true
            ),
            Criterion(
                "Подмена зависимостей",
                rx("""\bmockk\b|\bcoEvery\b|\bMockito\b|\bclass\s+Fake\w+"""),
                "Зависимости изолируются моками или фейками.",
                "Почему в {file} выбраны моки (или фейки) для этих зависимостей?",
                testsOnly = true
            )
        ),
        fallbackQuestion = "В проекте нет автотестов. Какие части этого проекта вы бы покрыли тестами в первую очередь и почему?"
    )
}

internal object Rubrics {
    private val android = Rubric(
        version = "android-1.0",
        skills = listOf(
            CommonSkills.coroutines,
            SkillRule(
                id = "flow",
                title = "Flow и состояние UI",
                description = "StateFlow, подписка с учётом жизненного цикла, UiState.",
                criteria = listOf(
                    Criterion(
                        "Состояние экрана в StateFlow",
                        rx("""\bMutableStateFlow\b|\bStateFlow<"""),
                        "Состояние хранится в наблюдаемом потоке, UI на него подписывается.",
                        "Почему состояние в {file} хранится в StateFlow? Как оно переживает поворот экрана?"
                    ),
                    Criterion(
                        "Подписка с учётом жизненного цикла",
                        rx("""collectAsStateWithLifecycle|repeatOnLifecycle|collectAsState\s*\("""),
                        "UI собирает поток так, чтобы не держать подписку в фоне.",
                        "Что произойдёт с подпиской в {file}, когда приложение уйдёт в фон?"
                    ),
                    Criterion(
                        "Модель UiState",
                        rx("""\b(sealed\s+(interface|class)|data\s+class)\s+\w*UiState\b"""),
                        "Состояние экрана описано неизменяемой моделью.",
                        "Почему UiState в {file} устроен именно так? Как вы избегаете противоречивых состояний?"
                    )
                ),
                fallbackQuestion = "В проекте нет StateFlow. Как вы передаёте состояние из ViewModel в UI и сохраняете его при повороте?"
            ),
            SkillRule(
                id = "compose",
                title = "Jetpack Compose",
                description = "Composable-функции, хранение состояния, побочные эффекты.",
                criteria = listOf(
                    Criterion(
                        "Composable-функции",
                        rx("""@Composable\b"""),
                        "Интерфейс построен на Jetpack Compose.",
                        "Что вызывает рекомпозицию компонента из {file}?"
                    ),
                    Criterion(
                        "Хранение состояния в composition",
                        rx("""\bremember(Saveable)?\s*[({]"""),
                        "Состояние сохраняется между рекомпозициями.",
                        "Почему состояние в {file} хранится через remember, а не поднято выше (state hoisting)?"
                    ),
                    Criterion(
                        "Побочные эффекты",
                        rx("""\b(LaunchedEffect|DisposableEffect|SideEffect)\s*\("""),
                        "Побочные эффекты запускаются через эффекты Compose.",
                        "Почему эффект в {file} запущен с такими ключами? Что будет при их смене?"
                    )
                ),
                fallbackQuestion = "В проекте нет Compose. Чем Compose отличается от XML-разметки с точки зрения состояния?"
            ),
            SkillRule(
                id = "architecture",
                title = "Архитектура и DI",
                description = "ViewModel, слои data/domain, внедрение зависимостей.",
                criteria = listOf(
                    Criterion(
                        "ViewModel",
                        rx(""":\s*(Android)?ViewModel\s*\("""),
                        "Логика экрана вынесена из UI в ViewModel.",
                        "Какие обязанности у ViewModel в {file}, а какие вы сознательно оставили вне её?"
                    ),
                    Criterion(
                        "Абстракции слоя данных",
                        rx("""\binterface\s+\w*(Repository|UseCase|DataSource|Gateway)\b"""),
                        "Зависимости выражены через интерфейсы (принцип инверсии зависимостей).",
                        "Зачем в {file} интерфейс? Что изменится, если появится вторая реализация?"
                    ),
                    Criterion(
                        "Внедрение зависимостей",
                        rx("""@Inject\b|@HiltViewModel\b|@Module\b|@Binds\b|\bkoinViewModel\b|\bmodule\s*\{"""),
                        "Зависимости создаются контейнером, а не внутри классов.",
                        "Как устроено внедрение зависимостей в {file}? Как подменить зависимость в тесте?"
                    )
                ),
                fallbackQuestion = "В проекте не видно разделения на слои. Как бы вы разделили этот код на UI, domain и data?"
            ),
            SkillRule(
                id = "network",
                title = "Работа с сетью",
                description = "HTTP-клиент, сериализация, обработка ответов.",
                criteria = listOf(
                    Criterion(
                        "HTTP-клиент",
                        rx("""@(GET|POST|PUT|DELETE)\s*\(|\bHttpClient\s*\(|Retrofit\.Builder|OkHttpClient"""),
                        "Запросы к серверу оформлены через HTTP-клиент.",
                        "Как в {file} настроены таймауты и обработка ошибок HTTP?"
                    ),
                    Criterion(
                        "Сериализация",
                        rx("""@Serializable\b|@SerialName\b|\bMoshi\b|\bGson\b|@Json\("""),
                        "Ответы сервера преобразуются в типизированные модели.",
                        "Что произойдёт в {file}, если сервер добавит новое поле или пришлёт null?"
                    )
                ),
                fallbackQuestion = "В проекте нет сетевого слоя. Как бы вы организовали загрузку данных с сервера и кэширование?"
            ),
            SkillRule(
                id = "storage",
                title = "Хранение данных",
                description = "Room, DataStore, транзакции и миграции.",
                criteria = listOf(
                    Criterion(
                        "База данных Room",
                        rx("""@Entity\b|@Dao\b|\bRoomDatabase\b"""),
                        "Данные хранятся в локальной базе.",
                        "Как вы будете мигрировать схему из {file} при изменении модели?"
                    ),
                    Criterion(
                        "Настройки и ключ-значение",
                        rx("""\bDataStore<|\bdataStore\b|\bSharedPreferences\b|preferencesDataStore"""),
                        "Небольшие настройки хранятся в DataStore или SharedPreferences.",
                        "Почему для данных из {file} выбран именно этот способ хранения?"
                    )
                ),
                fallbackQuestion = "В проекте нет локального хранения. Где бы вы хранили настройки пользователя и кэш данных?"
            ),
            CommonSkills.errors,
            CommonSkills.testing
        )
    )

    private val backend = Rubric(
        version = "backend-1.0",
        skills = listOf(
            CommonSkills.coroutines,
            SkillRule(
                id = "http",
                title = "HTTP API",
                description = "Маршруты, контракты, статусы ответов.",
                criteria = listOf(
                    Criterion(
                        "Маршруты API",
                        rx("""\brouting\s*\{|\b(get|post|put|delete)\s*\(\s*"/|@(Get|Post|Put|Delete|Request)Mapping\b|@RestController\b"""),
                        "Сервер описывает HTTP-маршруты.",
                        "Как вы выбирали коды ответов для маршрутов из {file}?"
                    ),
                    Criterion(
                        "Ответы и DTO",
                        rx("""\bcall\.respond\b|ResponseEntity<|@Serializable\b"""),
                        "Ответы сервера оформлены типизированными моделями.",
                        "Как вы будете менять контракт API из {file}, не ломая клиентов?"
                    )
                ),
                fallbackQuestion = "В проекте нет HTTP-слоя. Как бы вы спроектировали REST API для этого сервиса?"
            ),
            SkillRule(
                id = "database",
                title = "Работа с базой данных",
                description = "Запросы, транзакции, миграции.",
                criteria = listOf(
                    Criterion(
                        "Транзакции",
                        rx("""\btransaction\s*[({]|@Transactional\b|newSuspendedTransaction"""),
                        "Изменения данных выполняются атомарно.",
                        "Что произойдёт, если операция в {file} упадёт посередине транзакции?"
                    ),
                    Criterion(
                        "Доступ к данным",
                        rx("""\b(Table|IdTable|UUIDTable)\s*\(|@Entity\b|JdbcTemplate|\bselectAll\(|prepareStatement"""),
                        "Модель данных и запросы описаны явно.",
                        "Какие индексы нужны для запросов из {file}?"
                    ),
                    Criterion(
                        "Миграции схемы",
                        rx("""\bFlyway\b|\bLiquibase\b|SchemaUtils"""),
                        "Схема базы меняется через миграции.",
                        "Как вы изменяете схему из {file} без простоя сервиса?"
                    )
                ),
                fallbackQuestion = "В проекте нет работы с базой. Как бы вы обеспечили согласованность данных при параллельных запросах?"
            ),
            SkillRule(
                id = "architecture",
                title = "Архитектура и DI",
                description = "Слои, интерфейсы, внедрение зависимостей.",
                criteria = listOf(
                    Criterion(
                        "Абстракции слоёв",
                        rx("""\binterface\s+\w*(Repository|Service|UseCase|Gateway|Port)\b"""),
                        "Бизнес-логика отделена от инфраструктуры через интерфейсы.",
                        "Зачем в {file} интерфейс? Что изменится при замене реализации?"
                    ),
                    Criterion(
                        "Внедрение зависимостей",
                        rx("""@Service\b|@Component\b|@Autowired\b|\bmodule\s*\{|@Inject\b"""),
                        "Зависимости собираются контейнером или в одной точке сборки.",
                        "Где в проекте собираются зависимости для {file}?"
                    )
                ),
                fallbackQuestion = "В проекте не видно слоёв. Как бы вы отделили бизнес-логику от HTTP и базы данных?"
            ),
            SkillRule(
                id = "security",
                title = "Безопасность",
                description = "Аутентификация, авторизация, хранение секретов.",
                criteria = listOf(
                    Criterion(
                        "Аутентификация",
                        rx("""\bauthenticate\s*\{|\bJWT\b|\bjwt\s*\{|\bBearer\b|SecurityFilterChain|\bprincipal\s*<"""),
                        "Доступ к API защищён.",
                        "Как в {file} проверяется, что пользователь имеет доступ к ресурсу?"
                    ),
                    Criterion(
                        "Хеширование и секреты",
                        rx("""\bBCrypt\b|\bArgon2\b|MessageDigest|SecureRandom|System\.getenv"""),
                        "Секреты и пароли не хранятся в открытом виде.",
                        "Почему в {file} выбран именно этот способ хранения секрета?"
                    )
                ),
                fallbackQuestion = "В проекте нет аутентификации. Как бы вы защитили этот API?"
            ),
            CommonSkills.errors,
            CommonSkills.testing
        )
    )

    private val multiplatform = Rubric(
        version = "kmp-1.0",
        skills = listOf(
            SkillRule(
                id = "shared",
                title = "Общий код",
                description = "expect/actual, разделение платформенного кода.",
                criteria = listOf(
                    Criterion(
                        "expect/actual",
                        rx("""\bexpect\s+(fun|class|val|object)\b|\bactual\s+(fun|class|val|object)\b"""),
                        "Платформенные различия вынесены через expect/actual.",
                        "Почему эта функциональность в {file} сделана через expect/actual, а не через интерфейс?"
                    )
                ),
                fallbackQuestion = "В проекте нет expect/actual. Как вы разделяете общий и платформенный код?"
            ),
            CommonSkills.coroutines,
            SkillRule(
                id = "network",
                title = "Сеть и сериализация",
                description = "Ktor Client, kotlinx.serialization.",
                criteria = listOf(
                    Criterion(
                        "Ktor Client",
                        rx("""\bHttpClient\s*\(|\bclient\.(get|post)\s*\("""),
                        "Сетевой слой написан на мультиплатформенном клиенте.",
                        "Как в {file} настроены движки Ktor для разных платформ?"
                    ),
                    Criterion(
                        "kotlinx.serialization",
                        rx("""@Serializable\b|Json\s*\{"""),
                        "Модели сериализуются без рефлексии, доступно на всех платформах.",
                        "Что произойдёт в {file}, если сервер пришлёт неизвестное поле?"
                    )
                ),
                fallbackQuestion = "В проекте нет сетевого слоя. Как бы вы организовали общий сетевой код для Android и iOS?"
            ),
            SkillRule(
                id = "architecture",
                title = "Архитектура и DI",
                description = "Слои, интерфейсы, внедрение зависимостей.",
                criteria = listOf(
                    Criterion(
                        "Абстракции слоя данных",
                        rx("""\binterface\s+\w*(Repository|UseCase|DataSource)\b"""),
                        "Зависимости выражены через интерфейсы.",
                        "Зачем в {file} интерфейс? Как это помогает на разных платформах?"
                    ),
                    Criterion(
                        "Внедрение зависимостей",
                        rx("""\bmodule\s*\{|\bsingleOf\b|\bfactoryOf\b|@Inject\b"""),
                        "Зависимости собираются контейнером.",
                        "Как в {file} собираются зависимости для каждой платформы?"
                    )
                ),
                fallbackQuestion = "В проекте не видно слоёв. Как бы вы разделили общий код на domain и data?"
            ),
            CommonSkills.errors,
            CommonSkills.testing
        )
    )

    fun forRole(profile: RoleProfile): Rubric = when (profile.key) {
        "backend" -> backend
        "kmp" -> multiplatform
        else -> android
    }
}

/**
 * Строит матрицу навыков по всем Kotlin-файлам снимка.
 * Подтверждено — найдены свидетельства по нескольким критериям; Обсудить — по одному;
 * Недостаточно данных — свидетельств нет, указывается причина (AC-03).
 */
internal object SkillEvaluator {
    private const val WINDOW = 5

    fun evaluate(rubric: Rubric, files: Map<String, String>): List<SkillAssessment> {
        val sources = files.filterKeys { RepositoryHeuristics.isCodeFile(it) }
        val prepared = sources.mapValues { (_, text) -> text.replace("\r\n", "\n").replace('\t', ' ').split('\n') }
        return rubric.skills.map { skill ->
            val evidence = skill.criteria.mapNotNull { criterion -> findEvidence(criterion, prepared) }
            val (status, reason) = when {
                evidence.isEmpty() -> SkillStatus.INSUFFICIENT to insufficientReason(skill, sources.size)
                evidence.size >= 2 || skill.criteria.size == 1 ->
                    SkillStatus.CONFIRMED to "Найдено свидетельств: ${evidence.size} из ${skill.criteria.size} критериев."
                else -> SkillStatus.DISCUSS to
                    "Найдено свидетельство только по критерию «${evidence.first().criterion}». Уточните остальное на интервью."
            }
            SkillAssessment(skill.id, skill.title, skill.description, status, reason, evidence)
        }
    }

    fun fallbackQuestion(rubric: Rubric, skillId: String): String? =
        rubric.skills.firstOrNull { it.id == skillId }?.fallbackQuestion

    private fun insufficientReason(skill: SkillRule, filesCount: Int): String {
        val missing = skill.criteria.joinToString("; ") { it.title.replaceFirstChar { c -> c.lowercase() } }
        return "В $filesCount Kotlin-файлах не найдено признаков: $missing. Это не нулевая оценка — уточните навык на интервью."
    }

    private fun findEvidence(criterion: Criterion, files: Map<String, List<String>>): Evidence? {
        // Предпочитаем основной код тестам (кроме тестовых критериев) и файлы с большим числом совпадений.
        val best = files.entries
            .filter { (path, _) -> RepositoryHeuristics.isTestFile(path) == criterion.testsOnly }
            .mapNotNull { (path, lines) ->
                val hits = lines.indices.filter { criterion.pattern.containsMatchIn(lines[it]) && !isComment(lines[it]) }
                if (hits.isEmpty()) null else Triple(path, lines, hits)
            }
            .maxByOrNull { it.third.size }
            ?: return null
        val (path, lines, hits) = best
        val center = hits.first()
        val start = (center - WINDOW).coerceAtLeast(0)
        val end = (center + WINDOW).coerceAtMost(lines.lastIndex)
        val indent = (start..end).map { lines[it] }.filter { it.isNotBlank() }
            .minOfOrNull { it.length - it.trimStart().length } ?: 0
        val code = (start..end).map { i ->
            val raw = lines[i]
            val text = (if (raw.length >= indent) raw.substring(indent) else raw.trimStart()).trimEnd()
            CodeLine(i + 1, if (text.length > 120) text.take(117) + "..." else text, i in hits)
        }
        val fileName = path.substringAfterLast('/')
        return Evidence(
            criterion = criterion.title,
            explanation = criterion.explanation,
            path = path,
            startLine = start + 1,
            endLine = end + 1,
            code = code,
            question = criterion.question.replace("{file}", fileName)
        )
    }

    private fun isComment(line: String): Boolean {
        val trimmed = line.trimStart()
        return trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")
    }
}
