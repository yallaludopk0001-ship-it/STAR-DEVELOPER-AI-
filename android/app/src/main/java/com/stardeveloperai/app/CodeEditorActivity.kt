package com.stardeveloperai.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.ClipboardManager
import android.content.ClipData
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.net.Uri
import android.text.Editable
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.os.Environment
import android.os.Build
import android.provider.MediaStore
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

class CodeEditorActivity : Activity() {
    private val bg = Color.rgb(7, 9, 22)
    private val panel = Color.rgb(16, 22, 41)
    private val accent = Color.rgb(126, 55, 255)
    private val worker = Executors.newSingleThreadExecutor()
    @Volatile private var activityDestroyed = false
    @Volatile private var activeConnection: HttpURLConnection? = null
    private var fixInProgress = false
    private lateinit var language: EditText
    private lateinit var filename: EditText
    private lateinit var code: EditText
    private lateinit var status: TextView
    private lateinit var lineNumbers: TextView
    private val undoHistory = mutableListOf<String>()
    private val redoHistory = mutableListOf<String>()
    private var lastSnapshot = ""
    private var restoringHistory = false
    private var applyingAutoIndent = false
    private var currentDocumentUri: Uri? = null
    private var currentProjectFile: File? = null
    private var foldedSource: String? = null
    private var foldedDisplay: String? = null
    private var pendingEditStart = -1
    private var pendingEditBefore = 0
    private var pendingEditCount = 0
    private var pendingInsertedText = ""
    private var applyingAutoPair = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setBackgroundColor(bg)
        }
        val heading = TextView(this).apply {
            text = "⌨  CODE EDITOR"
            textSize = 23f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        root.addView(heading)
        root.addView(TextView(this).apply {
            text = "STAR DEVELOPER AI  /  BUILD & EDIT SOURCE"
            textSize = 9f
            letterSpacing = 0.8f
            setTextColor(Color.rgb(177, 151, 235))
        }, params(top = 4, bottom = 12))

        language = field("Language (e.g. Kotlin, Python, JavaScript)", "Kotlin")
        filename = field("File name", "Main.kt")
        root.addView(language, params(bottom = 8))
        root.addView(filename, params(bottom = 8))

        code = EditText(this).apply {
            hint = "اپنا کوڈ یہاں لکھیں..."
            setHintTextColor(Color.GRAY)
            setTextColor(Color.rgb(225, 233, 248))
            textSize = 13f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.TOP or Gravity.START
            setPadding(dp(12), dp(12), dp(12), dp(12))
            minLines = 14
            background = rounded(panel, 12)
            setHorizontallyScrolling(true)
        }
        lineNumbers = TextView(this).apply {
            text = "1"
            textSize = 13f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.TOP or Gravity.END
            setTextColor(Color.rgb(104, 119, 153))
            setPadding(dp(9), dp(12), dp(9), dp(12))
            setBackgroundColor(Color.rgb(12, 18, 34))
        }
        val editorRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(panel, 12)
            addView(lineNumbers, LinearLayout.LayoutParams(dp(42), -1))
            addView(code, LinearLayout.LayoutParams(0, -2, 1f))
        }
        val editorScroll = ScrollView(this).apply {
            isFillViewport = true
            addView(editorRow)
        }
        root.addView(editorScroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val editorTools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        editorTools.addView(secondaryAction("Open") { openFile() },
            LinearLayout.LayoutParams(0, dp(40), 1f).apply { rightMargin = dp(5) })
        editorTools.addView(secondaryAction("New") { newDocument() },
            LinearLayout.LayoutParams(0, dp(40), 1f).apply { rightMargin = dp(5) })
        editorTools.addView(secondaryAction("Copy") { copyCode() },
            LinearLayout.LayoutParams(0, dp(40), 1f).apply { rightMargin = dp(5) })
        editorTools.addView(secondaryAction("Select all") { code.selectAll() },
            LinearLayout.LayoutParams(0, dp(40), 1f))
        root.addView(editorTools, params(top = 8, bottom = 5))

        val historyTools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        historyTools.addView(secondaryAction("↶  Undo") { undo() },
            LinearLayout.LayoutParams(0, dp(36), 1f).apply { rightMargin = dp(6) })
        historyTools.addView(secondaryAction("Redo  ↷") { redo() },
            LinearLayout.LayoutParams(0, dp(36), 1f))
        historyTools.addView(secondaryAction("Save As") { saveAs() },
            LinearLayout.LayoutParams(0, dp(36), 1f).apply { leftMargin = dp(6) })
        root.addView(historyTools, params(bottom = 7))
        val navigationTools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        navigationTools.addView(secondaryAction("Find") { showFindDialog() },
            LinearLayout.LayoutParams(0, dp(36), 1f).apply { rightMargin = dp(5) })
        navigationTools.addView(secondaryAction("Replace") { showReplaceDialog() },
            LinearLayout.LayoutParams(0, dp(36), 1f).apply { rightMargin = dp(5) })
        navigationTools.addView(secondaryAction("Go to Line") { showGoToLineDialog() },
            LinearLayout.LayoutParams(0, dp(36), 1f))
        root.addView(navigationTools, params(bottom = 7))

        val structureTools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        structureTools.addView(secondaryAction("Outline") { showOutline() },
            LinearLayout.LayoutParams(0, dp(36), 1f).apply { rightMargin = dp(4) })
        structureTools.addView(secondaryAction("Match") { matchBracket() },
            LinearLayout.LayoutParams(0, dp(36), 1f).apply { rightMargin = dp(4) })
        structureTools.addView(secondaryAction("Fold") { toggleCodeFold() },
            LinearLayout.LayoutParams(0, dp(36), 1f).apply { rightMargin = dp(4) })
        structureTools.addView(secondaryAction("Analyze") { analyzeCode() },
            LinearLayout.LayoutParams(0, dp(36), 1f))

        root.addView(structureTools, params(bottom = 7))

        status = TextView(this).apply {
            text = "●  READY  •  Save locally or ask AI to review your code"
            textSize = 10f
            setTextColor(Color.rgb(157, 190, 177))
            setPadding(dp(11), dp(10), dp(11), dp(10))
            background = rounded(Color.rgb(17, 37, 39), 11)
        }
        root.addView(status)

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(action("Save file") { saveCode() }, LinearLayout.LayoutParams(0, dp(46), 1f))
        actions.addView(action("AI Fix") { fixCode() }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { leftMargin = dp(7) })
        root.addView(actions)
        val close = Button(this).apply {
            text = "Back to Workspace"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(42, 51, 78), 11)
            setOnClickListener { finish() }
        }
        root.addView(close, params(top = 8))
        code.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                pendingEditStart = start
                pendingEditBefore = before
                pendingEditCount = count
                pendingInsertedText = if (s != null && count > 0) s.subSequence(start, start + count).toString() else ""
            }
            override fun afterTextChanged(editable: Editable?) {
                editable?.let {
                    if (!applyingAutoPair && pendingEditBefore == 0 && pendingEditCount == 1 &&
                        pendingInsertedText.length == 1 && pendingEditStart in 0 until it.length
                    ) {
                        val opening = pendingInsertedText[0]
                        val closing = when (opening) {
                            '(' -> ')'
                            '[' -> ']'
                            '{' -> '}'
                            '"' -> '"'
                            '\'' -> '\''
                            '`' -> '`'
                            else -> null
                        }
                        val nextChar = it.getOrNull(pendingEditStart + 1)
                        val quoteAlreadyOpen = opening in listOf('"', '\'', '\u0060') &&
                            (pendingEditStart > 0 && it[pendingEditStart - 1] == '\\')
                        if (opening == '}') {
                            val lineStart = it.lastIndexOf("\n", pendingEditStart - 1).let { pos -> if (pos < 0) 0 else pos + 1 }
                            val prefix = it.subSequence(lineStart, pendingEditStart).toString()
                            val nextCloser = (pendingEditStart + 1 until it.length).firstOrNull { pos -> !it[pos].isWhitespace() }
                            if (prefix.all { ch -> ch == ' ' || ch == '\t' } && nextCloser != null && it[nextCloser] == '}') {
                                applyingAutoPair = true
                                it.delete(lineStart, pendingEditStart + 1)
                                code.setSelection((nextCloser - (pendingEditStart + 1 - lineStart) + 1).coerceIn(0, it.length))
                                applyingAutoPair = false
                            } else if (nextChar == opening) {
                                applyingAutoPair = true
                                it.delete(pendingEditStart, pendingEditStart + 1)
                                code.setSelection((pendingEditStart + 1).coerceAtMost(it.length))
                                applyingAutoPair = false
                            }
                        } else if (opening in listOf(')', ']') && nextChar == opening) {
                            applyingAutoPair = true
                            it.delete(pendingEditStart, pendingEditStart + 1)
                            code.setSelection((pendingEditStart + 1).coerceAtMost(it.length))
                            applyingAutoPair = false
                        } else if (closing != null && nextChar != closing && !quoteAlreadyOpen) {
                            applyingAutoPair = true
                            it.insert(pendingEditStart + 1, closing.toString())
                            code.setSelection(pendingEditStart + 1)
                            applyingAutoPair = false
                        }

                    }
                    if (!applyingAutoIndent && !applyingAutoPair) {
                        val cursor = code.selectionStart
                        if (cursor > 0 && cursor <= it.length && it[cursor - 1] == '\n') {
                            val lineStart = it.lastIndexOf("\n", cursor - 2).let { index -> if (index < 0) 0 else index + 1 }
                            val previousLine = it.subSequence(lineStart, cursor - 1).toString()
                            val indent = previousLine.takeWhile { ch -> ch == ' ' || ch == '\t' }
                            val nextLineStartsWithBrace = it.getOrNull(cursor) == '}'
                            val opensBlock = previousLine.trimEnd().endsWith("{") && nextLineStartsWithBrace
                            val extraIndent = if (previousLine.trimEnd().endsWith("{")) "    " else ""
                            val insertion = if (opensBlock) extraIndent + "\n" + indent else indent + extraIndent
                            if (insertion.isNotEmpty()) {
                                applyingAutoIndent = true
                                it.insert(cursor, insertion)
                                code.setSelection(cursor + (if (opensBlock) extraIndent.length else insertion.length))
                                applyingAutoIndent = false
                            }

                        }
                    }
                    val current = it.toString()
                    if (!restoringHistory && current != lastSnapshot) {
                        undoHistory.add(lastSnapshot)
                        if (undoHistory.size > 100) undoHistory.removeAt(0)
                        redoHistory.clear()
                        lastSnapshot = current
                    }
                    updateLineNumbers(it)
                    applySyntaxHighlighting(it)
                }
            }
        })
        setContentView(root)
        openProjectFileFromIntent()
    }

    private fun openProjectFileFromIntent() {
        val relative = intent.getStringExtra("project_relative_path") ?: return
        try {
            val root = File(filesDir, "STARProjects").canonicalFile
            val target = File(root, relative).canonicalFile
            if (!isWithin(root, target) || !target.isFile) throw SecurityException("Invalid project path")
            if (target.length() > 1024 * 1024) throw IllegalArgumentException("صرف 1 MB تک کی فائل editor میں کھل سکتی ہے۔")
            val source = target.readText(StandardCharsets.UTF_8)
            code.setText(source)
            resetHistory(source)
            currentProjectFile = target
            currentDocumentUri = null
            filename.setText(target.name)
            status.text = "Project file opened • " + target.name
            code.setSelection(0)
        } catch (e: Exception) {
            Toast.makeText(this, "Project file نہیں کھل سکی: " + e.message, Toast.LENGTH_LONG).show()
        }
    }

    private fun isWithin(parent: File, child: File): Boolean {
        val rootPath = parent.canonicalPath
        val childPath = child.canonicalPath
        return childPath == rootPath || childPath.startsWith(rootPath + File.separator)
    }

    private class SyntaxColorSpan(color: Int) : ForegroundColorSpan(color)

    private fun restoreEditorText(value: String) {
        restoringHistory = true
        code.setText(value)
        code.setSelection(code.text.length)
        lastSnapshot = value
        restoringHistory = false
    }

    private fun undo() {
        if (undoHistory.isEmpty()) {
            Toast.makeText(this, "Undo کے لیے تبدیلی موجود نہیں۔", Toast.LENGTH_SHORT).show()
            return
        }
        redoHistory.add(lastSnapshot)
        val previous = undoHistory.removeAt(undoHistory.lastIndex)
        restoreEditorText(previous)
        status.text = "Undo • Changes restored"
    }

    private fun redo() {
        if (redoHistory.isEmpty()) {
            Toast.makeText(this, "Redo کے لیے تبدیلی موجود نہیں۔", Toast.LENGTH_SHORT).show()
            return
        }
        undoHistory.add(lastSnapshot)
        val next = redoHistory.removeAt(redoHistory.lastIndex)
        restoreEditorText(next)
        status.text = "Redo • Changes restored"
    }

    private fun resetHistory(value: String) {
        undoHistory.clear()
        redoHistory.clear()
        lastSnapshot = value
    }

    private fun updateLineNumbers(editable: Editable) {
        val count = editable.count { it == '\n' } + 1
        lineNumbers.text = (1..count).joinToString("\n")
    }

    private fun openFile() {
        unfoldCodeBlock()
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        try {
            startActivityForResult(picker, 7401)
        } catch (e: Exception) {
            Toast.makeText(this, "File picker دستیاب نہیں: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Android API; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        if (requestCode == 7402) {
            currentDocumentUri = uri
            try {
                data.flags.let { flags ->
                    contentResolver.takePersistableUriPermission(
                        uri, flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    )
                }
            } catch (_: Exception) { }
            writeToUri(uri, "File saved")
            return
        }
        if (requestCode != 7401) return
        try {
            val content = contentResolver.openInputStream(uri)?.use { stream ->
                readLimited(stream, 2 * 1024 * 1024).toString(StandardCharsets.UTF_8)
            } ?: throw IllegalStateException("فائل نہیں کھل سکی")
            val displayName = contentResolver.query(
                uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else "opened-file.txt"
            } ?: "opened-file.txt"
            code.setText(content)
            resetHistory(content)
            currentDocumentUri = uri
            filename.setText(displayName)
            status.text = "Opened: $displayName"
            code.setSelection(0)
        } catch (e: Exception) {
            Toast.makeText(this, "فائل کھولنے میں مسئلہ: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun readLimited(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > maxBytes) throw IllegalArgumentException("Editor میں صرف 2 MB تک کی فائل کھل سکتی ہے۔")
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun applySyntaxHighlighting(editable: Editable) {
        editable.getSpans(0, editable.length, SyntaxColorSpan::class.java).forEach {
            editable.removeSpan(it)
        }
        if (editable.isEmpty()) return

        val keywordColor = Color.rgb(190, 145, 255)
        val stringColor = Color.rgb(151, 218, 170)
        val numberColor = Color.rgb(245, 190, 115)
        val commentColor = Color.rgb(126, 145, 171)
        val keywords = listOf(
            "fun", "val", "var", "class", "object", "interface", "if", "else", "when",
            "for", "while", "do", "return", "break", "continue", "try", "catch", "finally",
            "throw", "import", "package", "public", "private", "protected", "static",
            "void", "int", "long", "float", "double", "boolean", "new", "this", "super",
            "def", "lambda", "None", "True", "False", "async", "await", "const", "let",
            "function", "var", "export", "default", "null", "undefined", "return"
        ).distinct()
        val keywordPattern = "\\b(" + keywords.joinToString("|") { Regex.escape(it) } + ")\\b"
        applyColor(editable, keywordPattern, keywordColor)
        applyColor(editable, "\\b\\d+(?:\\.\\d+)?\\b", numberColor)
        applyColor(editable, "#[^\\n]*|//[^\\n]*", commentColor)
        applyColor(editable, """"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'""", stringColor)
    }

    private fun applyColor(editable: Editable, pattern: String, color: Int) {
        try {
            Regex(pattern).findAll(editable).forEach { match ->
                editable.setSpan(
                    SyntaxColorSpan(color),
                    match.range.first,
                    match.range.last + 1,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        } catch (_: Exception) {
            // Keep editing responsive if a future pattern is malformed.
        }
    }

    private fun field(hintText: String, initial: String): EditText = EditText(this).apply {
        hint = hintText
        setText(initial)
        setTextColor(Color.WHITE)
        setHintTextColor(Color.GRAY)
        textSize = 13f
        setSingleLine(true)
        setPadding(dp(12), dp(8), dp(12), dp(8))
        background = rounded(panel, 10)
    }

    private fun secondaryAction(label: String, callback: () -> Unit) = Button(this).apply {
        text = label
        textSize = 11f
        isAllCaps = false
        setTextColor(Color.rgb(211, 220, 244))
        background = rounded(Color.rgb(31, 39, 66), 10)
        setOnClickListener { callback() }
    }

    private fun newDocument() {
        unfoldCodeBlock()
        if (code.text.isBlank()) {
            code.setText("")
            status.text = "New document • READY"
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Start a new document?")
            .setMessage("Unsaved code in the editor will be cleared.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Clear editor") { _, _ ->
                code.setText("")
                resetHistory("")
                currentDocumentUri = null
                filename.setText("Main.kt")
                status.text = "New document • READY"
            }
            .show()
    }

    private fun showFindDialog() {
        unfoldCodeBlock()
        val query = EditText(this).apply {
            hint = "Search in current file"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        AlertDialog.Builder(this)
            .setTitle("Find")
            .setView(query)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Find next") { _, _ -> findNext(query.text.toString()) }
            .show()
    }

    private fun findNext(query: String) {
        if (query.isBlank()) {
            Toast.makeText(this, "Search text لکھیں۔", Toast.LENGTH_SHORT).show()
            return
        }
        val source = code.text.toString()
        val start = if (code.selectionEnd >= 0) code.selectionEnd else code.selectionStart
        val match = source.indexOf(query, start.coerceAtLeast(0), ignoreCase = true)
            .takeIf { it >= 0 } ?: source.indexOf(query, 0, ignoreCase = true)
        if (match < 0) {
            status.text = "No match found"
            Toast.makeText(this, "متن نہیں ملا۔", Toast.LENGTH_SHORT).show()
            return
        }
        code.requestFocus()
        code.setSelection(match, match + query.length)
        status.text = "Found at line " + (source.substring(0, match).count { it == '\n' } + 1)
    }

    private fun showReplaceDialog() {
        unfoldCodeBlock()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val search = EditText(this).apply {
            hint = "Find text"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        val replacement = EditText(this).apply {
            hint = "Replace with"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        container.addView(search)
        container.addView(replacement, params(top = 8))
        AlertDialog.Builder(this)
            .setTitle("Replace")
            .setView(container)
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Replace all") { _, _ ->
                val target = search.text.toString()
                if (target.isNotEmpty()) {
                    val source = code.text.toString()
                    val updated = source.replace(target, replacement.text.toString(), ignoreCase = true)
                    if (updated != source) {
                        code.setText(updated)
                        status.text = "Replaced all occurrences"
                    } else {
                        Toast.makeText(this, "متن نہیں ملا۔", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setPositiveButton("Replace next") { _, _ ->
                val target = search.text.toString()
                if (target.isNotEmpty()) {
                    val start = code.selectionStart.coerceAtLeast(0)
                    val source = code.text.toString()
                    val match = source.indexOf(target, start, ignoreCase = true)
                        .takeIf { it >= 0 } ?: source.indexOf(target, 0, ignoreCase = true)
                    if (match >= 0) {
                        code.text.replace(match, match + target.length, replacement.text.toString())
                        status.text = "Replaced one occurrence"
                    } else {
                        Toast.makeText(this, "متن نہیں ملا۔", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    private fun showGoToLineDialog() {
        unfoldCodeBlock()
        val lineInput = EditText(this).apply {
            hint = "Line number"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        AlertDialog.Builder(this)
            .setTitle("Go to Line")
            .setView(lineInput)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Go") { _, _ ->
                val requested = lineInput.text.toString().toIntOrNull()
                val lines = code.text.toString().split('\n')
                if (requested == null || requested !in 1..lines.size) {
                    Toast.makeText(this, "درست لائن نمبر درج کریں (1-" + lines.size + ")۔", Toast.LENGTH_SHORT).show()
                } else {
                    var offset = 0
                    for (index in 0 until requested - 1) offset += lines[index].length + 1
                    code.requestFocus()
                    code.setSelection(offset.coerceIn(0, code.text.length))
                    status.text = "Cursor moved to line " + requested
                }
            }
            .show()
    }

    private fun sourceForOperations(): String = foldedSource ?: code.text.toString()

    private fun toggleCodeFold() {
        if (foldedSource != null) {
            unfoldCodeBlock()
            return
        }
        val source = code.text.toString()
        if (source.isBlank()) {
            Toast.makeText(this, "Fold کرنے کے لیے کوڈ موجود نہیں۔", Toast.LENGTH_SHORT).show()
            return
        }
        val cursor = code.selectionStart.coerceAtLeast(0)
        val candidate = listOf(cursor, cursor - 1).firstOrNull { it in source.indices && source[it] == '{' }
        if (candidate == null) {
            Toast.makeText(this, "Cursor کو کسی { کے اندر یا ساتھ رکھیں۔", Toast.LENGTH_SHORT).show()
            return
        }
        val closing = findBracketPairs(source)[candidate]
        if (closing == null || closing <= candidate + 1) {
            Toast.makeText(this, "اس block کا closing } نہیں ملا یا block خالی ہے۔", Toast.LENGTH_SHORT).show()
            return
        }
        val body = source.substring(candidate + 1, closing)
        val hiddenLines = body.count { it == '\n' }.coerceAtLeast(1)
        val placeholder = "\n    … $hiddenLines lines folded …\n"
        val display = source.substring(0, candidate + 1) + placeholder + source.substring(closing)
        foldedSource = source
        foldedDisplay = display
        restoringHistory = true
        code.setText(display)
        code.isEnabled = false
        code.alpha = 0.92f
        lineNumbers.isEnabled = false
        lastSnapshot = source
        restoringHistory = false
        status.text = "Block folded • Save keeps the complete original source"
        Toast.makeText(this, "Block folded • Unfold before editing", Toast.LENGTH_SHORT).show()
    }

    private fun unfoldCodeBlock() {
        val original = foldedSource ?: return
        restoringHistory = true
        code.setText(original)
        code.isEnabled = true
        code.alpha = 1f
        lineNumbers.isEnabled = true
        foldedSource = null
        foldedDisplay = null
        lastSnapshot = original
        code.setSelection(original.length.coerceAtLeast(0))
        restoringHistory = false
        updateLineNumbers(code.text)
        status.text = "Block expanded • Editing enabled"
    }
    private fun showOutline() {
        unfoldCodeBlock()
        val source = code.text.toString()
        val entries = mutableListOf<Pair<String, Int>>()
        var offset = 0
        source.split('\n').forEachIndexed { index, line ->
            val trimmed = line.trim()
            val declaration = Regex("""^(?:(?:public|private|protected|internal|export|default|async|static|abstract|final)\s+)*(class|interface|object|fun|def|function|const|let|var|val)\s+([A-Za-z_$][A-Za-z0-9_$]*)""").find(trimmed)
            if (declaration != null) {
                val kind = declaration.groupValues[1]
                val name = declaration.groupValues[2]
                entries.add(Pair("$kind  $name  •  line ${index + 1}", offset))
            }
            offset += line.length + 1
        }
        if (entries.isEmpty()) {
            Toast.makeText(this, "کوئی class، function یا declaration نہیں ملی۔", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Code Outline • ${entries.size} symbols")
            .setItems(entries.map { it.first }.toTypedArray()) { _, which ->
                val position = entries[which].second.coerceIn(0, code.text.length)
                code.requestFocus()
                code.setSelection(position)
                status.text = "Outline • ${entries[which].first}"
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun analyzeCode() {
        unfoldCodeBlock()
        val source = code.text.toString()
        if (source.isBlank()) {
            Toast.makeText(this, "Analyze کرنے کے لیے کوڈ موجود نہیں۔", Toast.LENGTH_SHORT).show()
            return
        }
        val findings = mutableListOf<Pair<Int, String>>()
        val lines = source.split('\n')
        lines.forEachIndexed { index, line ->
            val number = index + 1
            if (line.isNotEmpty() && line.last().isWhitespace()) findings.add(number to "Trailing whitespace")
            if (line.length > 120) findings.add(number to "Long line (${line.length} characters)")
            if (line.contains("TODO", ignoreCase = true) || line.contains("FIXME", ignoreCase = true)) findings.add(number to "TODO / FIXME marker")
            if (line.contains("    ") && line.contains("\t")) findings.add(number to "Mixed indentation")
            if (index > 0 && line.isBlank() && lines[index - 1].isBlank()) findings.add(number to "Repeated blank line")
        }
        findUnmatchedBrackets(source).forEach { index ->
            val ch = source[index]
            val line = source.substring(0, index).count { it == '\n' } + 1
            findings.add(line to "Unmatched bracket '$ch'")
        }
        val unique = findings.distinct()
        if (unique.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Quick Diagnostics")
                .setMessage("No obvious issues found. Lightweight checks only; not a compiler or full static analyzer.")
                .setPositiveButton("Done", null).show()
            status.text = "Quick analysis • No obvious issues"
            return
        }
        val items = unique.take(80).map { "Line ${it.first}: ${it.second}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Quick Diagnostics • ${unique.size} findings")
            .setItems(items) { _, which ->
                val line = unique[which].first.coerceIn(1, lines.size)
                val position = lines.take(line - 1).sumOf { it.length + 1 }.coerceIn(0, source.length)
                code.requestFocus()
                code.setSelection(position)
                status.text = "Diagnostic • Line $line"
            }.setNegativeButton("Close", null).show()
        status.text = "Quick analysis • ${unique.size} findings"
    }

    private fun matchBracket() {
        unfoldCodeBlock()
        val source = code.text.toString()
        val cursor = code.selectionStart.coerceAtLeast(0)
        val candidates = listOf(cursor, cursor - 1).filter { it in source.indices }
        val target = candidates.firstOrNull { source[it] in "()[]{}" }
        if (target == null) {
            Toast.makeText(this, "Cursor کو کسی bracket کے ساتھ رکھیں۔", Toast.LENGTH_SHORT).show()
            return
        }
        val matching = findBracketPairs(source)[target]
        if (matching == null) {
            status.text = "No matching bracket found"
            Toast.makeText(this, "Matching bracket نہیں ملا۔", Toast.LENGTH_SHORT).show()
            return
        }
        code.requestFocus()
        code.setSelection(matching, matching + 1)
        val line = source.substring(0, matching).count { it == '\n' } + 1
        status.text = "Matching bracket • line $line"
    }

    private fun findBracketPairs(source: String): Map<Int, Int> {
        val pairs = mutableMapOf<Int, Int>()
        val stack = mutableListOf<Pair<Char, Int>>()
        var quote: Char? = null
        var escaped = false
        var lineComment = false
        var blockComment = false
        var index = 0
        while (index < source.length) {
            val ch = source[index]
            val next = source.getOrNull(index + 1)
            if (lineComment) {
                if (ch == '\n') lineComment = false
                index++
                continue
            }
            if (blockComment) {
                if (ch == '*' && next == '/') { blockComment = false; index += 2 } else index++
                continue
            }
            if (quote != null) {
                if (escaped) escaped = false
                else if (ch == '\\') escaped = true
                else if (ch == quote) quote = null
                index++
                continue
            }
            if ((ch == '/' && next == '/') || ch == '#') {
                lineComment = true
                index += if (ch == '/' && next == '/') 2 else 1
                continue
            }
            if (ch == '/' && next == '*') { blockComment = true; index += 2; continue }
            if (ch == '"' || ch == '\'' || ch == '\u0060') { quote = ch; index++; continue }
            if (ch in "([{") stack.add(Pair(ch, index))
            else if (ch in ")]}") {
                val expected = when (ch) { ')' -> '('; ']' -> '['; else -> '{' }
                if (stack.isNotEmpty() && stack.last().first == expected) {
                    val opening = stack.removeAt(stack.lastIndex).second
                    pairs[opening] = index
                    pairs[index] = opening
                }
            }
            index++
        }
        return pairs
    }
    private fun findUnmatchedBrackets(source: String): List<Int> {
        val stack = mutableListOf<Pair<Char, Int>>()
        val unmatched = mutableListOf<Int>()
        var quote: Char? = null
        var escaped = false
        var lineComment = false
        var blockComment = false
        var index = 0
        while (index < source.length) {
            val ch = source[index]
            val next = source.getOrNull(index + 1)
            if (lineComment) { if (ch == '\n') lineComment = false; index++; continue }
            if (blockComment) {
                if (ch == '*' && next == '/') { blockComment = false; index += 2 } else index++
                continue
            }
            if (quote != null) {
                if (escaped) escaped = false else if (ch == '\\') escaped = true else if (ch == quote) quote = null
                index++; continue
            }
            if ((ch == '/' && next == '/') || ch == '#') { lineComment = true; index += if (ch == '/' && next == '/') 2 else 1; continue }
            if (ch == '/' && next == '*') { blockComment = true; index += 2; continue }
            if (ch == '"' || ch == '\'' || ch == '\u0060') { quote = ch; index++; continue }
            if (ch in "([{") stack.add(ch to index)
            else if (ch in ")]}") {
                val expected = when (ch) { ')' -> '('; ']' -> '['; else -> '{' }
                if (stack.isNotEmpty() && stack.last().first == expected) stack.removeAt(stack.lastIndex)
                else unmatched.add(index)
            }
            index++
        }
        unmatched.addAll(stack.map { it.second })
        return unmatched.sorted()
    }

    private fun copyCode() {
        val source = sourceForOperations()
        if (source.isBlank()) {
            Toast.makeText(this, "کاپی کرنے کے لیے کوڈ موجود نہیں۔", Toast.LENGTH_SHORT).show()
            return
        }
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("STAR Developer AI code", source))
        status.text = "Code copied to clipboard"
        Toast.makeText(this, "Code copied", Toast.LENGTH_SHORT).show()
    }

    private fun action(label: String, callback: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        setBackgroundColor(accent)
        setOnClickListener { callback() }
    }

    private fun fixCode() {
        if (fixInProgress) {
            Toast.makeText(this, "AI Fix پہلے سے جاری ہے۔", Toast.LENGTH_SHORT).show()
            return
        }
        val source = sourceForOperations()
        if (source.isBlank()) {
            Toast.makeText(this, "پہلے editor میں کوڈ لکھیں۔", Toast.LENGTH_SHORT).show()
            return
        }
        val lang = language.text.toString().trim().ifBlank { "text" }
        fixInProgress = true
        status.text = "AI is reviewing your code..."
        try {
            worker.execute {
                var connection: HttpURLConnection? = null
                try {
                    val body = JSONObject()
                        .put("language", lang)
                        .put("code", source)
                        .put("error", "Review this code, fix bugs and improve reliability. Return only the complete corrected source code.")
                    val configuredBaseUrl = getSharedPreferences("star_backend_settings", MODE_PRIVATE)
                        .getString("base_url", BuildConfig.BACKEND_BASE_URL)
                        ?.trim()
                        ?.trimEnd('/')
                        ?.takeIf { it.isNotBlank() }
                        ?: BuildConfig.BACKEND_BASE_URL
                    val endpoint = configuredBaseUrl + "/api/v1/code/fix"
                    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 15000
                        readTimeout = 180000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    }
                    connection = conn
                    activeConnection = conn
                    conn.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
                    val http = conn.responseCode
                    val stream = if (http in 200..299) conn.inputStream else conn.errorStream
                    val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (http !in 200..299) throw IllegalStateException("HTTP $http: $raw")
                    val fixed = JSONObject(raw).optString("corrected_code")
                    if (fixed.isBlank()) throw IllegalStateException("AI returned empty code")
                    if (!activityDestroyed) runOnUiThread {
                        if (!activityDestroyed && !isFinishing) {
                            code.setText(fixed)
                            status.text = "AI fixed the code • Review it before using"
                            Toast.makeText(this, "Code updated by AI", Toast.LENGTH_SHORT).show()
                        }
                        fixInProgress = false
                    }
                } catch (e: Exception) {
                    if (!activityDestroyed) runOnUiThread {
                        if (!activityDestroyed && !isFinishing) {
                            status.text = "AI request failed"
                            Toast.makeText(this, "AI Fix failed: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                        fixInProgress = false
                    }
                } finally {
                    connection?.disconnect()
                    if (activeConnection === connection) activeConnection = null
                }
            }
        } catch (e: java.util.concurrent.RejectedExecutionException) {
            fixInProgress = false
            status.text = "AI request could not be started"
            Toast.makeText(this, "AI Fix دستیاب نہیں۔ دوبارہ کوشش کریں۔", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveAs() {
        val safeName = filename.text.toString().trim().substringAfterLast('/').ifBlank { "source.txt" }
        val picker = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/plain"
            putExtra(Intent.EXTRA_TITLE, safeName)
        }
        try {
            startActivityForResult(picker, 7402)
        } catch (e: Exception) {
            Toast.makeText(this, "Save As دستیاب نہیں: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun writeToUri(uri: Uri, successMessage: String) {
        val source = sourceForOperations()
        try {
            contentResolver.openOutputStream(uri, "wt")?.use {
                it.write(source.toByteArray(StandardCharsets.UTF_8))
            } ?: throw IllegalStateException("Could not write file")
            status.text = successMessage
            Toast.makeText(this, successMessage, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun saveCode() {
        val source = sourceForOperations()
        if (source.isBlank()) {
            Toast.makeText(this, "کوڈ خالی ہے۔", Toast.LENGTH_SHORT).show()
            return
        }
        currentProjectFile?.let { projectFile ->
            try {
                val root = File(filesDir, "STARProjects").canonicalFile
                val target = projectFile.canonicalFile
                if (!isWithin(root, target) || !target.isFile) throw SecurityException("Project path access denied")
                val temporary = File(target.parentFile, target.name + ".star-tmp")
                temporary.writeBytes(source.toByteArray(StandardCharsets.UTF_8))
                if (!temporary.renameTo(target)) { temporary.delete(); throw IllegalStateException("فائل محفوظ نہیں ہو سکی") }
                status.text = "Saved in Project • " + target.name
                Toast.makeText(this, "Project file محفوظ ہوگئی۔", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) { Toast.makeText(this, "Save failed: " + e.message, Toast.LENGTH_LONG).show() }
            return
        }
        currentDocumentUri?.let {
            writeToUri(it, "Saved changes to current file")
            return
        }
        val safeName = filename.text.toString().trim().substringAfterLast('/').ifBlank { "source.txt" }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            saveAs()
            return
        }
        try {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/STAR-DEVELOPER-AI")
            }
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create file")
            contentResolver.openOutputStream(uri)?.use { it.write(source.toByteArray(StandardCharsets.UTF_8)) }
                ?: throw IllegalStateException("Could not write file")
            status.text = "Saved to Downloads/STAR-DEVELOPER-AI/$safeName"
            Toast.makeText(this, "File saved in Downloads/STAR-DEVELOPER-AI", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun rounded(color: Int, radius: Int) =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun params(top: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(top)
            bottomMargin = dp(bottom)
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        activityDestroyed = true
        activeConnection?.disconnect()
        activeConnection = null
        worker.shutdownNow()
        super.onDestroy()
    }
}
