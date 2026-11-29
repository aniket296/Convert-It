plugins {
    `java-library`
}

description = "Convert It Core Security — Ed25519 Package & Catalogue Verifier, Key Rotation, Revocation List, and .citmod Integrity Validator"

dependencies {
    api(project(":sdk:convertit-sdk-api"))

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
}
