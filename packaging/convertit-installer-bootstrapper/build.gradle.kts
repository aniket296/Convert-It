plugins {
    `java-library`
    application
}

description = "Convert It 4-Profile Native Installer Bootstrapper, Windows Explorer Shell Integration, and Clean Uninstaller"

application {
    mainModule.set("org.convertit.packaging.installer")
    mainClass.set("org.convertit.packaging.installer.bootstrapper.FourProfileInstallerBootstrapper")
}

dependencies {
    api(project(":sdk:convertit-sdk-api"))
    api(project(":core:convertit-core-security"))
    api(project(":core:convertit-core-services"))
    api(project(":packaging:convertit-packaging-resolver"))

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
}
