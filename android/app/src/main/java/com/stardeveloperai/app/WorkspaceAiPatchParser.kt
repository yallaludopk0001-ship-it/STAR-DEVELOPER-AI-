package com.stardeveloperai.app

/**
 * Parses the explicit multi-file format emitted by the coding assistant.
 *
 * Example:
 * ```star-file
 * path: app/src/main/Example.kt
 * package example
 * class Example
 * ```
 *
 * Ordinary code fences are intentionally ignored.
 */
internal object WorkspaceAiPatchParser {
    data class Change(val path: String, val content: String)

    private val blockPattern = Regex("(?s)```star-file\\s*\\n(.*?)```")

    fun parse(answer: String, maxFiles: Int = 12): List<Change> {
        require(maxFiles in 1..12)
        val changes = blockPattern.findAll(answer).map { match ->
            val body = match.groupValues[1]
            val firstLineEnd = body.indexOf('\\n')
            require(firstLineEnd > 0) { "Each star-file block must start with 'path: relative/file'" }
            val header = body.substring(0, firstLineEnd).trim()
            require(header.startsWith("path:", ignoreCase = true)) {
                "Each star-file block must start with 'path: relative/file'"
            }
            val path = header.substringAfter(':').trim()
            require(path.isNotBlank()) { "A file path is missing in a star-file block" }
            Change(path, body.substring(firstLineEnd + 1).trimEnd() + "\\n")
        }.toList()
        require(changes.isNotEmpty()) { "No multi-file blocks found. Ask the AI to return star-file blocks." }
        require(changes.size <= maxFiles) { "The AI proposed more than $maxFiles files; split the task into smaller changes." }
        require(changes.map { it.path }.distinct().size == changes.size) { "The AI returned duplicate file paths." }
        return changes
    }
}
