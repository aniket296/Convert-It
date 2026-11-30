plugins {
    `java-library`
}

description = "Convert It MASTER Part 2 & Beta Specialist Modules — CAD/3D, GIS, Scientific/DICOM, Recovery Carver, and Opt-In Beta Modules"

dependencies {
    api(project(":sdk:convertit-sdk-api"))
    api(project(":modules:convertit-modules-master-dev"))

    testImplementation(project(":sdk:convertit-module-sdk-test"))
    testImplementation(project(":core:convertit-core-services"))
    testImplementation(project(":packaging:convertit-packaging-resolver"))
    testImplementation(project(":packaging:convertit-installer-bootstrapper"))

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
}
