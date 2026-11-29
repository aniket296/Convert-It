plugins {
    `java-library`
}

description = "Convert It PRO Profile Toolkit — 3 Pro Shared Engines (Image, Media, OCR) and 10 Expanded Productivity Domain Modules"

dependencies {
    api(project(":sdk:convertit-sdk-api"))
    api(project(":modules:convertit-modules-basic"))

    testImplementation(project(":sdk:convertit-module-sdk-test"))
    testImplementation(project(":core:convertit-core-services"))
    testImplementation(project(":packaging:convertit-packaging-resolver"))
    testImplementation(project(":packaging:convertit-installer-bootstrapper"))

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
}
