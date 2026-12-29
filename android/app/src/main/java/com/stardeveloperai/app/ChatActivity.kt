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
import java.io.File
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
    private fun backendUrl() = prefs.getString("base_url", BuildConfig.BACKEND_BASE_URL)
        ?.trim()?.trimEnd('/')?.takeIf { it.isNotBlank() } ?: BuildConfig.BACKEND_BASE_URL
    private var conversationId = "chat-" + System.currentTimeMillis()
    private var waitingForReply = false
    private val voiceRequest = 7401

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
            hint = "اپنا سوال یا کوڈ لکھیں..."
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
        root.addView(label("Responses are saved in Sessions automatically", 9f, muted, false).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(5), 0, 0)
        })
        setContentView(root)

        val greeting = "السلام علیکم! میں STAR DEVELOPER AI ہوں۔ آپ کس قسم کا سافٹ ویئر یا کوڈ بنانا چاہتے ہیں؟"
        addBubble("assistant", greeting)
        intent.getStringExtra("initial_prompt")?.takeIf { it.isNotBlank() }?.let {
            composer.setText(it)
            composer.post { sendMessage() }
        }
        if (intent.getBooleanExtra("open_sessions", false)) showSessions()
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
        val answerBubble = addBubble("assistant", "STAR AI جواب تیار کر رہا ہے...")
        val requestMessages = mutableListOf<JSONObject>()
        val containsUrdu = text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }
        if (containsUrdu) requestMessages.add(JSONObject().put("role", "system").put("content",
            "آپ STAR DEVELOPER AI ہیں۔ صارف نے اردو میں بات کی ہے، اس لیے جواب صاف، فطری اور مکمل اردو میں دیں۔ تکنیکی اصطلاحات اور کوڈ ضرورت کے مطابق انگریزی میں رکھیں۔"))
        history.takeLast(if (containsUrdu) 99 else 100).forEach { requestMessages.add(JSONObject(it.toString())) }
        // Keep a live assistant record so interrupted streams can be resumed from the last checkpoint.
        history.add(JSONObject().put("role", "assistant").put("content", "…"))

        executor.execute {
            val answer = StringBuilder()
            var lastPersistedLength = 0
            var activeConnection: HttpURLConnection? = null
            try {
                val connection = (URL(backendUrl() + "/api/v1/chat/stream").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 180000
                    doOutput = true
                    setRequestProperty("Accept", "text/event-stream")
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                activeConnection = connection
                val request = JSONObject().put("task_type", "coding").put("max_tokens", 2048)
                    .put("messages", JSONArray(requestMessages))
                connection.outputStream.use { it.write(request.toString().toByteArray(StandardCharsets.UTF_8)) }
                val status = connection.responseCode
                if (status !in 200..299) {
                    val error = connection.errorStream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
                    throw IllegalStateException("Backend HTTP $status: $error")
                }
                connection.inputStream.bufferedReader(StandardCharsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        if (line.startsWith("data:")) {
                            val event = JSONObject(line.removePrefix("data:").trim())
                            if (event.has("error")) throw IllegalStateException(event.optString("error"))
                            val delta = event.optString("delta", "")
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
                if (answer.isEmpty()) throw IllegalStateException("AI provider نے خالی جواب دیا۔")
                val finalAnswer = repairMojibake(answer.toString())
                history.lastOrNull()?.takeIf { it.optString("role") == "assistant" }
                    ?.put("content", finalAnswer)
                // Persist before returning to the UI so closing the screen cannot lose a reply.
                saveConversation()
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        renderMessage(answerBubble, finalAnswer)
                        offerWorkspaceChanges(finalAnswer)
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
                        renderMessage(answerBubble, "جواب حاصل نہیں ہو سکا: ${error.message}\nBackend URL اور سرور چیک کریں۔")
                        finishSending()
                    }
                }
            } finally {
                activeConnection?.disconnect()
            }
        }
    }

    /**
     * Offers explicit, reviewable AI file changes. No repository file is modified
     * until the user confirms the complete proposal in the approval dialog.
     */
    private fun offerWorkspaceChanges(answer: String) {
        val changes = try {
            WorkspaceAiPatchParser.parse(answer)
        } catch (_: IllegalArgumentException) {
            return
        } catch (_: Exception) {
            return
        }
        val workspace = File(filesDir, "STARProjects")
        val repositories = workspace.listFiles()
            ?.filter { it.isDirectory && File(it, ".git").isDirectory }
            ?.sortedBy { it.name.lowercase() }
            .orEmpty()
        if (repositories.isEmpty()) {
            Toast.makeText(this, "AI نے multi-file تبدیلیاں تجویز کی ہیں۔ پہلے Development Environment میں repository clone کریں۔", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("AI file changes detected")
            .setMessage("AI نے ${changes.size} فائلوں کے لیے تبدیلیاں تیار کی ہیں۔ کس cloned project کا جائزہ لینا ہے؟")
            .setItems(repositories.map { it.name }.toTypedArray()) { _, which ->
                reviewWorkspaceChanges(workspace, repositories[which], changes)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun reviewWorkspaceChanges(
        workspace: File,
        repository: File,
        changes: List<WorkspaceAiPatchParser.Change>
    ) {
        try {
            val tools = WorkspaceAiTools(workspace, repository.name)
            val proposals = tools.proposeWrites(changes.map { it.path to it.content })
            val summary = proposals.joinToString("\\n") { proposal ->
                "• ${proposal.path} — " + if (proposal.previousSha256 == null) "NEW FILE" else "MODIFY EXISTING"
            }
            AlertDialog.Builder(this)
                .setTitle("Review AI changes")
                .setMessage("Project: ${repository.name}\\n\\n${summary}\\n\\nکسی فائل میں تبدیلی آپ کی منظوری کے بغیر نہیں ہوگی۔")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("APPROVE & APPLY") { _, _ ->
                    try {
                        var applied = 0
                        for (proposal in proposals) {
                            tools.applyProposal(proposal)
                            applied++
                        }
                        Toast.makeText(this, "$applied فائلوں کی تبدیلی لاگو ہو گئی۔", Toast.LENGTH_LONG).show()
                    } catch (error: Exception) {
                        Toast.makeText(this, "جزوی عمل: ${error.message}", Toast.LENGTH_LONG).show()
                    }
                }
                .show()
        } catch (error: Exception) {
            Toast.makeText(this, "AI changes review نہیں ہو سکا: ${error.message}", Toast.LENGTH_LONG).show()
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
                setText("Copy")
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
        val codePattern = Regex("(?s)```([\\w+#.-]*)\\s*\\n(.*?)```")
        val output = android.text.SpannableStringBuilder()
        var cursor = 0
        for (match in codePattern.findAll(raw)) {
            output.append(raw.substring(cursor, match.range.first))
            val code = match.groupValues[2].trimEnd()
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
                Toast.makeText(this, if (firstCode == null) "جواب کاپی ہو گیا" else "کوڈ کاپی ہو گیا", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun copyMessage(view: TextView) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("STAR DEVELOPER AI", view.text))
        Toast.makeText(this, "جواب کاپی ہو گیا", Toast.LENGTH_SHORT).show()
    }

    private fun saveConversation() {
        if (history.none { it.optString("role") == "user" }) return
        val messages = JSONArray()
        history.takeLast(100).forEach { messages.put(JSONObject(it.toString())) }
        val title = history.firstOrNull { it.optString("role") == "user" }
            ?.optString("content")?.take(80) ?: "New conversation"
        val body = JSONObject().put("id", conversationId).put("title", title).put("messages", messages)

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
                val code = conn.responseCode
                conn.disconnect()
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
            } catch (error: Exception) {
                if (!isFinishing && !isDestroyed) runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(this, "گفتگو محفوظ نہیں ہو سکی: ${error.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                executor.execute(saveTask)
            } catch (_: RejectedExecutionException) {
                // If the screen is closing, still persist the snapshot on a short-lived worker.
                Thread(saveTask, "star-chat-save").start()
            }
        } else {
            // A response worker saves synchronously before reporting completion to the UI.
            saveTask.run()
        }
    }

    private fun showSessions() {
        if (waitingForReply) {
            Toast.makeText(this, "پہلے موجودہ جواب مکمل ہونے دیں۔", Toast.LENGTH_SHORT).show()
            return
        }
        executor.execute {
            try {
                val conn = (URL(backendUrl() + "/api/v1/conversations").openConnection() as HttpURLConnection)
                conn.connectTimeout = 10000
                conn.readTimeout = 20000
                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    .bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                conn.disconnect()
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                val items = JSONObject(raw).optJSONArray("conversations") ?: JSONArray()
                runOnUiThread {
                    if (items.length() == 0) {
                        AlertDialog.Builder(this).setTitle("Chat Sessions")
                            .setMessage("ابھی کوئی محفوظ گفتگو موجود نہیں۔ پہلے ایک پیغام بھیجیں۔")
                            .setPositiveButton("OK", null).show()
                        return@runOnUiThread
                    }
                    val rows = (0 until items.length()).map { items.getJSONObject(it) }.toMutableList()
                    var filtered = rows.toList()
                    fun sessionLabel(item: JSONObject): String {
                        val title = item.optString("title", "Conversation")
                        val updated = item.optString("updated_at")
                            .replace("T", " ").replace("Z", " UTC").take(19)
                        return if (updated.isBlank()) title else "$title\n$updated"
                    }
                    val search = EditText(this).apply {
                        hint = "گفتگو تلاش کریں..."
                        setTextColor(Color.WHITE)
                        setHintTextColor(muted)
                        setPadding(dp(12), dp(10), dp(12), dp(10))
                        background = rounded(panel, 10)
                    }
                    val list = ListView(this)
                    val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_2,
                        android.R.id.text1, rows.map { sessionLabel(it) }.toMutableList())
                    list.adapter = adapter
                    fun refresh(query: String) {
                        filtered = rows.filter { it.optString("title").contains(query, true) }
                        adapter.clear()
                        adapter.addAll(filtered.map { sessionLabel(it) })
                        adapter.notifyDataSetChanged()
                    }
                    search.addTextChangedListener(object : android.text.TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { refresh(s?.toString().orEmpty()) }
                        override fun afterTextChanged(s: android.text.Editable?) {}
                    })
                    val content = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(16), dp(8), dp(16), 0)
                        addView(search, LinearLayout.LayoutParams(-1, dp(48)))
                        addView(label("گفتگو حذف کرنے کے لیے اسے دیر تک دبائیں", 11f, muted, false).apply {
                            setPadding(dp(3), dp(8), dp(3), dp(5))
                        })
                        addView(list, LinearLayout.LayoutParams(-1, dp(360)))
                    }
                    val dialog = AlertDialog.Builder(this).setTitle("Your Chat Sessions")
                        .setView(content).setNegativeButton("Close", null).create()
                    list.setOnItemClickListener { _, _, position, _ ->
                        filtered.getOrNull(position)?.let { loadConversation(it.optString("id")) }
                        dialog.dismiss()
                    }
                    list.setOnItemLongClickListener { _, _, position, _ ->
                        val selected = filtered.getOrNull(position)
                        if (selected != null) {
                            AlertDialog.Builder(this)
                                .setTitle("Delete conversation?")
                                .setMessage("یہ گفتگو مستقل طور پر حذف ہو جائے گی۔")
                                .setNegativeButton("Cancel", null)
                                .setPositiveButton("Delete") { _, _ ->
                                    deleteConversation(selected.optString("id")) {
                                        rows.remove(selected)
                                        refresh(search.text.toString())
                                    }
                                }
                                .show()
                        }
                        true
                    }
                    dialog.show()
                }
            } catch (error: Exception) {
                runOnUiThread { Toast.makeText(this, "Sessions load نہیں ہو سکے: ${error.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun deleteConversation(id: String, onDeleted: () -> Unit) {
        executor.execute {
            try {
                val conn = (URL(backendUrl() + "/api/v1/conversations/" + android.net.Uri.encode(id))
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    connectTimeout = 10000
                    readTimeout = 20000
                }
                val code = conn.responseCode
                conn.disconnect()
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        onDeleted()
                        Toast.makeText(this, "گفتگو حذف کر دی گئی۔", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(this, "گفتگو حذف نہیں ہو سکی: ${error.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    private fun loadConversation(id: String) {
        executor.execute {
            try {
                val conn = (URL(backendUrl() + "/api/v1/conversations/" + android.net.Uri.encode(id))
                    .openConnection() as HttpURLConnection)
                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    .bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                conn.disconnect()
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                val loaded = JSONObject(raw).optJSONArray("messages") ?: JSONArray()
                runOnUiThread {
                    history.clear()
                    transcript.removeAllViews()
                    for (i in 0 until loaded.length()) {
                        val item = loaded.getJSONObject(i)
                        val role = item.optString("role")
                        val message = item.optString("content")
                        if (role == "user" || role == "assistant") {
                            history.add(JSONObject().put("role", role).put("content", message))
                            addBubble(role, message)
                        }
                    }
                    conversationId = id
                    Toast.makeText(this, "گفتگو کھل گئی", Toast.LENGTH_SHORT).show()
                }
            } catch (error: Exception) {
                runOnUiThread { Toast.makeText(this, "گفتگو نہیں کھل سکی: ${error.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun newChat() {
        if (waitingForReply) {
            Toast.makeText(this, "پہلے موجودہ جواب مکمل ہونے دیں۔", Toast.LENGTH_SHORT).show()
            return
        }
        saveConversation()
        history.clear()
        transcript.removeAllViews()
        conversationId = "chat-" + System.currentTimeMillis()
        addBubble("assistant", "السلام علیکم! میں STAR DEVELOPER AI ہوں۔ نئی گفتگو شروع کریں۔")
        composer.setText("")
    }

    private fun startVoiceInput() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "اپنا سوال بولیں")
            }
            startActivityForResult(intent, voiceRequest)
        } catch (_: Exception) {
            Toast.makeText(this, "Voice input اس ڈیوائس پر دستیاب نہیں۔", Toast.LENGTH_SHORT).show()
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
