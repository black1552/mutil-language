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
import com.intellij.openapi.roots.libraries.LibraryTable
import com.intellij.openapi.vfs.VfsUtilCore
import io.github.black1552.golang.lsp.GoToolchain
import java.io.File

/**
 * Publishes Go module sources, GOROOT sources and the Composer `vendor/` directory to the
 * IntelliJ project model as libraries, so they are listed under External Libraries.
 *
 * The libraries live on a **persistent** module. A non-persistent module is invisible to the
 * Project view's External Libraries node, which is why the earlier attempt did not display.
 * When the project already has a module (for example the module IntelliJ creates when opening
 * a directory), the libraries are attached to it instead of adding a second module.
 */
object GoLibrariesService {

    private val LOG = logger<GoLibrariesService>()

    const val MODULE_NAME: String = "multi-language-dependencies"
    const val GO_MODULES_LIBRARY: String = "Go Modules"
    const val GO_SDK_LIBRARY: String = "Go SDK"
    const val PHP_VENDOR_LIBRARY: String = "PHP Vendor"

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
        if (layout.moduleSourceDirs.isNotEmpty()) {
            replaceLibrary(module, GO_MODULES_LIBRARY, layout.moduleSourceDirs)
        }
        layout.goRootSources?.let { replaceLibrary(module, GO_SDK_LIBRARY, listOf(it)) }
        if (layout.phpVendorDirs.isNotEmpty()) {
            replaceLibrary(module, PHP_VENDOR_LIBRARY, layout.phpVendorDirs)
        }

        // Log the committed model so External Libraries can be verified from idea.log without
        // a screenshot: the module's library table and its library order entries.
        val readModel = ModuleRootManager.getInstance(module).modifiableModel
        val libraries = try {
            readModel.moduleLibraryTable.libraries
                .joinToString { library -> "${library.name}(${library.getUrls(OrderRootType.SOURCES).size})" }
        } finally {
            readModel.dispose()
        }
        val entries = ModuleRootManager.getInstance(module).orderEntries
            .filterIsInstance<LibraryOrderEntry>()
            .joinToString { entry -> entry.libraryName ?: "?" }
        LOG.info(
            "External Libraries updated in module '${module.name}': " +
                "${layout.moduleSourceDirs.size} Go module directories in '$GO_MODULES_LIBRARY'" +
                (layout.goRootSources?.let { ", GOROOT in '$GO_SDK_LIBRARY'" } ?: "") +
                (if (layout.phpVendorDirs.isNotEmpty()) ", ${layout.phpVendorDirs.size} PHP vendor in '$PHP_VENDOR_LIBRARY'" else "") +
                "; libraries [$libraries]; order entries [$entries]",
        )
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

    private fun replaceLibrary(module: Module, name: String, roots: List<File>) {
        val wanted = roots.map { VfsUtilCore.pathToUrl(it.absolutePath) }.distinct()
        val rootModel = ModuleRootManager.getInstance(module).modifiableModel
        var tableModel: LibraryTable.ModifiableModel? = null
        try {
            tableModel = rootModel.moduleLibraryTable.modifiableModel
            val library = tableModel.getLibraryByName(name) ?: tableModel.createLibrary(name)
            val libraryModel = library.modifiableModel
            // The Project view's "External Libraries" node only renders CLASSES roots; a
            // library with SOURCES roots only is silently invisible there. Register every
            // directory as both a class root (so the tree shows it) and a source root (so
            // navigation and sources still work), which is what GoLand does for the module
            // cache.
            for (rootType in listOf(OrderRootType.CLASSES, OrderRootType.SOURCES)) {
                val current = libraryModel.getUrls(rootType).toSet()
                (current - wanted.toSet()).forEach { libraryModel.removeRoot(it, rootType) }
                (wanted.toSet() - current).forEach { libraryModel.addRoot(it, rootType) }
            }
            libraryModel.commit()
            tableModel.commit()
            tableModel = null
            rootModel.commit()
        } catch (t: Throwable) {
            tableModel?.dispose()
            rootModel.dispose()
            throw t
        }
    }
}
