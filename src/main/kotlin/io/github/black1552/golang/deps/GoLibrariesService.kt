package io.github.black1552.golang.deps

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.module.EmptyModuleType
import com.intellij.openapi.module.Module
import com.intellij.openapi.module.ModuleManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.LibraryOrderEntry
import com.intellij.openapi.roots.ModuleRootManager
import com.intellij.openapi.roots.OrderRootType
import com.intellij.openapi.roots.libraries.Library
import com.intellij.openapi.roots.libraries.LibraryTable
import com.intellij.openapi.vfs.VfsUtilCore
import io.github.black1552.golang.lsp.GoToolchain
import java.io.File

/**
 * Publishes Go modules and the Composer `vendor/` directory to the IntelliJ project model, so
 * they are listed under External Libraries.
 *
 * One **library per Go module** is created, named exactly as the module appears in `go.mod`:
 * `github.com/gogf/gf/v2@v2.10.5`. The library table lives on a persistent module (a
 * non-persistent module is invisible to the Project view) and every directory is registered
 * as both a CLASSES and a SOURCES root (External Libraries renders CLASSES roots).
 */
object GoLibrariesService {

    private val LOG = logger<GoLibrariesService>()

    const val MODULE_NAME: String = "multi-language-dependencies"
    const val LEGACY_GO_MODULES_LIBRARY: String = "Go Modules"
    const val GO_SDK_LIBRARY: String = "Go SDK"
    const val PHP_VENDOR_LIBRARY: String = "PHP Vendor"

    /** How long to wait before the second, post-initialisation sync. */
    private const val SETTLE_DELAY_MS: Long = 10_000

    /**
     * Startup entry point: publishes the libraries now and then once more after the project
     * model has settled.
     *
     * The first sync can run while the project is still initialising (Project View init,
     * workspace-model sync are logged right after it); a later model reload may then redraw
     * External Libraries from the state before the libraries were added, which looks like the
     * tree "flashing" and losing the entries. Re-applying after a short delay makes the
     * libraries stick in the final model without the user having to reload the project.
     */
    fun scheduleStartupSync(project: Project) {
        scheduleSync(project)
        ApplicationManager.getApplication().executeOnPooledThread {
            try {
                Thread.sleep(SETTLE_DELAY_MS)
            } catch (_: InterruptedException) {
                return@executeOnPooledThread
            }
            if (!project.isDisposed) scheduleSync(project)
        }
    }

    /** Rebuilds the libraries on a pooled thread and commits the model under a write action. */
    fun scheduleSync(project: Project) {
        ApplicationManager.getApplication().executeOnPooledThread {
            if (project.isDisposed) return@executeOnPooledThread
            val layout = try {
                compute(project)
            } catch (t: Throwable) {
                LOG.warn("Could not compute the dependencies for ${project.name}", t)
                null
            } ?: return@executeOnPooledThread
            if (layout.isEmpty) return@executeOnPooledThread

            ApplicationManager.getApplication().invokeLater {
                if (project.isDisposed) return@invokeLater
                try {
                    WriteCommandAction.runWriteCommandAction(project) { apply(project, layout) }
                } catch (t: Throwable) {
                    LOG.warn("Could not update External Libraries for ${project.name}", t)
                }
            }
        }
    }

    private fun compute(project: Project): GoDependencyLayout? {
        val base = File(project.basePath ?: return null)
        val go = GoToolchain.findGo()?.toFile()
        return GoDependencies.load(go, base)
    }

    private fun apply(project: Project, layout: GoDependencyLayout) {
        val module = ensureModule(project) ?: return
        val rootModel = ModuleRootManager.getInstance(module).modifiableModel
        var tableModel: LibraryTable.ModifiableModel? = null
        try {
            tableModel = rootModel.moduleLibraryTable.modifiableModel

            // The previous plugin version used one aggregate library called "Go Modules".
            tableModel.getLibraryByName(LEGACY_GO_MODULES_LIBRARY)?.let { tableModel!!.removeLibrary(it) }

            val desiredModules = layout.modules.associateBy { it.libraryName }
            for ((name, goModule) in desiredModules) {
                replaceLibrary(tableModel, name, listOf(goModule.dir))
            }

            // Drop stale module libraries from earlier runs (module no longer required).
            val stale = tableModel.libraries.asSequence()
                .filter { library ->
                    val name = library.name
                    name != GO_SDK_LIBRARY && name != PHP_VENDOR_LIBRARY && name !in desiredModules
                }
                .filter { looksLikeGoModuleLibrary(it) }
                .toList()
            for (library in stale) {
                tableModel.removeLibrary(library)
            }

            if (layout.goRootSources != null) {
                replaceLibrary(tableModel, GO_SDK_LIBRARY, listOf(layout.goRootSources))
            } else {
                tableModel.getLibraryByName(GO_SDK_LIBRARY)?.let { tableModel!!.removeLibrary(it) }
            }
            if (layout.phpVendorDirs.isNotEmpty()) {
                replaceLibrary(tableModel, PHP_VENDOR_LIBRARY, layout.phpVendorDirs)
            } else {
                tableModel.getLibraryByName(PHP_VENDOR_LIBRARY)?.let { tableModel!!.removeLibrary(it) }
            }

            val libraryNames = tableModel.libraries.map { it.name }
            tableModel.commit()
            tableModel = null
            rootModel.commit()

            val entries = ModuleRootManager.getInstance(module).orderEntries
                .filterIsInstance<LibraryOrderEntry>()
                .size
            LOG.info(
                "External Libraries updated in module '${module.name}': " +
                    "${layout.modules.size} Go module librar(ies) named as in go.mod" +
                    (layout.goRootSources?.let { ", '$GO_SDK_LIBRARY'" } ?: "") +
                    (if (layout.phpVendorDirs.isNotEmpty()) ", '$PHP_VENDOR_LIBRARY'" else "") +
                    "; libraries=${libraryNames.size} ${libraryNames.take(5)}${if (libraryNames.size > 5) " ..." else ""}" +
                    "; order entries=$entries",
            )
        } catch (t: Throwable) {
            tableModel?.dispose()
            rootModel.dispose()
            throw t
        }
    }

    private fun looksLikeGoModuleLibrary(library: Library?): Boolean {
        if (library == null) return false
        val name = library.name ?: return false
        if (!name.contains("@v")) return false
        val urls = library.getUrls(OrderRootType.CLASSES) + library.getUrls(OrderRootType.SOURCES)
        return urls.any { url ->
            url.contains("/pkg/mod/") || url.contains("\\pkg\\mod\\")
        }
    }

    private fun replaceLibrary(
        tableModel: LibraryTable.ModifiableModel,
        name: String,
        roots: List<File>,
    ) {
        val wanted = roots.map { VfsUtilCore.pathToUrl(it.absolutePath) }.distinct()
        val library = tableModel.getLibraryByName(name) ?: tableModel.createLibrary(name)
        val libraryModel = library.modifiableModel
        try {
            for (rootType in listOf(OrderRootType.CLASSES, OrderRootType.SOURCES)) {
                val current = libraryModel.getUrls(rootType).toSet()
                (current - wanted.toSet()).forEach { libraryModel.removeRoot(it, rootType) }
                (wanted.toSet() - current).forEach { libraryModel.addRoot(it, rootType) }
            }
        } finally {
            libraryModel.commit()
        }
    }

    private fun ensureModule(project: Project): Module? {
        val manager = ModuleManager.getInstance(project)
        manager.modules.firstOrNull { it.name == MODULE_NAME }?.let { return it }
        // Attach to an existing module when there is one: it is already visible in the Project
        // view, so its External Libraries are rendered.
        manager.modules.firstOrNull()?.let { return it }
        return try {
            val base = project.basePath ?: return null
            val ideaDir = File(base, ".idea").apply { mkdirs() }
            val moduleFile = File(ideaDir, "$MODULE_NAME.iml")
            val model = manager.getModifiableModel()
            try {
                val module = model.newModule(moduleFile.absolutePath, EmptyModuleType.EMPTY_MODULE)
                model.commit()
                module
            } catch (t: Throwable) {
                model.dispose()
                throw t
            }
        } catch (t: Throwable) {
            LOG.warn("Could not create the '$MODULE_NAME' module in ${project.name}", t)
            null
        }
    }
}
