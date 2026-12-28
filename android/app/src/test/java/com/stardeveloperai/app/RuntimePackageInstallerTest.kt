package com.stardeveloperai.app

import org.junit.Assert.assertThrows
import org.junit.Test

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
}
