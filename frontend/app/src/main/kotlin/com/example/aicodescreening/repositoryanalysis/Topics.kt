package com.example.aicodescreening.repositoryanalysis

import com.example.aicodescreening.model.Level
import com.example.aicodescreening.model.SourceLanguage

/**
 * Тема, по которой участок кода может быть интересен на интервью.
 * Ключевые слова ищутся в тексте файла, подсказки — в пути к нему.
 */
internal data class Topic(
    val key: String,
    val title: String,
    val category: String,
    val keywords: Regex,
    val pathHints: List<String>,
    val description: String,
    val whyImportant: String,
    val questions: Map<Level, List<String>>
)

/** Ищет слова и аннотации Kotlin: `\bsuspend`, `@Composable` и т. п. */
private fun kw(vararg words: String): Regex =
    Regex(
        words.joinToString("|") { if (it.startsWith("@")) Regex.escape(it) + "\\b" else "\\b$it\\b" },
        RegexOption.IGNORE_CASE
    )

/** Темы ключевых участков и вопросы для интервью. */
internal object Topics {
    val coroutines = Topic(
        key = "coroutines",
        title = "Корутины и асинхронность",
        category = "Корутины",
        keywords = kw("suspend", "launch", "async", "await", "withContext", "Dispatchers", "coroutineScope", "supervisorScope", "viewModelScope", "Job", "Mutex", "Semaphore", "Deferred"),
        pathHints = listOf("worker", "sync", "scheduler", "job"),
        description = "Запуск корутин, выбор диспетчеров, отмена и параллельные операции.",
        whyImportant = "Ошибки конкурентности трудно воспроизвести — важно понять, как кандидат рассуждает о scope, отмене и гонках.",
        questions = mapOf(
            Level.JUNIOR to listOf(
                "Чем suspend-функция в {symbol} отличается от обычной? На каком потоке она выполняется?",
                "Что произойдёт с корутинами из {file}, если пользователь закроет экран?"
            ),
            Level.MIDDLE to listOf(
                "Почему в {symbol} выбран именно этот CoroutineScope и диспетчер? Что будет при отмене на середине?",
                "Какие гонки возможны в {file} и как они предотвращены?"
            ),
            Level.SENIOR to listOf(
                "Как бы вы протестировали конкурентное поведение {symbol}? Как внедрить диспетчеры для тестов?",
                "Где в {file} нужна структурированная конкурентность, а где SupervisorJob? Почему?"
            )
        )
    )

    val flow = Topic(
        key = "flow",
        title = "Потоки данных и состояние",
        category = "Flow",
        keywords = kw("Flow", "StateFlow", "MutableStateFlow", "SharedFlow", "stateIn", "collect", "combine", "flatMapLatest", "LiveData", "UiState"),
        pathHints = listOf("viewmodel", "state", "store", "presentation"),
        description = "Как состояние экрана хранится и доставляется в UI через Flow/StateFlow.",
        whyImportant = "Показывает понимание однонаправленного потока данных и жизненного цикла подписок.",
        questions = mapOf(
            Level.JUNIOR to listOf(
                "Чем StateFlow в {file} отличается от обычной переменной? Кто на него подписан?"
            ),
            Level.MIDDLE to listOf(
                "Почему в {symbol} используется именно этот оператор Flow? Что будет при быстрой смене входных данных?",
                "Как {file} переживает поворот экрана и не теряет состояние?"
            ),
            Level.SENIOR to listOf(
                "Как бы вы разделили состояние из {file} между несколькими экранами без утечек подписок?"
            )
        )
    )

    val compose = Topic(
        key = "compose",
        title = "UI на Jetpack Compose",
        category = "Compose",
        keywords = kw("@Composable", "remember", "rememberSaveable", "LaunchedEffect", "DisposableEffect", "derivedStateOf", "mutableStateOf", "Modifier", "LazyColumn", "collectAsState", "collectAsStateWithLifecycle"),
        pathHints = listOf("ui", "screen", "compose", "component"),
        description = "Компоненты Compose, хранение состояния и побочные эффекты.",
        whyImportant = "Проверяет понимание рекомпозиции, state hoisting и правильной работы с эффектами.",
        questions = mapOf(
            Level.JUNIOR to listOf(
                "Что вызывает рекомпозицию {symbol}? Где хранится его состояние?"
            ),
            Level.MIDDLE to listOf(
                "Почему эффект в {file} запущен через LaunchedEffect с такими ключами? Что будет при их смене?",
                "Какие лишние рекомпозиции возможны в {symbol} и как их избежать?"
            ),
            Level.SENIOR to listOf(
                "Как бы вы сделали компоненты из {file} переиспользуемыми и тестируемыми?"
            )
        )
    )

    val architecture = Topic(
        key = "architecture",
        title = "Архитектура и зависимости",
        category = "Архитектура",
        keywords = kw("interface", "UseCase", "Repository", "@Inject", "@Module", "@Provides", "@Binds", "@HiltViewModel", "@Singleton", "koin", "inject", "ViewModel"),
        pathHints = listOf("domain", "data", "di", "usecase", "repository", "core", "feature"),
        description = "Разделение на слои, внедрение зависимостей и границы модулей.",
        whyImportant = "Показывает, как кандидат разделяет ответственность и делает код расширяемым (SOLID).",
        questions = mapOf(
            Level.JUNIOR to listOf(
                "За что отвечает {symbol} в {file}? Покажите, откуда приходят данные и кто получает результат."
            ),
            Level.MIDDLE to listOf(
                "Как изменится {symbol}, если заменить одну из зависимостей? Какие свойства контракта должны сохраниться?",
                "Как проверить поведение {symbol} отдельно от внешних зависимостей?"
            ),
            Level.SENIOR to listOf(
                "Сравните два способа изменить границы {symbol} в {file}. Какие риски, стоимость изменений и обратимость у каждого?"
            )
        )
    )

    val network = Topic(
        key = "network",
        title = "Работа с сетью",
        category = "Сеть",
        keywords = Regex(CodeSignals.http.pattern + "|" +
            kw("Retrofit", "OkHttp", "HttpClient", "@GET", "@POST", "@Body", "Interceptor", "ktor", "Serializable").pattern),
        pathHints = listOf("api", "network", "remote", "client", "routes", "http"),
        description = "HTTP-клиент или сервер, сериализация и контракты API.",
        whyImportant = "Показывает, как кандидат проектирует контракты и обрабатывает сетевые сбои.",
        questions = mapOf(
            Level.JUNIOR to listOf(
                "Как {file} обрабатывает ответ сервера с ошибкой?"
            ),
            Level.MIDDLE to listOf(
                "Что произойдёт в {symbol}, если сервер ответит медленно или вернёт неожиданный JSON?",
                "Как вы настраивали таймауты и повторы для запросов из {file}?"
            ),
            Level.SENIOR to listOf(
                "Как бы вы обеспечили обратную совместимость API из {file} при изменении контракта?"
            )
        )
    )

    val database = Topic(
        key = "database",
        title = "Хранение данных",
        category = "Данные",
        keywords = Regex(CodeSignals.persistence.pattern + "|" +
            kw("@Entity", "@Dao", "@Query", "@Insert", "@Transaction", "DataStore", "Exposed", "SQL").pattern),
        pathHints = listOf("db", "database", "dao", "entity", "storage", "local", "migration"),
        description = "Локальная база, запросы, транзакции и миграции.",
        whyImportant = "Проверяет понимание транзакций, миграций и консистентности данных.",
        questions = mapOf(
            Level.JUNIOR to listOf(
                "Какие данные сохраняет {file} и когда они читаются?"
            ),
            Level.MIDDLE to listOf(
                "Где в {file} нужна транзакция и что будет при частичном сбое операции?",
                "Как вы будете мигрировать схему из {file} при изменении модели?"
            ),
            Level.SENIOR to listOf(
                "Как обеспечить согласованность данных из {file} между кэшем и сервером?"
            )
        )
    )

    val errors = Topic(
        key = "errors",
        title = "Обработка ошибок",
        category = "Надёжность",
        keywords = Regex(CodeSignals.errors.pattern + "|" +
            kw("retry", "timeout", "onFailure", "CancellationException").pattern),
        pathHints = listOf("error", "exception", "result", "failure"),
        description = "Перехват ошибок, типизированные результаты и восстановление после сбоев.",
        whyImportant = "Показывает, думает ли кандидат о сбоях сети, отмене корутин и понятных сообщениях пользователю.",
        questions = mapOf(
            Level.JUNIOR to listOf(
                "Проследите один сбой в {file}. Где он возникает и какой результат получает вызывающий код?"
            ),
            Level.MIDDLE to listOf(
                "Если зависимость {symbol} не ответит, когда нужно повторить запрос, когда отменить операцию и что сообщить пользователю?",
                "Как воспроизвести сбой из {file} тестом и какой результат подтвердит, что обработка сработала?"
            ),
            Level.SENIOR to listOf(
                "Как обнаружить частичный сбой в {symbol} и восстановиться? Как отличить по диагностике безопасный повтор от дублирования?"
            )
        )
    )

    val security = Topic(
        key = "security",
        title = "Безопасность и аутентификация",
        category = "Безопасность",
        keywords = kw("auth", "token", "session", "login", "password", "jwt", "oauth", "EncryptedSharedPreferences", "KeyStore", "Cipher", "credential", "principal"),
        pathHints = listOf("auth", "session", "login", "security"),
        description = "Хранение секретов, токенов и проверка доступа.",
        whyImportant = "Проверяет понимание безопасного хранения данных и жизненного цикла сессии (OWASP MASVS).",
        questions = mapOf(
            Level.JUNIOR to listOf(
                "Где в {file} хранится токен и почему выбран именно такой способ?"
            ),
            Level.MIDDLE to listOf(
                "Что произойдёт в {symbol}, если токен истечёт посреди работы? Как избежать нескольких одновременных обновлений?"
            ),
            Level.SENIOR to listOf(
                "Какие угрозы учтены в {file}, а какие нет? Как бы вы проверили это по OWASP MASVS?"
            )
        )
    )

    val testing = Topic(
        key = "testing",
        title = "Тестирование",
        category = "Тесты",
        keywords = CodeSignals.tests,
        pathHints = listOf("test", "androidtest"),
        description = "Автотесты и подходы к проверке поведения.",
        whyImportant = "Проверяет, умеет ли кандидат выбирать, что и как тестировать.",
        questions = mapOf(
            Level.JUNIOR to listOf(
                "Какие входные данные и ожидаемый результат проверяются в {file}? Какое изменение поведения должно уронить тест?"
            ),
            Level.MIDDLE to listOf(
                "Какой граничный случай и какой отказ зависимости стоит добавить в проверки {file}? Какие утверждения будут отличать успех от ошибки?"
            ),
            Level.SENIOR to listOf(
                "Какие сценарии из {file} стоит проверить быстро и изолированно, а какие требуют реальной интеграции? Как удержать набор тестов надёжным?"
            )
        )
    )

    private val web = Topic(
        "web_ui", "Веб-интерфейс", "Веб-интерфейс", CodeSignals.webUi, emptyList(),
        "Компоненты, формы и состояние веб-страницы.",
        "Помогает обсудить взаимодействие с интерфейсом и изменение состояния.",
        mapOf(
            Level.JUNIOR to listOf("Как пользователь взаимодействует с компонентом из {file}?"),
            Level.MIDDLE to listOf("Как в {file} разделены состояние, отрисовка и обработка событий?"),
            Level.SENIOR to listOf("Как проверить доступность и отзывчивость интерфейса из {file}?")
        )
    )

    private val rpc = Topic(
        "rpc", "Удалённые вызовы и контракты", "RPC", CodeSignals.rpc, emptyList(),
        "Описание сервисов, клиентские вызовы и серверная обработка.",
        "Изменения контракта влияют на взаимодействие приложений и обработку сбоев.",
        mapOf(
            Level.JUNIOR to listOf("Где в {file} начинается удалённый вызов и где он обрабатывается?"),
            Level.MIDDLE to listOf("Что будет с запросом из {file} при отмене или разрыве соединения?"),
            Level.SENIOR to listOf("Как безопасно менять контракт из {file}, если клиент и сервер обновляются отдельно?")
        )
    )

    private val mobileUi = Topic(
        "mobile_ui", "Мобильный интерфейс", "Мобильная разработка", CodeSignals.mobileUi, emptyList(),
        "Описание экрана и взаимодействие с его состоянием.",
        "Жизненный цикл экрана влияет на подписки и сохранение состояния.",
        mapOf(
            Level.JUNIOR to listOf("Какие данные нужны экрану из {file}?"),
            Level.MIDDLE to listOf("Что случится с состоянием из {file} при закрытии экрана?"),
            Level.SENIOR to listOf("Как протестировать компонент из {file} при смене состояния приложения?")
        )
    )

    private val desktopUi = Topic(
        "desktop_ui", "Оконный интерфейс", "Десктопная разработка", CodeSignals.desktopUi, emptyList(),
        "Создание окна и обработка событий приложения.",
        "Долгие операции в потоке интерфейса могут сделать окно неотзывчивым.",
        mapOf(
            Level.JUNIOR to listOf("За какое окно или действие отвечает {file}?"),
            Level.MIDDLE to listOf("Какие операции в {file} стоит перенести из потока интерфейса?"),
            Level.SENIOR to listOf("Как вы протестируете обработку событий из {file} без запуска окна?")
        )
    )

    private val common = listOf(architecture, network, database, errors, security, testing, web, rpc, mobileUi, desktopUi)
    private val kotlin = listOf(coroutines, flow, compose) + common
    val all: List<Topic> = kotlin

    fun forFile(path: String): List<Topic> =
        if (SourceLanguage.forPath(path) == SourceLanguage.KOTLIN) kotlin else common

    fun byKey(key: String): Topic? = all.firstOrNull { it.key == key }
}
