package com.stardeveloperai.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.ClipboardManager
import android.content.ClipData
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

class CodeEditorActivity : Activity() {
    private val bg = Color.rgb(7, 9, 22)
    private val panel = Color.rgb(16, 22, 41)
    private val accent = Color.rgb(126, 55, 255)
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var language: EditText
    private lateinit var filename: EditText
    private lateinit var code: EditText
    private lateinit var status: TextView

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
        val editorScroll = ScrollView(this).apply { addView(code) }
        root.addView(editorScroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val editorTools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        editorTools.addView(secondaryAction("New") { newDocument() },
            LinearLayout.LayoutParams(0, dp(40), 1f).apply { rightMargin = dp(6) })
        editorTools.addView(secondaryAction("Copy") { copyCode() },
            LinearLayout.LayoutParams(0, dp(40), 1f).apply { rightMargin = dp(6) })
        editorTools.addView(secondaryAction("Select all") { code.selectAll() },
            LinearLayout.LayoutParams(0, dp(40), 1f))
        root.addView(editorTools, params(top = 8, bottom = 7))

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
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(editable: Editable?) {
                editable?.let { applySyntaxHighlighting(it) }
            }
        })
        setContentView(root)
    }

    private class SyntaxColorSpan(color: Int) : ForegroundColorSpan(color)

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
        applyColor(editable, ""(?:\\\\.|[^"\\\\])*"|'(?:\\\\.|[^'\\\\])*'|\\x60[^\\x60]*\\x60", stringColor)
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
                filename.setText("Main.kt")
                status.text = "New document • READY"
            }
            .show()
    }

    private fun copyCode() {
        val source = code.text.toString()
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
        val source = code.text.toString()
        if (source.isBlank()) {
            Toast.makeText(this, "پہلے editor میں کوڈ لکھیں۔", Toast.LENGTH_SHORT).show()
            return
        }
        val lang = language.text.toString().trim().ifBlank { "text" }
        status.text = "AI is reviewing your code..."
        worker.execute {
            try {
                val body = JSONObject()
                    .put("language", lang)
                    .put("code", source)
                    .put("error", "Review this code, fix bugs and improve reliability. Return only the complete corrected source code.")
                val endpoint = BuildConfig.BACKEND_BASE_URL.removeSuffix("/") + "/api/v1/code/fix"
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 180000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                conn.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
                val http = conn.responseCode
                val raw = (if (http in 200..299) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() }
                conn.disconnect()
                if (http !in 200..299) throw IllegalStateException("HTTP $http: $raw")
                val fixed = JSONObject(raw).optString("corrected_code")
                if (fixed.isBlank()) throw IllegalStateException("AI returned empty code")
                runOnUiThread {
                    code.setText(fixed)
                    status.text = "AI fixed the code • Review it before using"
                    Toast.makeText(this, "Code updated by AI", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "AI request failed"
                    Toast.makeText(this, "AI Fix failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun saveCode() {
        val source = code.text.toString()
        if (source.isBlank()) {
            Toast.makeText(this, "کوڈ خالی ہے۔", Toast.LENGTH_SHORT).show()
            return
        }
        val safeName = filename.text.toString().trim().substringAfterLast('/').ifBlank { "source.txt" }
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
        worker.shutdown()
        super.onDestroy()
    }
}
