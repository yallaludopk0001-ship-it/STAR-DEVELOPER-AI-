package com.stardeveloperai.app

import java.io.File

/**
 * Canonical-path checks shared by project import, editor, file manager and terminal.
 * Canonical paths resolve symbolic links before checking containment.
 */
internal object ProjectPathGuard {
    fun isWithin(parent: File, child: File): Boolean {
        val rootPath = parent.canonicalPath
        val childPath = child.canonicalPath
        return childPath == rootPath || childPath.startsWith(rootPath + File.separator)
    }

    fun isSafeChild(root: File, child: File): Boolean {
        val canonicalRoot = root.canonicalFile
        val canonicalChild = child.canonicalFile
        return canonicalChild != canonicalRoot && isWithin(canonicalRoot, canonicalChild)
    }
}
