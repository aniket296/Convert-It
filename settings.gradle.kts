pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
    }
}

rootProject.name = "convert-it"

// Layer 2/4 Core SDK & Testing Harness (Phase Impl-1 & Impl-4)
include(":sdk:convertit-sdk-api")
include(":sdk:convertit-module-sdk-test")

// Layer 2 Core Orchestration & Security Services (Phase Impl-3 & Impl-4)
include(":core:convertit-core-security")
include(":core:convertit-core-services")
include(":core:convertit-worker-host")

// Layer 1 JavaFX 21 Presentation Shell (Phase Impl-2)
include(":ui:convertit-ui-shell")

// Packaging, Dependency DAG Resolver & Installer Bootstrapper (Phase Impl-5)
include(":packaging:convertit-packaging-resolver")
include(":packaging:convertit-installer-bootstrapper")

// Shared Processing Engines & Practical MVP Modules — BASIC Profile (Phase Impl-6)
include(":modules:convertit-modules-basic")

// Expanded Productivity Shared Engines & Modules — PRO Profile (Phase Impl-7)
include(":modules:convertit-modules-pro")

// Advanced Developer, Binary, Database & Disk Image Modules — MASTER Part 1 (Phase Impl-8)
include(":modules:convertit-modules-master-dev")

// Specialist CAD, GIS, 3D, Scientific, Recovery & Beta Modules — MASTER Part 2 (Phase Impl-9)
include(":modules:convertit-modules-master-specialist")

// Release v1.0.0 Verification, Fuzzing, 50GB Stress Suite & Canary Privacy Forensics Gate (Phase Impl-10)
include(":tests:convertit-release-verification")
