package io.github.black1552.lua

import com.google.gson.JsonParser
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.SystemInfo
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

private const val LUA_NOTIFICATION_GROUP = "Multi Language"

/** 关于 Lua 工具链的通知，显示在插件共享的 "Multi Language" 通知气泡上。 */
object LuaNotifications {

    fun info(project: Project?, title: String, content: String) =
        notify(project, title, content, NotificationType.INFORMATION)

    fun error(project: Project?, title: String, content: String) =
        notify(project, title, content, NotificationType.ERROR)

    private fun notify(project: Project?, title: String, content: String, type: NotificationType) {
        NotificationGroupManager.getInstance()
            .getNotificationGroup(LUA_NOTIFICATION_GROUP)
            .createNotification(title, content, type)
            .notify(project)
    }
}

/**
 * 下载并安装最新版本的 LuaLS。
 *
 * 安装器向 GitHub 查询最新发布版本，下载适用于当前平台的资源包，
 * 将其解压到最终位置旁边的暂存目录，最后才替换到目标位置。
 * 在 Windows 上，该位置是 `%LOCALAPPDATA%\Programs\lua-language-server`，
 * 压缩包是官方的 `win32-x64.zip`；在 macOS 和 Linux 上，官方 `.tar.gz` 使用系统的 `tar` 解包。
 * 整个任务在可取消的后台任务中运行，
 * 并通过 "Multi Language" 通知组报告成功或失败的步骤。
 *
 * 无论是 GitHub API 调用还是资源下载，
 * 都会遵循 `HTTPS_PROXY` / `HTTP_PROXY`（及其小写形式），
 * 因为发布包的下载往往正是配置代理的原因。
 */
object LuaServerInstaller {

    private val LOG = logger<LuaServerInstaller>()

    private const val RELEASES_API = "https://api.github.com/repos/LuaLS/lua-language-server/releases/latest"
    private const val DOWNLOAD_BASE = "https://github.com/LuaLS/lua-language-server/releases/download"
    private const val FALLBACK_VERSION = "3.19.4"
    private const val MAX_REDIRECTS = 6
    private const val INSTALL_TIMEOUT_MS = 5 * 60 * 1000

    fun install(project: Project?) {
        if (assetSuffix() == null) {
            LuaNotifications.error(
                project,
                "LuaLS installation is not supported on this platform",
                "Download LuaLS from https://github.com/LuaLS/lua-language-server/releases and " +
                    "make the lua-language-server executable available on the PATH.",
            )
            return
        }

        ProgressManager.getInstance().run(object : Task.Backgroundable(project, "Installing Lua Language Server", true) {
            override fun run(indicator: ProgressIndicator) {
                try {
                    installLuaLs(indicator)
                    LuaNotifications.info(
                        project,
                        "LuaLS installed",
                        "The Lua language server is ready at <b>" +
                            escapeHtml(LuaToolchain.installDirectory().resolve("bin").toString()) +
                            "</b>. If a Lua file was already open, restart the language server or " +
                            "reopen the file so the new installation is used.",
                    )
                } catch (e: ProcessCanceledException) {
                    throw e
                } catch (e: Exception) {
                    LOG.warn("LuaLS installation failed", e)
                    LuaNotifications.error(
                        project,
                        "Could not install LuaLS",
                        escapeHtml(e.message ?: e.toString()).takeLast(1500),
                    )
                }
            }
        })
    }

    private fun installLuaLs(indicator: ProgressIndicator) {
        val release = fetchLatestRelease(indicator)
        val suffix = assetSuffix() ?: throw IOException("Unsupported operating system")
        val asset = release.assets.firstOrNull { it.name.endsWith(suffix) }
            ?: throw IOException(
                "LuaLS ${release.version} does not publish an asset ending in '$suffix'. " +
                    "Download a release manually from https://github.com/LuaLS/lua-language-server/releases.",
            )

        val workDir = Files.createTempDirectory("multi-language-luals-")
        try {
            val archive = workDir.resolve(asset.name)
            indicator.isIndeterminate = false
            indicator.text = "Downloading LuaLS ${release.version}"
            indicator.fraction = 0.0
            download(asset.url, archive, indicator)

            indicator.isIndeterminate = true
            indicator.text = "Extracting LuaLS ${release.version}"

            val destination = LuaToolchain.installDirectory().toAbsolutePath().normalize()
            val parent = destination.parent ?: throw IOException("LuaLS destination has no parent directory: $destination")
            Files.createDirectories(parent)
            val staging = parent.resolve(destination.fileName.toString() + ".installing")
            deleteRecursively(staging)
            Files.createDirectories(staging)
            try {
                extract(asset.name, archive, staging)
                val executable = staging.resolve("bin").resolve(LuaToolchain.executableName())
                if (!Files.isRegularFile(executable)) {
                    throw IOException(
                        "The downloaded archive did not contain bin/${LuaToolchain.executableName()}: ${asset.name}",
                    )
                }
                replaceInstallation(staging, destination, indicator)
            } finally {
                deleteRecursively(staging)
            }

            val installed = destination.resolve("bin").resolve(LuaToolchain.executableName())
            if (!Files.isRegularFile(installed)) {
                throw IOException("LuaLS was extracted but $installed was not found")
            }
            LOG.info("Installed LuaLS ${release.version} to $destination")
        } finally {
            deleteRecursively(workDir)
        }
    }

    private data class Asset(val name: String, val url: String)

    private data class Release(val version: String, val assets: List<Asset>)

    /**
     * 向 GitHub API 查询最新发布版本。如果 API 无法访问或被限流，则使用一个固定版本，
     * 以便仍尝试下载（下载本身可能依然可用）。
     * 该回退版本有意选为安装器最近一次测试时使用的版本。
     */
    private fun fetchLatestRelease(indicator: ProgressIndicator): Release {
        indicator.isIndeterminate = true
        indicator.text = "Looking up the latest LuaLS release"
        return try {
            val json = JsonParser.parseString(readText(RELEASES_API)).asJsonObject
            val version = runCatching { json.get("tag_name").asString }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: return fallbackRelease()
            val assets = runCatching {
                json.getAsJsonArray("assets").mapNotNull { element ->
                    val obj = element.asJsonObject
                    val name = runCatching { obj.get("name").asString }.getOrNull() ?: return@mapNotNull null
                    val url = runCatching { obj.get("browser_download_url").asString }.getOrNull() ?: return@mapNotNull null
                    Asset(name, url)
                }
            }.getOrElse { emptyList() }
            if (assets.isEmpty()) fallbackRelease() else Release(version, assets)
        } catch (e: Exception) {
            LOG.warn("Could not query the latest LuaLS release; falling back to $FALLBACK_VERSION: ${e.message}")
            fallbackRelease()
        }
    }

    private fun fallbackRelease(): Release {
        val names = listOf(
            "lua-language-server-$FALLBACK_VERSION-win32-x64.zip",
            "lua-language-server-$FALLBACK_VERSION-win32-ia32.zip",
            "lua-language-server-$FALLBACK_VERSION-linux-x64.tar.gz",
            "lua-language-server-$FALLBACK_VERSION-linux-arm64.tar.gz",
            "lua-language-server-$FALLBACK_VERSION-darwin-x64.tar.gz",
            "lua-language-server-$FALLBACK_VERSION-darwin-arm64.tar.gz",
        )
        return Release(FALLBACK_VERSION, names.map { Asset(it, "$DOWNLOAD_BASE/$FALLBACK_VERSION/$it") })
    }

    private fun assetSuffix(): String? {
        val arm64 = isArm64()
        return when {
            SystemInfo.isWindows -> "win32-x64.zip"
            SystemInfo.isMac -> if (arm64) "darwin-arm64.tar.gz" else "darwin-x64.tar.gz"
            SystemInfo.isLinux -> if (arm64) "linux-arm64.tar.gz" else "linux-x64.tar.gz"
            else -> null
        }
    }

    private fun isArm64(): Boolean {
        val arch = System.getProperty("os.arch").orEmpty().lowercase()
        return arch == "aarch64" || arch == "arm64"
    }

    private fun replaceInstallation(staging: Path, destination: Path, indicator: ProgressIndicator) {
        val backup = destination.resolveSibling(destination.fileName.toString() + ".old")
        deleteRecursively(backup)
        if (Files.exists(destination)) {
            indicator.text = "Replacing the existing LuaLS installation"
            try {
                Files.move(destination, backup)
            } catch (e: IOException) {
                throw IOException(
                    "Could not move the existing LuaLS installation out of the way. Is " +
                        "lua-language-server still running? (${e.message})",
                    e,
                )
            }
        }
        try {
            Files.move(staging, destination)
        } catch (e: IOException) {
            // 在报告失败之前把旧安装恢复回去。
            if (Files.exists(backup) && !Files.exists(destination)) {
                runCatching { Files.move(backup, destination) }
            }
            throw IOException("Could not move the new LuaLS installation into $destination: ${e.message}", e)
        }
        deleteRecursively(backup)
    }

    private fun extract(assetName: String, archive: Path, staging: Path) {
        when {
            assetName.endsWith(".zip", ignoreCase = true) -> unzip(archive, staging)
            assetName.endsWith(".tar.gz", ignoreCase = true) ||
                assetName.endsWith(".tgz", ignoreCase = true) -> untar(archive, staging)
            else -> throw IOException("Unsupported LuaLS archive format: $assetName")
        }
    }

    /** 解压 zip 压缩包，并拒绝会逃逸出暂存目录的条目。 */
    private fun unzip(archive: Path, destination: Path) {
        val root = destination.toAbsolutePath().normalize()
        ZipInputStream(Files.newInputStream(archive)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val target = root.resolve(entry.name).normalize()
                if (!target.startsWith(root)) {
                    throw IOException("Refusing to extract an entry outside the installation directory: ${entry.name}")
                }
                if (entry.isDirectory) {
                    Files.createDirectories(target)
                } else {
                    target.parent?.let { Files.createDirectories(it) }
                    Files.copy(zip, target, StandardCopyOption.REPLACE_EXISTING)
                }
                zip.closeEntry()
            }
        }
    }

    /**
     * macOS 和 Linux 的发布资源是 `.tar.gz`；macOS 和 Linux 总是自带能读取它们的 `tar`，
     * 因此插件中没有内置 tar 实现。
     */
    private fun untar(archive: Path, destination: Path) {
        val commandLine = GeneralCommandLine(
            "tar", "-xzf", archive.toString(), "-C", destination.toString(),
        ).withCharset(StandardCharsets.UTF_8)
        val output = CapturingProcessHandler(commandLine).runProcess(INSTALL_TIMEOUT_MS)
        if (output.exitCode != 0) {
            val details = output.stderr.ifBlank { output.stdout }.trim().takeLast(500)
            throw IOException("tar exited with code ${output.exitCode}: $details")
        }
    }

    private fun readText(url: String): String {
        val connection = connect(url)
        try {
            return connection.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun download(url: String, target: Path, indicator: ProgressIndicator) {
        val connection = connect(url)
        try {
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                Files.newOutputStream(target).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    while (true) {
                        if (indicator.isCanceled) throw ProcessCanceledException()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0) {
                            indicator.fraction = (downloaded.toDouble() / total.toDouble()).coerceIn(0.0, 0.99)
                        }
                    }
                }
            }
            if (total > 0) indicator.fraction = 1.0
        } finally {
            connection.disconnect()
        }
    }

    /**
     * 打开连接并手动跟随重定向。Java 的 [HttpURLConnection] 不会跟随 https -> http 重定向，
     * 而 GitHub 会把发布包下载重定向到单独的资源主机，因此自行处理 `Location`
     * 比使用内置的重定向跟随更可靠。
     */
    private fun connect(url: String): HttpURLConnection {
        var current = url
        for (attempt in 0 until MAX_REDIRECTS) {
            val connection = openConnection(URI(current).toURL())
            val code = try {
                connection.responseCode
            } catch (e: IOException) {
                connection.disconnect()
                throw e
            }
            when {
                code in 200..299 -> return connection
                code in 300..399 -> {
                    val location = connection.getHeaderField("Location")
                    connection.disconnect()
                    if (location.isNullOrBlank()) {
                        throw IOException("HTTP $code from $current without a Location header")
                    }
                    current = URI(current).resolve(location).toString()
                }
                else -> {
                    val details = runCatching {
                        connection.errorStream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }
                    }.getOrNull().orEmpty().trim().take(300)
                    connection.disconnect()
                    throw IOException("HTTP $code from $current" + if (details.isEmpty()) "" else ": $details")
                }
            }
        }
        throw IOException("Too many redirects while downloading from $url")
    }

    private fun openConnection(url: URL): HttpURLConnection {
        val proxy = proxyFromEnvironment()
        val raw = if (proxy != null) url.openConnection(proxy) else url.openConnection()
        val connection = raw as HttpURLConnection
        connection.connectTimeout = 20_000
        connection.readTimeout = 60_000
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("User-Agent", "multi-language-intellij-plugin")
        connection.setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream")
        return connection
    }

    /**
     * 从常见环境变量中读取代理设置。Java 只识别系统属性，不识别终端用户设置的代理变量，
     * 因此需要手动处理。
     */
    private fun proxyFromEnvironment(): Proxy? {
        val raw = listOf("HTTPS_PROXY", "https_proxy", "HTTP_PROXY", "http_proxy", "ALL_PROXY", "all_proxy")
            .firstNotNullOfOrNull { variable -> System.getenv(variable)?.takeIf { it.isNotBlank() } }
            ?: return null
        val normalized = if (raw.contains("://")) raw else "http://$raw"
        return try {
            val uri = URI(normalized)
            val scheme = uri.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") {
                LOG.warn("Ignoring unsupported proxy scheme for the LuaLS download: $scheme")
                return null
            }
            val host = uri.host ?: return null
            val port = if (uri.port > 0) uri.port else if (scheme == "https") 443 else 80
            Proxy(Proxy.Type.HTTP, InetSocketAddress(host, port))
        } catch (e: Exception) {
            LOG.warn("Ignoring malformed proxy setting for the LuaLS download: ${e.message}")
            null
        }
    }

    private fun deleteRecursively(path: Path) {
        if (Files.exists(path)) {
            path.toFile().deleteRecursively()
        }
    }

    private fun escapeHtml(text: String): String =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
