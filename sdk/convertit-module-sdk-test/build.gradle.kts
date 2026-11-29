plugins {
    `java-library`
}

description = "Convert It Module SDK Test Harness — 7-Point Automated Contract Verifier for Official Modules"

dependencies {
    api(project(":sdk:convertit-sdk-api"))
    api(project(":core:convertit-core-services"))

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
}
