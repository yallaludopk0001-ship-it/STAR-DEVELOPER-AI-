package com.stardeveloperai.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.BackgroundColorSpan
import android.text.style.StyleSpan
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Looper
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class ChatActivity : Activity() {
    private val bg = Color.rgb(7, 9, 22)
    private val panel = Color.rgb(19, 24, 45)
    private val muted = Color.rgb(157, 169, 198)
    private val accent = Color.rgb(126, 55, 255)
    private lateinit var transcript: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var composer: EditText
    private lateinit var sendButton: TextView
    private val history = mutableListOf<JSONObject>()
    private val executor = Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("star_backend_settings", Context.MODE_PRIVATE) }
    private val chatPrefs by lazy { getSharedPreferences("star_local_chat_sessions", Context.MODE_PRIVATE) }
    private fun backendUrl() = prefs.getString("base_url", BuildConfig.BACKEND_BASE_URL)
        ?.trim()?.trimEnd('/')?.takeIf { it.isNotBlank() } ?: BuildConfig.BACKEND_BASE_URL
    private var conversationId = "chat-" + System.currentTimeMillis()
    private var waitingForReply = false
    private val voiceRequest = 7401
    private var selectedProjectFolder: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
            android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(14), dp(8), dp(14), dp(9))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(3), 0, dp(10))
        }
        header.addView(button("‹", Color.rgb(25, 32, 53), 42) { finish() })
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, 0, 0)
        }
        brand.addView(label("STAR DEVELOPER AI", 15f, Color.WHITE, true))
        brand.addView(label("AI CHAT  •  BUILD / CODE / INNOVATE", 8f, muted, false))
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(button("▣", Color.rgb(35, 65, 75), 42) { chooseWorkspaceProject() })
        header.addView(button("◷", Color.rgb(37, 43, 70), 42) { showSessions() })
        header.addView(View(this), LinearLayout.LayoutParams(dp(7), 1))
        header.addView(button("＋", Color.rgb(48, 37, 83), 42) { newChat() })
        root.addView(header)

        val divider = View(this).apply { setBackgroundColor(Color.rgb(36, 43, 68)) }
        root.addView(divider, LinearLayout.LayoutParams(-1, dp(1)))

        val titleRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(10), dp(2), dp(9))
        }
        titleRow.addView(label("Conversation", 17f, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
        titleRow.addView(label("●  READY", 9f, Color.rgb(79, 220, 164), true))
        root.addView(titleRow)

        scroll = ScrollView(this).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            background = rounded(Color.rgb(11, 16, 31), 18)
            setPadding(dp(10), dp(12), dp(10), dp(12))
        }
        transcript = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        scroll.addView(transcript)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val composerPanel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(9), dp(6), dp(6), dp(6))
            background = rounded(Color.rgb(20, 24, 48), 19)
        }
        composer = EditText(this).apply {
            hint = "Enter your question or code..."
            setHintTextColor(muted)
            setTextColor(Color.WHITE)
            textSize = 15f
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            background = null
            setSingleLine(false)
            maxLines = 4
            setPadding(dp(8), dp(7), dp(8), dp(7))
        }
        composerPanel.addView(composer, LinearLayout.LayoutParams(0, -2, 1f))
        composerPanel.addView(button("🎙", Color.rgb(42, 48, 78), 42) { startVoiceInput() })
        composerPanel.addView(View(this), LinearLayout.LayoutParams(dp(5), 1))
        sendButton = button("➤", accent, 46) { sendMessage() }
        composerPanel.addView(sendButton)
        root.addView(composerPanel, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(9)
            bottomMargin = dp(3)
        })
        root.addView(label("Chats are saved on this device automatically", 9f, muted, false).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(5), 0, 0)
        })
        setContentView(root)

        val greeting = "Hello! I am STAR DEVELOPER AI. What software or code would you like to build?"
        addBubble("assistant", greeting)
        intent.getStringExtra("initial_prompt")?.takeIf { it.isNotBlank() }?.let {
            composer.setText(it)
            composer.post { sendMessage() }
        }
        if (intent.getStringExtra("initial_prompt").isNullOrBlank()) {
            if (!restoreLatestConversation()) saveConversation()
        }
    }

    private fun sendMessage() {
        if (waitingForReply) return
        val text = composer.text.toString().trim()
        if (text.isEmpty()) return
        waitingForReply = true
        sendButton.isEnabled = false
        sendButton.alpha = 0.55f
        addBubble("user", text)
        composer.setText("")
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(composer.windowToken, 0)
        history.add(JSONObject().put("role", "user").put("content", text))
        val answerBubble = addBubble("assistant", "Please try again.")
        val requestMessages = mutableListOf<JSONObject>()
        val containsUrdu = text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }
        if (containsUrdu) requestMessages.add(JSONObject().put("role", "system").put("content",
            "You are STAR DEVELOPER AI. Always respond in clear, natural, professional English. Keep code and technical terms accurate."))
        projectContextMessage()?.let { requestMessages.add(JSONObject().put("role", "system").put("content", it)) }
        history.takeLast(if (containsUrdu) 99 else 100).forEach { requestMessages.add(JSONObject(it.toString())) }
        // Keep a live assistant record so interrupted streams can be resumed from the last checkpoint.
        history.add(JSONObject().put("role", "assistant").put("content", "…"))

        executor.execute {
            val answer = StringBuilder()
            var lastPersistedLength = 0
            var activeConnection: HttpURLConnection? = null
            try {
                val credentials = ApiKeyStore.active(this@ChatActivity)
                val direct = credentials != null
                val provider = credentials?.first ?: ""
                val key = credentials?.second ?: ""
                val endpoint = when (provider) {
                    "groq" -> "https://api.groq.com/openai/v1/chat/completions"
                    "openai" -> "https://api.openai.com/v1/chat/completions"
                    "deepseek" -> "https://api.deepseek.com/chat/completions"
                    "openrouter" -> "https://openrouter.ai/api/v1/chat/completions"
                    "gemini" -> "https://generativelanguage.googleapis.com/v1beta/models/${ApiKeyStore.model(this@ChatActivity, provider)}:streamGenerateContent?alt=sse"
                    else -> backendUrl() + "/api/v1/chat/stream"
                }
                val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20000
                    readTimeout = 180000
                    doOutput = true
                    setRequestProperty("Accept", "text/event-stream")
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    if (direct && provider == "gemini") setRequestProperty("x-goog-api-key", key)
                    else if (direct) setRequestProperty("Authorization", "Bearer $key")
                    if (direct && provider == "openrouter") {
                        setRequestProperty("HTTP-Referer", "https://github.com/yallaludopk0001-ship-it/STAR-DEVELOPER-AI-")
                        setRequestProperty("X-Title", "STAR DEVELOPER AI")
                    }
                }
                val model = if (direct) ApiKeyStore.model(this@ChatActivity, provider) else ""
                val request = when {
                    direct && provider == "gemini" -> {
                        val contents = JSONArray()
                        val systemText = requestMessages.filter { it.optString("role") == "system" }
                            .joinToString("\n") { it.optString("content") }
                        requestMessages.filter { it.optString("role") != "system" }.forEach { message ->
                            val role = if (message.optString("role") == "assistant") "model" else "user"
                            contents.put(JSONObject().put("role", role).put("parts",
                                JSONArray().put(JSONObject().put("text", message.optString("content")))))
                        }
                        JSONObject().put("contents", contents)
                            .put("generationConfig", JSONObject().put("maxOutputTokens", 2048))
                            .apply {
                                if (systemText.isNotBlank()) put("systemInstruction",
                                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText))))
                            }
                    }
                    direct -> JSONObject().put("model", model).put("stream", true)
                        .put("max_tokens", 2048).put("messages", JSONArray(requestMessages))
                    else -> JSONObject().put("task_type", "coding").put("max_tokens", 2048)
                        .put("messages", JSONArray(requestMessages))
                }
                activeConnection = connection
                connection.outputStream.use { it.write(request.toString().toByteArray(StandardCharsets.UTF_8)) }
                val status = connection.responseCode
                if (status !in 200..299) {
                    val error = connection.errorStream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
                    throw IllegalStateException((if (direct) provider.uppercase() else "Backend") + " HTTP $status: $error")
                }
                connection.inputStream.bufferedReader(StandardCharsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        if (line.startsWith("data:")) {
                            val payload = line.removePrefix("data:").trim()
                            if (payload == "[DONE]") return@forEach
                            val event = JSONObject(payload)
                            if (event.has("error")) throw IllegalStateException(event.optString("error"))
                            val delta = when {
                                direct && provider == "gemini" -> {
                                    val parts = event.optJSONArray("candidates")?.optJSONObject(0)
                                        ?.optJSONObject("content")?.optJSONArray("parts")
                                    buildString {
                                        if (parts != null) for (partIndex in 0 until parts.length()) {
                                            append(parts.optJSONObject(partIndex)?.optString("text", "").orEmpty())
                                        }
                                    }
                                }
                                direct -> event.optJSONArray("choices")?.optJSONObject(0)
                                    ?.optJSONObject("delta")?.optString("content", "") ?: ""
                                else -> event.optString("delta", "")
                            }
                            if (delta.isNotEmpty()) {
                                answer.append(delta)
                                history.lastOrNull()?.takeIf { it.optString("role") == "assistant" }
                                    ?.put("content", answer.toString())
                                // Checkpoint long answers periodically instead of waiting for stream completion.
                                if (answer.length - lastPersistedLength >= 512) {
                                    saveConversation()
                                    lastPersistedLength = answer.length
                                }
                                val visible = repairMojibake(answer.toString())
                                runOnUiThread {
                                    if (!isFinishing && !isDestroyed) {
                                        renderMessage(answerBubble, visible)
                                        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                                    }
                                }
                            }
                        }
                    }
                }
                connection.disconnect()
                if (answer.isEmpty()) throw IllegalStateException("Please try again.")
                val finalAnswer = repairMojibake(answer.toString())
                history.lastOrNull()?.takeIf { it.optString("role") == "assistant" }
                    ?.put("content", finalAnswer)
                // Persist before returning to the UI so closing the screen cannot lose a reply.
                saveConversation()
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        renderMessage(answerBubble, finalAnswer)
                        finishSending()
                    }
                }
            } catch (error: Exception) {
                // Preserve any received partial answer; remove the empty placeholder on early failure.
                val assistantRecord = history.lastOrNull()?.takeIf { it.optString("role") == "assistant" }
                if (answer.isNotEmpty()) assistantRecord?.put("content", answer.toString())
                else if (assistantRecord?.optString("content") == "…") history.removeAt(history.lastIndex)
                // Keep the user's prompt and any streamed text in Sessions if the provider fails.
                saveConversation()
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        renderMessage(answerBubble, "Unable to get a response: ${error.message}")
                        finishSending()
                    }
                }
            } finally {
                activeConnection?.disconnect()
            }
        }
    }


    /** Select a locally cloned repository for bounded, read-only AI context. */
    private fun chooseWorkspaceProject() {
        val workspace = java.io.File(filesDir, "star-runtime/workspace")
        val folders = workspace.listFiles()?.filter { folder ->
            folder.isDirectory && java.io.File(folder, ".git").exists()
        }?.sortedBy { it.name.lowercase() }.orEmpty()
        if (folders.isEmpty()) {
            AlertDialog.Builder(this).setTitle("No cloned repositories")
                .setMessage("Clone a GitHub repository into the app Workspace first.")
                .setPositiveButton("OK", null).show()
            return
        }
        val labels = (listOf("No project context") + folders.map { it.name }).toTypedArray()
        val selected = selectedProjectFolder?.let { folder -> folders.indexOfFirst { it.name == folder } + 1 } ?: 0
        AlertDialog.Builder(this).setTitle("Choose Workspace project")
            .setSingleChoiceItems(labels, selected) { dialog, which ->
                selectedProjectFolder = if (which == 0) null else folders[which - 1].name
                dialog.dismiss()
                Toast.makeText(this,
                    selectedProjectFolder?.let { "Project context: $it" } ?: "Project context cleared",
                    Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("CANCEL", null).show()
    }

    /**
     * Adds a small, bounded snapshot of text source files to the model request.
     * This is read-only: the model cannot write files through this context.
     */
    private fun projectContextMessage(): String? {
        val folder = selectedProjectFolder ?: return null
        return try {
            val workspace = java.io.File(filesDir, "star-runtime/workspace")
            val tools = WorkspaceAiTools(workspace, folder)
            val allowed = setOf("kt", "java", "py", "kts", "gradle", "xml", "md", "json", "yml", "yaml", "toml")
            val entries = tools.listFiles(250).filter { !it.directory && it.path.substringAfterLast('.', "").lowercase() in allowed }
            val output = StringBuilder()
            output.append("The user selected the locally cloned repository '").append(folder).append("'. ")
                .append("Use the following project snapshot as context. You may propose edits but never claim files were changed. ")
                .append("When asked to modify files, return each complete changed or new file in a separate fenced block tagged star-file. ")
                .append("Each block starts with path: repository/relative/file.ext on its first line, then a newline and the complete new file content. ")
                .append("Return at most 12 files. Ordinary code fences are not file proposals.\\n")
            var included = 0
            for (entry in entries) {
                if (included >= 8 || output.length >= 24000) break
                try {
                    val text = tools.readFile(entry.path, 24 * 1024)
                    if (text.isNotBlank() && !text.contains('\u0000')) {
                        val remaining = 24000 - output.length
                        if (remaining <= 500) break
                        output.append("\n--- FILE: ").append(entry.path).append(" ---\n")
                            .append(text.take(remaining.coerceAtMost(12000))).append("\n")
                        included++
                    }
                } catch (_: Exception) { /* Skip unreadable, oversized, or binary files. */ }
            }
            if (included == 0) output.append("\nNo eligible text source files could be read.")
            output.toString()
        } catch (error: Exception) {
            "The selected Workspace project '$folder' could not be read: ${error.message}"
        }
    }

    /** Build a proposal from an assistant code block; saving always requires explicit approval. */
    private fun showSaveCodeProposal(raw: String) {
        val folder = selectedProjectFolder
        if (folder.isNullOrBlank()) {
            Toast.makeText(this, "Select a cloned project with the project button first.", Toast.LENGTH_LONG).show()
            return
        }
        val changes = try { WorkspaceAiPatchParser.parse(raw) } catch (_: IllegalArgumentException) { emptyList() }
        if (changes.isNotEmpty()) {
            try {
                val allowed = setOf("kt", "java", "py", "kts", "gradle", "xml", "md", "json", "yml", "yaml", "toml", "txt", "properties")
                changes.forEach { change ->
                    require(change.path.substringAfterLast('.', "").lowercase() in allowed) {
                        "Unsupported file extension: ${change.path}"
                    }
                }
                val tools = WorkspaceAiTools(java.io.File(filesDir, "star-runtime/workspace"), folder)
                val proposals = tools.proposeWrites(changes.map { it.path to it.content })
                showMultiFileReview(folder, tools, proposals)
            } catch (error: Exception) {
                AlertDialog.Builder(this).setTitle("Invalid project changes")
                    .setMessage(error.message ?: "The AI file proposal is invalid.")
                    .setPositiveButton("OK", null).show()
            }
            return
        }
        val match = Regex("(?s)\x60\x60\x60([\\w+#.-]*)\\s*\\n(.*?)\x60\x60\x60").find(raw)
        if (match == null) {
            Toast.makeText(this, "This reply has no fenced code block to save.", Toast.LENGTH_LONG).show()
            return
        }
        val code = match.groupValues[2].trimEnd() + "\\n"
        val pathInput = EditText(this).apply {
            hint = "Repository-relative path, e.g. app/src/Main.kt"
            setTextColor(Color.WHITE)
            setHintTextColor(muted)
            setSingleLine(true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(panel, 12)
        }
        AlertDialog.Builder(this)
            .setTitle("Choose destination file")
            .setMessage("Only the first code block from this reply will be used. Nothing is written until you review and approve it.")
            .setView(pathInput)
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("PREVIEW") { _, _ ->
                val path = pathInput.text.toString().trim()
                if (path.isBlank()) {
                    Toast.makeText(this, "Enter a file path.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                previewWorkspaceProposal(folder, path, code)
            }.show()
    }

    private fun showMultiFileReview(folder: String, tools: WorkspaceAiTools, proposals: List<WorkspaceAiTools.Proposal>) {
        val workspace = java.io.File(filesDir, "star-runtime/workspace")
        val preview = buildString {
            append("PROJECT: ").append(folder).append("\nFILES TO CHANGE: ").append(proposals.size)
            proposals.forEach { proposal ->
                val target = java.io.File(java.io.File(workspace, folder), proposal.path)
                val oldText = if (target.isFile) {
                    try { tools.readFile(proposal.path, 512 * 1024) }
                    catch (_: Exception) { "[Existing file cannot be previewed as UTF-8 text]" }
                } else "[New file]"
                append("\n\n========== ").append(proposal.path).append(" ==========")
                append("\n--- CURRENT ---\n").append(oldText.take(2500))
                append("\n--- PROPOSED ---\n").append(proposal.content.take(2500))
                if (oldText.length > 2500 || proposal.content.length > 2500) append("\n[Preview truncated.]")
            }
            append("\n\nNo file has been changed yet.")
        }
        val scrollView = ScrollView(this)
        scrollView.addView(TextView(this).apply {
            text = preview
            textSize = 11f
            setTextColor(Color.rgb(225, 231, 247))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            typeface = Typeface.MONOSPACE
            textIsSelectable = true
        })
        AlertDialog.Builder(this)
            .setTitle("Review ${proposals.size} file changes")
            .setView(scrollView)
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("APPROVE ALL & SAVE") { _, _ ->
                try {
                    proposals.forEach { proposal ->
                        val fresh = tools.proposeWrite(proposal.path, proposal.content)
                        check(fresh.previousSha256 == proposal.previousSha256) { "File changed after preview: ${proposal.path}" }
                    }
                    proposals.forEach { tools.applyProposal(it) }
                    Toast.makeText(this, "Saved ${proposals.size} project files.", Toast.LENGTH_LONG).show()
                } catch (error: Exception) {
                    AlertDialog.Builder(this).setTitle("Changes may be incomplete")
                        .setMessage(error.message ?: "The file change set could not be applied.")
                        .setPositiveButton("OK", null).show()
                }
            }.show()
    }

    private fun previewWorkspaceProposal(folder: String, path: String, code: String) {
        try {
            val workspace = java.io.File(filesDir, "star-runtime/workspace")
            val tools = WorkspaceAiTools(workspace, folder)
            val allowed = setOf("kt", "java", "py", "kts", "gradle", "xml", "md", "json", "yml", "yaml", "toml", "txt", "properties")
            require(path.substringAfterLast('.', "").lowercase() in allowed) {
                "Only supported text/source file extensions can be changed."
            }
            val proposal = tools.proposeWrite(path, code)
            val target = java.io.File(java.io.File(workspace, folder), path)
            val oldText = if (target.isFile) {
                try { tools.readFile(path, 512 * 1024) } catch (_: Exception) { "[Existing file cannot be previewed as UTF-8 text]" }
            } else "[New file]"
            val preview = buildString {
                append("PROJECT: ").append(folder).append("\nFILE: ").append(proposal.path)
                append("\n\n--- CURRENT CONTENT (first 6,000 chars) ---\n")
                append(oldText.take(6000))
                append("\n\n--- PROPOSED CONTENT (first 6,000 chars) ---\n")
                append(proposal.content.take(6000))
                if (oldText.length > 6000 || proposal.content.length > 6000) append("\n\n[Preview truncated; full content remains subject to the 512 KB limit.]")
                append("\n\nNo file has been changed yet.")
            }
            val scroll = ScrollView(this)
            scroll.addView(TextView(this).apply {
                text = preview
                textSize = 12f
                setTextColor(Color.rgb(225, 231, 247))
                setPadding(dp(12), dp(12), dp(12), dp(12))
                typeface = Typeface.MONOSPACE
                textIsSelectable = true
            })
            AlertDialog.Builder(this)
                .setTitle("Review file change")
                .setView(scroll)
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("APPROVE & SAVE") { _, _ ->
                    try {
                        tools.applyProposal(proposal)
                        Toast.makeText(this, "Saved ${proposal.path}", Toast.LENGTH_LONG).show()
                    } catch (error: Exception) {
                        AlertDialog.Builder(this).setTitle("File was not saved")
                            .setMessage(error.message ?: "The proposal could not be applied.")
                            .setPositiveButton("OK", null).show()
                    }
                }.show()
        } catch (error: Exception) {
            AlertDialog.Builder(this).setTitle("Cannot create proposal")
                .setMessage(error.message ?: "The file proposal is invalid.")
                .setPositiveButton("OK", null).show()
        }
    }

    private fun finishSending() {
        waitingForReply = false
        sendButton.isEnabled = true
        sendButton.alpha = 1f
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun addBubble(role: String, text: String): TextView {
        val isUser = role == "user"
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (isUser) Gravity.END else Gravity.START
            setPadding(0, dp(5), 0, dp(5))
        }
        line.addView(label(if (isUser) "YOU" else "STAR AI", 9f, muted, true).apply {
            letterSpacing = 1f
            setPadding(dp(4), 0, dp(4), dp(4))
        })
        val bubble = TextView(this).apply {
            textSize = 15f
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setLineSpacing(dp(3).toFloat(), 1.05f)
            setTextColor(if (isUser) Color.WHITE else Color.rgb(225, 231, 247))
            setTextIsSelectable(true)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(if (isUser) Color.rgb(48, 83, 164) else panel, 16)
        }
        line.addView(bubble, LinearLayout.LayoutParams(-1, -2).apply {
            if (isUser) leftMargin = dp(34) else rightMargin = dp(20)
        })
        if (!isUser) {
            val copy = TextView(this).apply {
                this.text = "Copy"
                textSize = 11f
                setTextColor(Color.rgb(174, 151, 255))
                setPadding(dp(12), dp(7), dp(12), dp(7))
                isClickable = true
                isFocusable = true
                setOnClickListener { copyMessage(bubble) }
            }
            bubble.tag = copy
            line.addView(copy, LinearLayout.LayoutParams(-2, -2).apply {
                gravity = Gravity.START
                leftMargin = dp(4)
            })
            val saveCode = TextView(this).apply {
                this.text = "Save AI changes to project"
                textSize = 11f
                setTextColor(Color.rgb(119, 220, 190))
                setPadding(dp(12), dp(7), dp(12), dp(7))
                isClickable = true
                isFocusable = true
                setOnClickListener { showSaveCodeProposal(bubble.contentDescription?.toString().orEmpty()) }
            }
            line.addView(saveCode, LinearLayout.LayoutParams(-2, -2).apply {
                gravity = Gravity.START
                leftMargin = dp(4)
            })
        }
        renderMessage(bubble, text)
        transcript.addView(line, LinearLayout.LayoutParams(-1, -2))
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        return bubble
    }

    /**
     * Render fenced code with a distinct surface and lightweight language-aware token coloring.
     * This deliberately avoids network-loaded syntax highlighters in the chat screen.
     */
    private fun renderMessage(view: TextView, raw: String) {
        view.contentDescription = raw
        val codePattern = Regex("(?s)```([\\w+#.-]*)\\s*\\n(.*?)```")
        val output = android.text.SpannableStringBuilder()
        var cursor = 0
        for (match in codePattern.findAll(raw)) {
            output.append(raw.substring(cursor, match.range.first))
        val code = match.groupValues[2].trimEnd() + "\n"
            val start = output.length
            output.append(code)
            val end = output.length
            if (end > start) {
                output.setSpan(android.text.style.TypefaceSpan("monospace"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                output.setSpan(BackgroundColorSpan(Color.rgb(8, 12, 25)), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                output.setSpan(ForegroundColorSpan(Color.rgb(202, 215, 245)), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                val keywords = Regex("\\b(fun|class|object|val|var|if|else|when|for|while|return|import|from|def|async|await|const|let|function|public|private|static|void|int|string|true|false|null|None)\\b")
                for (token in keywords.findAll(code)) {
                    output.setSpan(ForegroundColorSpan(Color.rgb(190, 145, 255)),
                        start + token.range.first, start + token.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    output.setSpan(StyleSpan(Typeface.BOLD),
                        start + token.range.first, start + token.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            cursor = match.range.last + 1
        }
        output.append(raw.substring(cursor))
        view.text = output
        val copy = view.tag as? TextView
        val firstCode = codePattern.find(raw)?.groupValues?.get(2)?.trim()
        if (copy != null) {
            copy.text = if (firstCode.isNullOrBlank()) "Copy response" else "Copy code"
            copy.setOnClickListener {
                val payload = firstCode ?: raw
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("STAR DEVELOPER AI", payload))
                Toast.makeText(this, if (firstCode == null) "Please try again." else "Code operation completed.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun copyMessage(view: TextView) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("STAR DEVELOPER AI", view.text))
        Toast.makeText(this, "Please try again.", Toast.LENGTH_SHORT).show()
    }

    private fun localSessions(): JSONArray {
        return try { JSONArray(chatPrefs.getString("sessions", "[]") ?: "[]") }
        catch (_: Exception) { JSONArray() }
    }

    private fun saveLocalConversation(body: JSONObject) {
        val sessions = localSessions()
        val updated = JSONArray()
        var replaced = false
        for (i in 0 until sessions.length()) {
            val item = sessions.optJSONObject(i) ?: continue
            if (item.optString("id") == conversationId) {
                updated.put(JSONObject(body.toString()).put("updated_at", System.currentTimeMillis()))
                replaced = true
            } else updated.put(item)
        }
        if (!replaced) updated.put(JSONObject(body.toString()).put("updated_at", System.currentTimeMillis()))
        chatPrefs.edit().putString("sessions", updated.toString())
            .putString("last_conversation_id", conversationId).commit()
    }

    private fun saveConversation() {
        val messages = JSONArray()
        history.takeLast(100).forEach { messages.put(JSONObject(it.toString())) }
        val title = history.firstOrNull { it.optString("role") == "user" }
            ?.optString("content")?.take(80)?.ifBlank { "New conversation" } ?: "New conversation"
        val body = JSONObject().put("id", conversationId).put("title", title).put("messages", messages)
        // Local storage is the primary source, so chat survives without Termux or a backend.
        saveLocalConversation(body)

        val saveTask = Runnable {
            try {
                val conn = (URL(backendUrl() + "/api/v1/conversations").openConnection() as HttpURLConnection).apply {
                    requestMethod = "PUT"
                    connectTimeout = 10000
                    readTimeout = 20000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                conn.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
                conn.responseCode
                conn.disconnect()
            } catch (_: Exception) { /* Local copy is already saved. */ }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try { executor.execute(saveTask) }
            catch (_: RejectedExecutionException) { Thread(saveTask, "star-chat-save").start() }
        } else saveTask.run()
    }

    private fun restoreLatestConversation(): Boolean {
        val id = chatPrefs.getString("last_conversation_id", null) ?: return false
        return loadConversation(id)
    }

    private fun showSessions() {
        if (waitingForReply) {
            Toast.makeText(this, "A response is still being generated.", Toast.LENGTH_SHORT).show()
            return
        }
        val dialog = AlertDialog.Builder(this).create()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(14))
            setBackgroundColor(bg)
        }
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(label("Chat history", 20f, Color.WHITE, true))
        titles.addView(label("Your conversations are saved on this device", 10f, muted, false).apply {
            setPadding(0, dp(4), 0, 0)
        })
        heading.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(button("×", Color.rgb(37, 43, 70), 38) { dialog.dismiss() })
        container.addView(heading)
        val search = EditText(this).apply {
            hint = "Search conversations..."
            setHintTextColor(muted)
            setTextColor(Color.WHITE)
            textSize = 14f
            setSingleLine(true)
            background = rounded(panel, 12)
            setPadding(dp(13), dp(10), dp(13), dp(10))
        }
        container.addView(search, LinearLayout.LayoutParams(-1, dp(46)).apply {
            topMargin = dp(16)
            bottomMargin = dp(10)
        })
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val listScroll = ScrollView(this).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = false
            addView(list)
        }
        container.addView(listScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val footer = LinearLayout(this).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
        }
        footer.addView(button("＋  New chat", accent, 132) {
            dialog.dismiss()
            newChat()
        })
        container.addView(footer)
        dialog.setView(container)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.setOnShowListener {
            dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.94f).toInt(),
                (resources.displayMetrics.heightPixels * 0.78f).toInt())
        }
        fun refreshSessions(query: String = "") {
            list.removeAllViews()
            val rows = (0 until localSessions().length()).mapNotNull { localSessions().optJSONObject(it) }
                .sortedByDescending { it.optLong("updated_at") }
                .filter { it.optString("title", "Conversation").contains(query, ignoreCase = true) }
            if (rows.isEmpty()) {
                list.addView(label(if (query.isBlank()) "No saved conversations yet." else "No matching conversations.",
                    13f, muted, false).apply {
                    gravity = Gravity.CENTER
                    setPadding(dp(12), dp(32), dp(12), dp(32))
                })
                return
            }
            rows.forEach { item ->
                val id = item.optString("id")
                val title = item.optString("title", "Conversation").ifBlank { "Untitled conversation" }
                val messages = item.optJSONArray("messages")?.length() ?: 0
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = rounded(panel, 14)
                    setPadding(dp(13), dp(11), dp(11), dp(10))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        dialog.dismiss()
                        loadConversation(id)
                    }
                }
                val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
                val textColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                textColumn.addView(label(title, 14f, Color.WHITE, true))
                textColumn.addView(label("$messages messages  •  " +
                    if (item.optLong("updated_at") > 0) java.text.SimpleDateFormat("MMM d, yyyy · h:mm a",
                        java.util.Locale.getDefault()).format(java.util.Date(item.optLong("updated_at"))) else "Saved",
                    10f, muted, false).apply { setPadding(0, dp(5), 0, 0) })
                top.addView(textColumn, LinearLayout.LayoutParams(0, -2, 1f))
                top.addView(button("⋯", Color.rgb(39, 46, 73), 38) {
                    AlertDialog.Builder(this@ChatActivity)
                        .setTitle("Conversation options")
                        .setItems(arrayOf("Rename", "Delete")) { _, choice ->
                            if (choice == 0) {
                                val editor = EditText(this@ChatActivity).apply {
                                    setText(title)
                                    setSelection(text.length)
                                    setTextColor(Color.WHITE)
                                    setHintTextColor(muted)
                                }
                                AlertDialog.Builder(this@ChatActivity)
                                    .setTitle("Rename conversation")
                                    .setView(editor)
                                    .setNegativeButton("Cancel", null)
                                    .setPositiveButton("Save") { _, _ ->
                                        val newTitle = editor.text.toString().trim()
                                        if (newTitle.isNotEmpty()) {
                                            val all = localSessions()
                                            for (i in 0 until all.length()) {
                                                val row = all.optJSONObject(i) ?: continue
                                                if (row.optString("id") == id) row.put("title", newTitle)
                                            }
                                            chatPrefs.edit().putString("sessions", all.toString()).apply()
                                            refreshSessions(search.text.toString())
                                        }
                                    }.show()
                            } else {
                                AlertDialog.Builder(this@ChatActivity)
                                    .setTitle("Delete conversation?")
                                    .setMessage("This conversation will be removed from this device.")
                                    .setNegativeButton("Cancel", null)
                                    .setPositiveButton("Delete") { _, _ ->
                                        deleteConversation(id) { refreshSessions(search.text.toString()) }
                                    }.show()
                            }
                        }.show()
                })
                card.addView(top)
                list.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
                    bottomMargin = dp(8)
                })
            }
        }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                refreshSessions(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        refreshSessions()
        dialog.show()
    }

    private fun deleteConversation(id: String, onDeleted: () -> Unit) {
        val sessions = localSessions()
        val remaining = JSONArray()
        for (i in 0 until sessions.length()) {
            val item = sessions.optJSONObject(i) ?: continue
            if (item.optString("id") != id) remaining.put(item)
        }
        val lastId = chatPrefs.getString("last_conversation_id", null)
        val edit = chatPrefs.edit().putString("sessions", remaining.toString())
        if (lastId == id) {
            val latestId = (0 until remaining.length()).mapNotNull { remaining.optJSONObject(it) }
                .maxByOrNull { it.optLong("updated_at") }?.optString("id")
            if (latestId.isNullOrBlank()) edit.remove("last_conversation_id")
            else edit.putString("last_conversation_id", latestId)
        }
        edit.apply()
        onDeleted()
        executor.execute {
            try {
                val conn = (URL(backendUrl() + "/api/v1/conversations/" + android.net.Uri.encode(id))
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                conn.responseCode
                conn.disconnect()
            } catch (_: Exception) { }
        }
    }

    private fun loadConversation(id: String): Boolean {
        val item = (0 until localSessions().length()).mapNotNull { localSessions().optJSONObject(it) }
            .firstOrNull { it.optString("id") == id }
        if (item == null) {
            chatPrefs.edit().remove("last_conversation_id").apply()
            return false
        }
        val loaded = item.optJSONArray("messages") ?: JSONArray()
        history.clear()
        transcript.removeAllViews()
        for (i in 0 until loaded.length()) {
            val message = loaded.optJSONObject(i) ?: continue
            val role = message.optString("role")
            val content = message.optString("content")
            if (role == "user" || role == "assistant") {
                history.add(JSONObject().put("role", role).put("content", content))
                addBubble(role, content)
            }
        }
        conversationId = id
        chatPrefs.edit().putString("last_conversation_id", id).apply()
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        Toast.makeText(this, "Conversation restored.", Toast.LENGTH_SHORT).show()
        return true
    }

    private fun newChat() {
        if (waitingForReply) {
            Toast.makeText(this, "A response is still being generated.", Toast.LENGTH_SHORT).show()
            return
        }
        saveConversation()
        history.clear()
        transcript.removeAllViews()
        conversationId = "chat-" + System.currentTimeMillis()
        chatPrefs.edit().putString("last_conversation_id", conversationId).apply()
        addBubble("assistant", "Hello! I am STAR DEVELOPER AI. What software or code would you like to build?")
        composer.setText("")
        saveConversation()
    }

    private fun startVoiceInput() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your question.")
            }
            startActivityForResult(intent, voiceRequest)
        } catch (_: Exception) {
            Toast.makeText(this, "This feature is not available.", Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Uses Android speech recognition activity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == voiceRequest && resultCode == Activity.RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                val existing = composer.text.toString()
                composer.setText(if (existing.isBlank()) spoken else "$existing $spoken")
                composer.setSelection(composer.text.length)
            }
        }
    }

    private fun repairMojibake(value: String): String {
        if (!(value.contains("Ø") || value.contains("Û") || value.contains("Ù") || value.contains("Ã"))) return value
        return try {
            val repaired = String(value.toByteArray(Charsets.ISO_8859_1), StandardCharsets.UTF_8)
            if (!repaired.contains("\uFFFD") && listOf("Ø", "Û", "Ù", "Ã").count { repaired.contains(it) } <
                listOf("Ø", "Û", "Ù", "Ã").count { value.contains(it) }) repaired else value
        } catch (_: Exception) { value }
    }

    private fun button(text: String, fill: Int, width: Int, action: () -> Unit) = TextView(this).apply {
        this.text = text
        textSize = 21f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        background = rounded(fill, 13)
        isClickable = true
        isFocusable = true
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(dp(width), dp(42))
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}