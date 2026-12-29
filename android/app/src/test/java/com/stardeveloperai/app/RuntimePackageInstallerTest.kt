package com.stardeveloperai.app

import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RuntimePackageInstallerTest {
    private fun spec(
        id: String = "python",
        version: String = "3.12.1",
        url: String = "https://github.com/example/runtime.zip",
        sha: String = "a".repeat(64),
        downloadLimit: Long = 100_000,
        extractLimit: Long = 500_000,
        entries: Int = 100
    ) = RuntimePackageInstaller.PackageSpec(
        id, version, url, sha, downloadLimit, extractLimit, entries
    )

    @Test
    fun acceptsValidPinnedHttpsPackage() {
        RuntimePackageInstaller.validate(spec())
    }

    @Test
    fun rejectsNonHttpsDownloads() {
        assertThrows(IllegalArgumentException::class.java) {
            RuntimePackageInstaller.validate(spec(url = "http://example.com/runtime.zip"))
        }
    }

    @Test
    fun rejectsMissingOrMalformedChecksum() {
        assertThrows(IllegalArgumentException::class.java) {
            RuntimePackageInstaller.validate(spec(sha = "not-a-checksum"))
        }
    }

    @Test
    fun rejectsUnsafePackageIdentifiers() {
        assertThrows(IllegalArgumentException::class.java) {
            RuntimePackageInstaller.validate(spec(id = "../outside"))
        }
    }

    @Test
    fun rejectsInvalidResourceLimits() {
        assertThrows(IllegalArgumentException::class.java) {
            RuntimePackageInstaller.validate(spec(downloadLimit = 0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            RuntimePackageInstaller.validate(spec(entries = 0))
        }
    }

    private fun archive(vararg entries: Pair<String, String>): File {
        val file = File.createTempFile("star-runtime-test", ".zip")
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, value) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(value.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return file
    }

    @Test
    fun rejectsDuplicateArchivePaths() {
        val zip = archive("tool.txt" to "first", "./tool.txt" to "second")
        val target = createTempDir(prefix = "star-runtime-target")
        try {
            assertThrows(IllegalStateException::class.java) {
                RuntimePackageInstaller.extractSafely(zip, target, 10_000, 10)
            }
        } finally {
            zip.delete()
            target.deleteRecursively()
        }
    }

    @Test
    fun rejectsInstallerOwnedMarkerInArchive() {
        val zip = archive(".star-installed" to "forged")
        val target = createTempDir(prefix = "star-runtime-target")
        try {
            assertThrows(IllegalStateException::class.java) {
                RuntimePackageInstaller.extractSafely(zip, target, 10_000, 10)
            }
        } finally {
            zip.delete()
            target.deleteRecursively()
        }
    }

    @Test
    fun rejectsArchivePathTraversal() {
        val zip = archive("../outside.txt" to "escape")
        val target = createTempDir(prefix = "star-runtime-target")
        try {
            assertThrows(IllegalStateException::class.java) {
                RuntimePackageInstaller.extractSafely(zip, target, 10_000, 10)
            }
        } finally {
            zip.delete()
            target.deleteRecursively()
        }
    }

}
