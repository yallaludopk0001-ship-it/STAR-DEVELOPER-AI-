package com.stardeveloperai.app

import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.HashSet
import java.util.zip.ZipInputStream

/**
 * Installs a versioned ZIP runtime into app-private storage.
 *
 * Call from a worker thread. A package is accepted only when its HTTPS download
 * matches a pinned SHA-256 digest. Extraction is bounded and rejects paths that
 * escape the temporary install directory. The caller must obtain package metadata
 * from a trusted, release-pinned manifest; never accept a checksum from an
 * untrusted project or model response.
 */
internal object RuntimePackageInstaller {
    data class PackageSpec(
        val id: String,
        val version: String,
        val downloadUrl: String,
        val sha256: String,
        val maxDownloadBytes: Long,
        val maxExtractedBytes: Long,
        val maxEntries: Int = 20_000
    )

    fun validate(spec: PackageSpec) {
        require(spec.id.matches(Regex("[a-z0-9][a-z0-9._-]{0,63}"))) { "Invalid package id" }
        require(spec.version.matches(Regex("[A-Za-z0-9][A-Za-z0-9._+-]{0,63}"))) { "Invalid package version" }
        val url = URL(spec.downloadUrl)
        require(url.protocol.equals("https", ignoreCase = true)) { "Runtime downloads must use HTTPS" }
        require(spec.sha256.matches(Regex("[a-fA-F0-9]{64}"))) { "A pinned SHA-256 digest is required" }
        require(spec.maxDownloadBytes in 1..(2L * 1024 * 1024 * 1024)) { "Invalid download limit" }
        require(spec.maxExtractedBytes in 1..(4L * 1024 * 1024 * 1024)) { "Invalid extraction limit" }
        require(spec.maxEntries in 1..100_000) { "Invalid archive entry limit" }
    }

    /** Returns the final installed directory. Existing versions are not overwritten. */
    fun installZip(appFilesDir: File, spec: PackageSpec): File {
        validate(spec)
        val runtimeRoot = File(appFilesDir, "star-runtime/packages").canonicalFile
        check(runtimeRoot.mkdirs() || runtimeRoot.isDirectory) { "Cannot create runtime directory" }
        val finalDir = File(runtimeRoot, "${spec.id}-${spec.version}").canonicalFile
        check(finalDir.parentFile == runtimeRoot) { "Invalid install destination" }
        if (File(finalDir, ".star-installed").isFile) return finalDir
        check(!finalDir.exists()) { "Incomplete destination already exists; remove it before retrying" }

        val download = File(appFilesDir, "cache/runtime-${spec.id}-${spec.version}.zip.part")
        check(download.parentFile?.mkdirs() == true || download.parentFile?.isDirectory == true) {
            "Cannot create download cache"
        }
        val staging = File(runtimeRoot, ".install-${spec.id}-${spec.version}-${System.nanoTime()}")
        try {
            downloadArchive(spec, download)
            check(sha256(download).equals(spec.sha256, ignoreCase = true)) {
                "Runtime checksum mismatch; package rejected"
            }
            check(staging.mkdirs()) { "Cannot create staging directory" }
            extractSafely(download, staging, spec.maxExtractedBytes, spec.maxEntries)
            File(staging, ".star-installed").writeText("${spec.id}\n${spec.version}\n")
            check(staging.renameTo(finalDir)) { "Could not atomically publish installed runtime" }
            return finalDir
        } finally {
            download.delete()
            staging.deleteRecursively()
        }
    }

    private fun downloadArchive(spec: PackageSpec, destination: File) {
        var currentUrl = URL(spec.downloadUrl)
        repeat(6) { redirectCount ->
            check(currentUrl.protocol.equals("https", ignoreCase = true)) {
                "Runtime download redirect must remain HTTPS"
            }
            val connection = currentUrl.openConnection() as HttpURLConnection
            connection.connectTimeout = 20_000
            connection.readTimeout = 60_000
            connection.instanceFollowRedirects = false
            try {
                connection.connect()
                val code = connection.responseCode
                if (code in 300..399) {
                    check(redirectCount < 5) { "Too many runtime download redirects" }
                    val location = connection.getHeaderField("Location")
                    check(!location.isNullOrBlank()) { "Runtime redirect has no destination" }
                    currentUrl = URL(currentUrl, location)
                    return@repeat
                }
                check(code in 200..299) { "Runtime download failed: HTTP $code" }
                val declared = connection.contentLengthLong
                check(declared <= spec.maxDownloadBytes) { "Runtime archive exceeds download limit" }
                BufferedInputStream(connection.inputStream).use { input ->
                    FileOutputStream(destination).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            check(total <= spec.maxDownloadBytes) { "Runtime archive exceeds download limit" }
                            output.write(buffer, 0, count)
                        }
                        output.fd.sync()
                    }
                }
                return
            } finally {
                connection.disconnect()
            }
        }
        error("Runtime download redirect limit reached")
    }

    internal fun extractSafely(zipFile: File, destination: File, maxBytes: Long, maxEntries: Int) {
        var extracted = 0L
        var entries = 0
        val seenPaths = HashSet<String>()
        ZipInputStream(BufferedInputStream(zipFile.inputStream())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries++
                check(entries <= maxEntries) { "Archive contains too many entries" }
                check(entry.name.isNotBlank() && entry.name != ".") { "Archive contains an empty path" }
                check(!entry.name.contains('\\') && !entry.name.contains('\u0000')) {
                    "Archive contains an invalid path character"
                }
                check(entry.name.trimEnd('/') != ".star-installed") {
                    "Archive cannot provide the installer-owned marker"
                }
                val output = File(destination, entry.name).canonicalFile
                val root = destination.canonicalFile
                check(output != root && output.path.startsWith(root.path + File.separator)) {
                    "Archive contains an unsafe path"
                }
                val relativePath = output.relativeTo(root).path
                check(seenPaths.add(relativePath)) { "Archive contains duplicate paths" }
                if (entry.isDirectory) {
                    check(!output.exists() || output.isDirectory) { "Archive path changes from file to directory" }
                    check(output.mkdirs() || output.isDirectory) { "Cannot create archive directory" }
                } else {
                    check(!output.exists() || output.isFile) { "Archive path changes from directory to file" }
                    check(output.parentFile?.mkdirs() == true || output.parentFile?.isDirectory == true) {
                        "Cannot create archive parent directory"
                    }
                    FileOutputStream(output).use { stream ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            extracted += count
                            check(extracted <= maxBytes) { "Extracted runtime exceeds size limit" }
                            stream.write(buffer, 0, count)
                        }
                    }
                }
                zip.closeEntry()
            }
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(Locale.US, it) }
    }
}
