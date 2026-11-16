plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":backend:domain"))
    testImplementation(kotlin("test-junit"))
    testImplementation(libs.coroutines.test)
}