import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "2.4.20"
    id("org.jetbrains.intellij.platform") version "2.18.1"
}

group = "io.github.black1552"
version = "0.2.17"

kotlin {
    // Pin the toolchain rather than inheriting it. The IntelliJ Platform plugin otherwise
    // derives it from the JBR bundled with `platformLocalPath`, which is now 25 - and a 25
    // toolchain against the 21 target below fails as "Inconsistent JVM-target compatibility".
    jvmToolchain(21)

    compilerOptions {
        jvmTarget = JvmTarget.JVM_21
        // Stay within the stdlib API that the IDE itself ships.
        apiVersion = KotlinVersion.KOTLIN_2_2
        languageVersion = KotlinVersion.KOTLIN_2_2
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
}

repositories {
    maven("https://maven.aliyun.com/repository/public")
    maven("https://maven.aliyun.com/repository/central")
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        val localPath = providers.gradleProperty("platformLocalPath").orNull
        if (!localPath.isNullOrBlank()) {
            local(localPath)
        } else {
            create(
                providers.gradleProperty("platformType"),
                providers.gradleProperty("platformVersion"),
            )
        }

        // gopls is driven through LSP4IJ, so we compile against it and drop it
        // into the sandbox used by `runIde`.
        plugin("com.redhat.devtools.lsp4ij", providers.gradleProperty("lsp4ijVersion").get())

        // Optional integration: compile against Rainbow Brackets Lite's BracePairProvider API.
        // The plugin is not bundled; plugin.xml only declares an optional <depends>.
        plugin("izhangzhihao.rainbow.brackets.lite", "1.3.0")

        pluginVerifier()
    }

    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    useJUnit()
}

intellijPlatform {
    buildSearchableOptions = false

    pluginConfiguration {
        ideaVersion {
            sinceBuild = providers.gradleProperty("pluginSinceBuild")
            // No upper bound: do not break on every IDE update.
            untilBuild = provider { null }
        }
    }

    pluginVerification {
        ides {
            // Verify against the IDE this build targets; falls back to the IDEs
            // JetBrains recommends when no local installation is configured.
            val localPath = providers.gradleProperty("platformLocalPath").orNull
            if (!localPath.isNullOrBlank()) local(file(localPath)) else recommended()
        }
    }
}
