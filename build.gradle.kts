import java.io.ByteArrayOutputStream

plugins {
    base
}

allprojects {
    group = providers.gradleProperty("convertit.group").getOrElse("org.convertit")
    version = providers.gradleProperty("convertit.version").getOrElse("1.0.0")
}

subprojects {
    plugins.withId("java") {
        extensions.configure<JavaPluginExtension> {
            toolchain {
                languageVersion.set(JavaLanguageVersion.of(21))
            }
            withSourcesJar()
        }

        tasks.withType<JavaCompile>().configureEach {
            options.encoding = "UTF-8"
            options.release.set(21)
            options.compilerArgs.addAll(listOf("-Xlint:all,-serial", "-Werror"))
        }

        tasks.withType<Test>().configureEach {
            useJUnitPlatform()
            jvmArgs("-Xmx1024m", "-Dfile.encoding=UTF-8")
        }

        // Gate 1 (Doc 10 Section 4.1): Forbidden API & Privacy/No-Printing Static Source Audit
        tasks.register("verifyForbiddenApis") {
            group = "verification"
            description = "Ensures zero printing APIs (REQ-GUI-010) and zero prohibited APIs in modules/SDK."
            doLast {
                val srcDir = file("src/main/java")
                if (srcDir.exists()) {
                    val forbiddenTokens = mutableListOf(
                        "javafx.print",
                        "javax.print",
                        "java.awt.print"
                    )
                    if (project.path.startsWith(":modules:") || project.path == ":sdk:convertit-sdk-api") {
                        forbiddenTokens.addAll(
                            listOf(
                                "java.net.http.HttpClient",
                                "java.net.Socket",
                                "java.util.prefs.Preferences"
                            )
                        )
                    }
                    srcDir.walkTopDown().filter { it.isFile && it.extension == "java" }.forEach { javaFile ->
                        val content = javaFile.readText(Charsets.UTF_8)
                        forbiddenTokens.forEach { token ->
                            if (content.contains(token)) {
                                throw GradleException(
                                    "SECURITY/REQUIREMENT VIOLATION in ${javaFile.relativeTo(rootDir)}: " +
                                        "Forbidden API reference '$token' detected."
                                )
                            }
                        }
                    }
                }
            }
        }

        tasks.named("check") {
            dependsOn("verifyForbiddenApis")
        }
    }
}
