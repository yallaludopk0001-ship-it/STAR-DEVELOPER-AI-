package com.stardeveloperai.app

import org.eclipse.jgit.api.Git
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider
import java.io.File

/**
 * App-owned Git operations backed by JGit. No Termux service, shell process,
 * or native executable is required. Credentials are supplied per operation
 * and are never persisted or included in returned messages.
 */
internal object GitWorkspace {
    data class RepositoryStatus(
        val clean: Boolean,
        val branch: String?,
        val added: Int,
        val changed: Int,
        val removed: Int,
        val untracked: Int
    )

    fun cloneRepository(
        workspace: File,
        directoryName: String,
        remoteUrl: String,
        accessToken: String? = null
    ): File {
        validateDirectoryName(directoryName)
        val uri = java.net.URI(remoteUrl)
        require(uri.scheme.equals("https", ignoreCase = true)) {
            "Git remote must use HTTPS"
        }
        require(!uri.userInfo.orEmpty().contains(":")) {
            "Do not place credentials inside the Git URL"
        }
        require(uri.host != null) { "Invalid Git remote URL" }

        val root = workspace.canonicalFile
        check(root.mkdirs() || root.isDirectory) { "Cannot create workspace" }
        val destination = File(root, directoryName).canonicalFile
        check(destination.parentFile == root) { "Repository path escapes workspace" }
        check(!destination.exists()) { "Destination already exists" }

        val credentials = accessToken?.takeIf { it.isNotBlank() }?.let {
            UsernamePasswordCredentialsProvider("x-access-token", it)
        }
        try {
            Git.cloneRepository()
                .setURI(remoteUrl)
                .setDirectory(destination)
                .setCredentialsProvider(credentials)
                .setCloneAllBranches(false)
                .call()
                .use { }
            return destination
        } catch (error: Exception) {
            destination.deleteRecursively()
            throw IllegalStateException(
                "Git clone failed: " + (error.message ?: error.javaClass.simpleName)
                    .take(240),
                error
            )
        }
    }

    fun status(workspace: File, directoryName: String): RepositoryStatus {
        validateDirectoryName(directoryName)
        val root = workspace.canonicalFile
        val repositoryDir = File(root, directoryName).canonicalFile
        check(repositoryDir.parentFile == root) { "Repository path escapes workspace" }
        check(repositoryDir.isDirectory) { "Repository folder does not exist" }

        Git.open(repositoryDir).use { git ->
            val status = git.status().call()
            return RepositoryStatus(
                clean = status.isClean,
                branch = git.repository.branch,
                added = status.added.size + status.changed.size,
                changed = status.modified.size + status.missing.size,
                removed = status.removed.size,
                untracked = status.untracked.size
            )
        }
    }

    private fun validateDirectoryName(name: String) {
        require(name.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,79}"))) {
            "Invalid repository directory name"
        }
        require(name != "." && name != "..") { "Invalid repository directory name" }
    }
}
