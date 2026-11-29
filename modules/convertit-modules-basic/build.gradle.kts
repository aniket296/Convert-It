plugins {
    `java-library`
}

description = "Convert It BASIC Profile Toolkit — 4 Shared Processing Engines (PDF, Office, Crypto, Archive) and 6 Practical MVP Domain Modules"

dependencies {
    api(project(":sdk:convertit-sdk-api"))
    testImplementation(project(":sdk:convertit-module-sdk-test"))
    testImplementation(project(":core:convertit-core-services"))
    testImplementation(project(":core:convertit-worker-host"))

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
}
