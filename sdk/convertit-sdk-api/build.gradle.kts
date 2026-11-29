plugins {
    `java-library`
}

description = "Convert It Core SDK API — Authoritative Java 21 SPI Contracts for Modules and Shared Engines"

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testImplementation(libs.jqwik)
}
