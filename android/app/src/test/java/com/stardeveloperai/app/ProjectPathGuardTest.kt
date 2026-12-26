package com.stardeveloperai.app

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectPathGuardTest {
    @Test
    fun acceptsRootAndNestedChildren() {
        val root = Files.createTempDirectory("star-project").toFile()
        try {
            val nested = File(root, "src/main")
            assertTrue(nested.mkdirs())
            assertTrue(ProjectPathGuard.isWithin(root, root))
            assertTrue(ProjectPathGuard.isWithin(root, nested))
            assertTrue(ProjectPathGuard.isSafeChild(root, nested))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsSiblingWithSharedNamePrefix() {
        val parent = Files.createTempDirectory("star-parent").toFile()
        val sibling = File(parent.parentFile, parent.name + "-outside")
        try {
            assertTrue(sibling.mkdirs())
            assertFalse(ProjectPathGuard.isWithin(parent, sibling))
            assertFalse(ProjectPathGuard.isSafeChild(parent, sibling))
        } finally {
            parent.deleteRecursively()
            sibling.deleteRecursively()
        }
    }

    @Test
    fun rejectsParentTraversalOutsideRoot() {
        val root = Files.createTempDirectory("star-traversal").toFile()
        try {
            val escaped = File(root, "../outside").canonicalFile
            assertFalse(ProjectPathGuard.isWithin(root, escaped))
            assertFalse(ProjectPathGuard.isSafeChild(root, escaped))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun safeChildRejectsTheRootItself() {
        val root = Files.createTempDirectory("star-root").toFile()
        try {
            assertTrue(ProjectPathGuard.isWithin(root, root))
            assertFalse(ProjectPathGuard.isSafeChild(root, root))
        } finally {
            root.deleteRecursively()
        }
    }
}
