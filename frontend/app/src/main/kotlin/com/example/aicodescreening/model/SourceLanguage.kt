package com.example.aicodescreening.model

/** Языки, для которых приложение читает исходники и ищет признаки в коде. */
internal enum class SourceLanguage(val title: String, vararg val extensions: String) {
    KOTLIN("Kotlin", "kt"),
    JAVA("Java", "java"),
    JAVASCRIPT("JavaScript", "js", "jsx", "mjs", "cjs"),
    TYPESCRIPT("TypeScript", "ts", "tsx", "mts", "cts"),
    HTML("HTML", "html", "htm"),
    CSS("CSS", "css"),
    VUE("Vue", "vue"),
    SVELTE("Svelte", "svelte"),
    PYTHON("Python", "py"),
    GO("Go", "go"),
    CSHARP("C#", "cs"),
    SWIFT("Swift", "swift"),
    DART("Dart", "dart"),
    C("C", "c", "h"),
    CPP("C++", "cpp", "cc", "cxx", "hpp", "hxx"),
    RUST("Rust", "rs"),
    PHP("PHP", "php"),
    RUBY("Ruby", "rb");

    companion object {
        private val byExtension = entries.flatMap { language ->
            language.extensions.map { extension -> extension to language }
        }.toMap()

        fun forPath(path: String): SourceLanguage? =
            byExtension[path.substringAfterLast('/').substringAfterLast('.', "").lowercase()]

        val titles: String = entries.joinToString(", ") { it.title }
    }
}
