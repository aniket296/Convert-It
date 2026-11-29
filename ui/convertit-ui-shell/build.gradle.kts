plugins {
    `java-library`
    application
}

description = "Convert It UI Shell — Multi-Window Workspace Manager, Searchable Catalogue, 8-Stage Pipeline, and Theme Engine"

application {
    mainModule.set("org.convertit.ui.shell")
    mainClass.set("org.convertit.ui.shell.ConvertItShellLauncher")
}

dependencies {
    api(project(":sdk:convertit-sdk-api"))

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
}
