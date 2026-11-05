plugins {
    kotlin("jvm") version "2.4.21"
    application
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass.set("com.aicodescreening.server.ApplicationKt")
}

val ktorVersion = "3.6.1"
val logbackVersion = "1.6.6"

dependencies {
    implementation("io.ktor:ktor-server-core:$ktorVersion")
    implementation("io.ktor:ktor-server-netty:$ktorVersion")

    testImplementation("io.ktor:ktor-server-test-host:$ktorVersion")
    testImplementation(kotlin("test-junit"))

    implementation("ch.qos.logback:logback-classic:${logbackVersion}")
}