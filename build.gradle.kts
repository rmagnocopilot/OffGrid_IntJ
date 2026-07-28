plugins {
    java
    id("org.jetbrains.intellij.platform") version "2.18.1"
}

group = providers.gradleProperty("pluginGroup").get()
version = providers.gradleProperty("pluginVersion").get()

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        intellijIdea(providers.gradleProperty("platformVersion"))
    }

    implementation("com.google.code.gson:gson:2.11.0")

    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly("junit:junit:4.13.2")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

tasks {
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(17)
    }

    test {
        useJUnitPlatform()
    }
}

intellijPlatform {
    pluginConfiguration {
        name = providers.gradleProperty("pluginName")
        version = providers.gradleProperty("pluginVersion")

        description = """
            Assistente local para IntelliJ IDEA com modelos GGUF, chat e modo agente.
            Baixa os modelos 3B/7B pelo GitHub, pesquisa o projeto e aplica alterações
            com proteção de escrita em node_modules, .git, .idea, target e build.
        """.trimIndent()

        ideaVersion {
            // 241 = IntelliJ IDEA 2024.1, cujo runtime é Java 17.
            // Sem untilBuild: o plugin também pode ser instalado em versões posteriores,
            // desde que o Plugin Verifier não encontre incompatibilidades de API.
            sinceBuild = "241"
        }

        vendor {
            name = "rmagnocopilot"
            url = "https://github.com/rmagnocopilot"
        }
    }
}
