package com.stardeveloperai.app

import java.io.File
import java.security.MessageDigest

/**
 * Safe local file tools for the in-app coding agent.
 * All paths are repository-relative and confined to the selected cloned repository.
 * Writes are staged as proposals; applyProposal must be called only after user approval.
 */
internal class WorkspaceAiTools(
    workspace: File,
    repositoryFolder: String
) {
    private val root: File

    init {
        require(repositoryFolder.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,79}"))) {
            "Invalid repository folder"
        }
        val workspaceRoot = workspace.canonicalFile
        root = File(workspaceRoot, repositoryFolder).canonicalFile
        require(root.parentFile == workspaceRoot && root.isDirectory) {
            "Repository is not inside the app workspace"
        }
        require(File(root, ".git").exists()) { "Selected folder is not a Git repository" }
    }

    data class FileEntry(val path: String, val directory: Boolean, val bytes: Long)
    data class Proposal(val path: String, val content: String, val previousSha256: String?)

    /** Returns a bounded, sorted repository file listing. .git and generated folders are excluded. */
    fun listFiles(maxEntries: Int = 500): List<FileEntry> {
        require(maxEntries in 1..2000)
        val result = mutableListOf<FileEntry>()
        root.walkTopDown()
            .onEnter { directory ->
                val rel = relative(directory)
                directory == root || (rel != ".git" && rel != "build" && rel != ".gradle" &&
                    !rel.split('/').any { it == ".git" })
            }
            .filter { it != root }
            .take(maxEntries)
            .forEach { file ->
                if (isInside(file)) result += FileEntry(relative(file), file.isDirectory, if (file.isFile) file.length() else 0L)
            }
        return result
    }

    /** Reads UTF-8 text only, with a strict per-file size limit. */
    fun readFile(path: String, maxBytes: Int = 256 * 1024): String {
        require(maxBytes in 1..512 * 1024)
        val file = resolve(path)
        require(file.isFile) { "File does not exist" }
        require(file.length() <= maxBytes) { "File exceeds the read limit" }
        require(file.extension.lowercase() !in BINARY_EXTENSIONS) { "Binary files cannot be read as text" }
        return file.readText(Charsets.UTF_8)
    }

    /** Creates a proposal without changing the repository. */
    fun proposeWrite(path: String, newContent: String): Proposal {
        val file = resolve(path)
        require(file.extension.lowercase() !in BINARY_EXTENSIONS) { "Binary file writes are not supported" }
        require(newContent.toByteArray(Charsets.UTF_8).size <= MAX_WRITE_BYTES) { "Proposed file exceeds 512 KB" }
        val previous = if (file.isFile) {
            require(file.length() <= MAX_WRITE_BYTES) { "Existing file exceeds write limit" }
            sha256(file.readBytes())
        } else null
        return Proposal(relative(file), newContent, previous)
    }

    /** Creates a validated set of proposals without changing any file. */
    fun proposeWrites(changes: List<Pair<String, String>>): List<Proposal> {
        require(changes.isNotEmpty() && changes.size <= 12) { "A change set must contain 1 to 12 files" }
        val normalized = changes.map { (path, content) -> proposeWrite(path, content) }
        require(normalized.map { it.path }.distinct().size == normalized.size) { "Duplicate file paths in change set" }
        return normalized
    }

    /** Applies a previously reviewed proposal, refusing if the file changed since proposal creation. */
    fun applyProposal(proposal: Proposal) {
        val file = resolve(proposal.path)
        check(!file.isDirectory) { "A directory cannot be replaced by a file" }
        val current = if (file.isFile) sha256(file.readBytes()) else null
        check(current == proposal.previousSha256) { "File changed after proposal; review a fresh proposal" }
        require(proposal.content.toByteArray(Charsets.UTF_8).size <= MAX_WRITE_BYTES)
        check(file.parentFile.mkdirs() || file.parentFile.isDirectory) { "Cannot create parent directory" }
        val temp = File(file.parentFile, file.name + ".star-agent-tmp")
        val backup = File(file.parentFile, file.name + ".star-agent-backup")
        try {
            check(!temp.exists() && !backup.exists()) { "A previous file operation needs cleanup" }
            temp.writeText(proposal.content, Charsets.UTF_8)
            if (file.exists()) {
                check(file.renameTo(backup)) { "Cannot safely stage the original file" }
            }
            if (!temp.renameTo(file)) {
                if (backup.exists() && !backup.renameTo(file)) {
                    error("Install failed and original file could not be restored; backup remains at ${backup.name}")
                }
                error("Cannot install proposed file; original content was preserved")
            }
            if (backup.exists() && !backup.delete()) {
                // New file is installed; leave the backup rather than risking the saved file.
            }
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    private fun resolve(relativePath: String): File {
        require(relativePath.isNotBlank() && !relativePath.startsWith("/") && !relativePath.contains('\\')) {
            "Path must be repository-relative"
        }
        val file = File(root, relativePath).canonicalFile
        require(file != root && isInside(file)) { "Path escapes repository" }
        require(!relative(file).split('/').any { it == ".git" }) { "Git metadata is protected" }
        return file
    }

    private fun isInside(file: File): Boolean = file.canonicalFile.toPath().startsWith(root.toPath())
    private fun relative(file: File): String = file.canonicalFile.relativeTo(root).invariantSeparatorsPath
    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }

    companion object {
        private const val MAX_WRITE_BYTES = 512 * 1024
        private val BINARY_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp", "apk", "aab", "jar", "class", "so", "zip", "pdf", "db")
    }
}
