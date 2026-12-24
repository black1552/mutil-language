import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "2.4.20"
    id("org.jetbrains.intellij.platform") version "2.18.1"
}

group = "io.github.black1552"
version = "0.3.1"

kotlin {
    // 固定工具链，而不是继承它。否则 IntelliJ Platform 插件会根据
    // `platformLocalPath` 自带的 JBR 推导工具链，而它现在是 25 —— 用 25 的工具链
    // 编译下面 21 的目标会报 "Inconsistent JVM-target compatibility"。
    jvmToolchain(21)

    compilerOptions {
        jvmTarget = JvmTarget.JVM_21
        // 保持在 IDE 自身附带的标准库 API 范围内。
        apiVersion = KotlinVersion.KOTLIN_2_2
        languageVersion = KotlinVersion.KOTLIN_2_2
        // 不为接口默认方法生成合成的兼容桥接方法：
        // 否则 Kotlin 会生成已弃用的 `handleClick(Editor, ...)` 桥接方法。
        freeCompilerArgs.add("-jvm-default=no-compatibility")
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

        // gopls 通过 LSP4IJ 驱动，因此我们针对它编译，并将其放入
        // `runIde` 使用的沙箱中。
        plugin("com.redhat.devtools.lsp4ij", providers.gradleProperty("lsp4ijVersion").get())

        // 可选集成：针对 Rainbow Brackets Lite 的 BracePairProvider API 编译。
        // 该插件不会被打包，plugin.xml 只声明了一个可选的 <depends>。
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
            // 不设上限：避免每次 IDE 更新都导致不兼容。
            untilBuild = provider { null }
        }
    }

    pluginVerification {
        ides {
            // 针对本次构建所面向的 IDE 进行验证；未配置本地安装时，
            // 回退到 JetBrains 推荐的 IDE。
            val localPath = providers.gradleProperty("platformLocalPath").orNull
            if (!localPath.isNullOrBlank()) local(file(localPath)) else recommended()
        }
    }
}
