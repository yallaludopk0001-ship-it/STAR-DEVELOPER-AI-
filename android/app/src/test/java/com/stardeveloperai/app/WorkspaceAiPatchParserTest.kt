package com.stardeveloperai.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WorkspaceAiPatchParserTest {
    @Test
    fun parsesMultipleStarFileBlocksAndIgnoresOrdinaryCode() {
        val answer = """
            Here is the change:
            ```kotlin
            println("not a file proposal")
            ```
            ```star-file
            path: app/src/main/First.kt
            package demo
            class First
            ```
            ```star-file
            path: app/src/main/Second.kt
            package demo
            class Second
            ```
        """.trimIndent()

        val changes = WorkspaceAiPatchParser.parse(answer)
        assertEquals(2, changes.size)
        assertEquals("app/src/main/First.kt", changes[0].path)
        assertEquals("package demo\nclass First\n", changes[0].content)
        assertEquals("app/src/main/Second.kt", changes[1].path)
    }

    @Test
    fun rejectsMissingPathHeader() {
        val answer = "```star-file\npackage demo\n```"
        assertThrows(IllegalArgumentException::class.java) {
            WorkspaceAiPatchParser.parse(answer)
        }
    }

    @Test
    fun rejectsDuplicatePaths() {
        val answer = """
            ```star-file
            path: src/A.kt
            class A
            ```
            ```star-file
            path: src/A.kt
            class B
            ```
        """.trimIndent()
        assertThrows(IllegalArgumentException::class.java) {
            WorkspaceAiPatchParser.parse(answer)
        }
    }

    @Test
    fun rejectsMoreThanTwelveFiles() {
        val answer = (1..13).joinToString("\n") { index ->
            "```star-file\npath: src/File$index.kt\nclass File$index\n```"
        }
        assertThrows(IllegalArgumentException::class.java) {
            WorkspaceAiPatchParser.parse(answer)
        }
    }
}
