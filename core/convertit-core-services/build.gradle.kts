plugins {
    `java-library`
}

description = "Convert It Core Services — Zero-History Storage, Safe File Access, Staging & Guardrails, Format Detection, Credential Vault, and Job Orchestrator"

dependencies {
    api(project(":sdk:convertit-sdk-api"))

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
}
