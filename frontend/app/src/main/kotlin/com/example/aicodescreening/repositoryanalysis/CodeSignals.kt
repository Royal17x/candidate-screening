package com.example.aicodescreening.repositoryanalysis

/** Наблюдаемые конструкции для критериев и подсветки ключевых участков. */
internal object CodeSignals {
    val webUi = Regex("""\b(useState|useReducer|defineComponent|defineProps|createSignal)\s*\(|@Component\b|<form\b|<button\b""")
    val webAccess = Regex("""\baria-[\w-]+\s*=|\bhtmlFor\s*=|\brole\s*=\s*['"]|<(label|main|nav)\b""")
    val http = Regex("""\brouting\s*\{|\.route\s*\(|\.(get|post|put|delete)\s*\(\s*['"]|@(Get|Post|Put|Delete|Request)Mapping\b|\b(MapGet|MapPost|HandleFunc|fetch)\s*\(""")
    val rpc = Regex("""@Rpc\b|\b(RpcClient|RpcServer|ClientStub|GrpcService|KrpcClient|KrpcServer|KrpcTransport|withService)\b|\bkotlinx\.rpc\b""")
    val contracts = Regex("""@Serializable\b|\bBaseModel\b|\bz\.object\s*\(|\b(validate|model_validate|decodeFromString|parse_obj)\s*\(|\binterface\s+\w*(Request|Response|Service)\b""")
    val persistence = Regex("""@Transactional\b|\b(transaction|commit|rollback|SaveChangesAsync)\s*[({]|\b(sqlalchemy|JdbcTemplate|RoomDatabase|DbContext|UserDefaults|SharedPreferences|sqflite)\b""")
    val errors = Regex("""\bcatch\s*[(\{]|\bexcept\b[^:]*:|\brunCatching\s*\{|\bif\s+err\s*!=\s*nil\b|\b(?:raise|throw)\s+\w""")
    val tests = Regex("""@Test\b|\[(Test|Fact|Theory)\]|\b(def\s+test_|func\s+Test|func\s+test|assert\w*\s*\(|assert\s+|expect\s*\(|(?:test|describe|testWidgets)\s*\()""")
    val testIsolation = Regex("""\b(Mockito|mockk|pytest|setUp|beforeEach|mock|patch|fixture|mockito|XCTestCase|Fake\w+)\b""")
    val mobileUi = Regex("""@Composable\b|\b(AndroidViewModel|Fragment|AppCompatActivity|UIViewController|StatefulWidget|StatelessWidget|SafeAreaView)\b|\bstruct\s+\w+\s*:\s*View\b""")
    val mobileState = Regex("""\b(MutableStateFlow|StateFlow|repeatOnLifecycle|collectAsStateWithLifecycle|setState|ObservableObject|viewWillAppear|onSaveInstanceState)\b|@(State|StateObject|Published)\b""")
    val desktopUi = Regex("""\b(ApplicationWindow|JFrame|JavaFX|QWidget|QMainWindow|BrowserWindow|WindowGroup|NSWindow|MainWindow|DispatcherQueue)\b|\bjavafx\.|\bSystem\.Windows\b""")
    val desktopCommands = Regex("""\b(ICommand|ActionListener|setOnAction|addActionListener|ipcMain|ipcRenderer|CommandBinding)\b|\bconnect\s*\([^,]+,\s*&\w+::""")
}
