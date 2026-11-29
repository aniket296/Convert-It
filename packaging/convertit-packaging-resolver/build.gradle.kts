plugins {
    `java-library`
}

description = "Convert It Packaging & Dependency Resolver — Shared DAG Resolver, Disk-Space Calculator, Journaled Atomic Transaction Engine, and In-App Module Manager Service"

dependencies {
    api(project(":sdk:convertit-sdk-api"))
    api(project(":core:convertit-core-security"))
    api(project(":core:convertit-core-services"))

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
}
