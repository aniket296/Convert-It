plugins {
    `java-library`
}

description = "Convert It MASTER Part 1 — Static Binary Inspector, Read-Only Database Inspector, Developer Utilities, and Disk Image Inspector"

dependencies {
    api(project(":sdk:convertit-sdk-api"))

    testImplementation(project(":sdk:convertit-module-sdk-test"))
    testImplementation(project(":core:convertit-core-services"))
    testImplementation(project(":packaging:convertit-packaging-resolver"))
    testImplementation(project(":packaging:convertit-installer-bootstrapper"))

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
}
