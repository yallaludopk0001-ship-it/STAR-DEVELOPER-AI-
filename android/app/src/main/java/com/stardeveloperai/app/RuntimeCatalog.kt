package com.stardeveloperai.app

/**
 * App-bundled allowlist for runtime packages.
 *
 * Entries must be added only after publishing an immutable HTTPS artifact and
 * independently verifying its SHA-256. Empty means no package is currently
 * approved; the UI must never imply that a runtime can already be installed.
 */
internal object RuntimeCatalog {
    data class Entry(
        val id: String,
        val version: String,
        val supportedAbis: Set<String>,
        val downloadBytes: Long,
        val extractedBytes: Long,
        val sha256: String,
        val downloadUrl: String
    ) {
        fun requiredFreeBytes(): Long {
            require(downloadBytes > 0 && extractedBytes > 0)
            // Keep room for archive, extracted tree and a 20% safety margin.
            val workingBytes = Math.addExact(downloadBytes, extractedBytes)
            return Math.addExact(workingBytes, workingBytes / 5)
        }

        fun supports(deviceAbis: Array<String>): Boolean =
            deviceAbis.any { it in supportedAbis }
    }

    // No artifacts are approved yet. Do not populate from project/model data.
    val verifiedPackages: List<Entry> = emptyList()

    fun summary(deviceAbis: Array<String>, availableBytes: Long): String {
        val architecture = when {
            deviceAbis.any { it == "arm64-v8a" } -> "ARM64 supported by device"
            else -> "No approved runtime architecture for this device"
        }
        if (verifiedPackages.isEmpty()) {
            return "$architecture. Catalog is empty: no runtime download is enabled. " +
                "Storage available: ${formatBytes(availableBytes)}. " +
                "A package-specific storage estimate will appear after an artifact is verified."
        }
        val compatible = verifiedPackages.filter { it.supports(deviceAbis) }
        if (compatible.isEmpty()) {
            return "$architecture. No catalog package matches this device ABI."
        }
        val required = compatible.minOf { it.requiredFreeBytes() }
        return "$architecture. Minimum free space required: ${formatBytes(required)}. " +
            "Available: ${formatBytes(availableBytes)}. " +
            if (availableBytes >= required) "Storage check passed." else "Not enough free storage."
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var index = -1
        do { value /= 1024.0; index++ } while (value >= 1024.0 && index < units.lastIndex)
        return String.format(java.util.Locale.US, "%.1f %s", value, units[index.coerceAtMost(units.lastIndex)])
    }
}
