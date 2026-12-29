package com.stardeveloperai.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeCatalogTest {
    private fun entry() = RuntimeCatalog.Entry(
        id = "native-tools",
        version = "1.0.0",
        supportedAbis = setOf("arm64-v8a"),
        downloadBytes = 10_000,
        extractedBytes = 20_000,
        sha256 = "a".repeat(64),
        downloadUrl = "https://example.org/native-tools.zip"
    )

    @Test
    fun currentCatalogDoesNotAdvertiseUnverifiedPackages() {
        assertTrue(RuntimeCatalog.verifiedPackages.isEmpty())
        assertTrue(RuntimeCatalog.summary(arrayOf("arm64-v8a"), 1_000_000).contains("no runtime download is enabled"))
    }

    @Test
    fun packageRequiresMatchingDeviceAbi() {
        assertTrue(entry().supports(arrayOf("arm64-v8a", "armeabi-v7a")))
        assertFalse(entry().supports(arrayOf("armeabi-v7a")))
    }

    @Test
    fun requiredStorageIncludesArchiveExtractedTreeAndMargin() {
        assertEquals(36_000L, entry().requiredFreeBytes())
    }
}
