plugins {
    `java-library`
}

description = "Convert It Dual-Mode Execution Host — Lazy Module Lifecycle Registry, Windows Job Object Sandbox, and CIT1 AF_UNIX IPC Protocol"

dependencies {
    api(project(":sdk:convertit-sdk-api"))
    api(project(":core:convertit-core-security"))
    api(project(":core:convertit-core-services"))

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
}
