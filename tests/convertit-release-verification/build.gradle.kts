plugins {
    `java-library`
}

description = "Convert It Release v1.0.0 Verification Suite — 6 CI/CD Release Gates, Hostile Fuzzing, 50GB Constrained-Heap Stress Test, Canary Privacy Forensics Audit, and Ed25519 Catalogue Signer"

dependencies {
    api(project(":sdk:convertit-sdk-api"))
    api(project(":sdk:convertit-module-sdk-test"))
    api(project(":core:convertit-core-security"))
    api(project(":core:convertit-core-services"))
    api(project(":core:convertit-worker-host"))
    api(project(":ui:convertit-ui-shell"))
    api(project(":packaging:convertit-packaging-resolver"))
    api(project(":packaging:convertit-installer-bootstrapper"))
    api(project(":modules:convertit-modules-basic"))
    api(project(":modules:convertit-modules-pro"))
    api(project(":modules:convertit-modules-master-dev"))
    api(project(":modules:convertit-modules-master-specialist"))

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
}
