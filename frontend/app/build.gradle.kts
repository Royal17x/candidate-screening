import java.net.URI
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.example.aicodescreening"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.aicodescreening"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Этап 1: без своего сервера. Ключи — только в local.properties (он в .gitignore),
        // в репозиторий их не коммитим. Пустой ключ модели = анализ только эвристиками.
        val localProperties = Properties().apply {
            val file = rootProject.file("local.properties")
            if (file.exists()) file.inputStream().use { load(it) }
        }
        fun secret(name: String): String = (localProperties.getProperty(name) ?: "").replace("\"", "")
        buildConfigField("String", "GITHUB_TOKEN", "\"${secret("github.token")}\"")
        buildConfigField("String", "LLM_API_KEY", "\"${secret("llm.apiKey")}\"")
        buildConfigField(
            "String",
            "LLM_MODEL",
            "\"${localProperties.getProperty("llm.model") ?: "claude-sonnet-5-5"}\""
        )

        fun documentUrl(property: String): String {
            val value = localProperties.getProperty(property).orEmpty().trim()
            if (value.isNotEmpty()) {
                val url = URI(value)
                require(url.scheme == "https" && url.host != null && url.userInfo == null) {
                    "$property must be a public HTTPS URL."
                }
            }
            return value
        }
        val privacyFields = mapOf(
            "PRIVACY_POLICY_URL" to documentUrl("privacy.policyUrl"),
            "TERMS_URL" to documentUrl("terms.url"),
            "PRIVACY_OPERATOR" to localProperties.getProperty("privacy.operator").orEmpty().trim(),
            "PRIVACY_CONTACT" to localProperties.getProperty("privacy.contact").orEmpty().trim()
        )
        for ((key, value) in privacyFields) {
            require('\r' !in value && '\n' !in value) { "$key must fit on one line." }
            val escaped = value.replace("\\", "\\\\").replace("\"", "\\\"")
            buildConfigField("String", key, "\"$escaped\"")
        }

        val configuredBackend = localProperties.getProperty("backend.url").orEmpty().trim().trimEnd('/')
        if (configuredBackend.isNotEmpty()) {
            val url = URI(configuredBackend)
            val localEmulator = url.scheme == "http" && url.host == "10.0.2.2"
            require(
                url.host != null && url.userInfo == null && url.query == null &&
                    url.fragment == null && (url.scheme == "https" || localEmulator)
            ) {
                "backend.url must be an HTTPS URL or an HTTP URL for the local Android emulator (10.0.2.2)."
            }
        }
        val backendUrl = URI(configuredBackend).toASCIIString()
        buildConfigField("String", "BACKEND_URL", "\"$backendUrl\"")
        if (backendUrl.startsWith("http://")) {
            buildTypes.named("release") {
                buildConfigField("String", "BACKEND_URL", "\"\"")
            }
        }
    }

    buildTypes {
        release {
            buildConfigField("String", "GITHUB_TOKEN", "\"\"")
            buildConfigField("String", "LLM_API_KEY", "\"\"")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
