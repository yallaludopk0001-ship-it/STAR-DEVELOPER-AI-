package com.stardeveloperai.app

import android.app.Activity
import android.app.AlertDialog
import android.app.ActivityManager
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Build
import android.os.StatFs
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import java.util.Locale
import java.io.File
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.widget.Button
import android.widget.ArrayAdapter
import android.widget.ListView
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val bg = Color.rgb(7, 9, 22)
    private val panel = Color.rgb(20, 23, 47)
    private val accent = Color.rgb(126, 55, 255)
    private val muted = Color.rgb(164, 172, 204)
    private lateinit var messages: LinearLayout
    private lateinit var prompt: EditText
    private lateinit var scroll: ScrollView
    private val networkExecutor = Executors.newSingleThreadExecutor()
    private val projectExecutor = Executors.newSingleThreadExecutor()
    private val backendPrefs by lazy { getSharedPreferences("star_backend_settings", Context.MODE_PRIVATE) }
    private fun backendBaseUrl(): String =
        backendPrefs.getString("base_url", BuildConfig.BACKEND_BASE_URL)?.trim()?.trimEnd('/')
            ?.takeIf { it.isNotBlank() } ?: BuildConfig.BACKEND_BASE_URL
    private val chatHistory = mutableListOf<JSONObject>()
    private var latestProjectFiles: JSONObject? = null
    private var currentConversationId = "chat-" + System.currentTimeMillis()
    private val filePickerRequest = 7301
    private val voiceRequest = 7302
    private val imagePickerRequest = 7303
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false
    private var latestAssistantResponse = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.decorView.systemUiVisibility = 0
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        textToSpeech = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = textToSpeech
                val result = engine?.setLanguage(Locale("ur", "PK"))
                ttsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                    result != TextToSpeech.LANG_NOT_SUPPORTED
                if (!ttsReady) {
                    val fallback = engine?.setLanguage(Locale.getDefault())
                    ttsReady = fallback != TextToSpeech.LANG_MISSING_DATA &&
                        fallback != TextToSpeech.LANG_NOT_SUPPORTED
                }
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(14), dp(8), dp(14), dp(7))
        }

        root.addView(header(), margin(bottom = 9))
        root.addView(welcomeCard(), margin(bottom = 10))

        val workspaceHeading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        workspaceHeading.addView(sectionLabel("YOUR WORKSPACE"), LinearLayout.LayoutParams(0, -2, 1f))
        workspaceHeading.addView(TextView(this).apply {
            text = "EXPLORE TOOLS  ›"
            textSize = 9f
            letterSpacing = 0.7f
            setTextColor(Color.rgb(165, 133, 255))
        })
        root.addView(workspaceHeading, margin(bottom = 7))

        val quickActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, dp(2), 0)
        }
        quickActions.addView(workspaceTile("✦", "Generate code", "نیا کوڈ بنائیں", Color.rgb(83, 55, 190)) {
            prompt.setText("میرے لیے ایک نیا کوڈ پروجیکٹ بنائیں")
            prompt.setSelection(prompt.text.length)
            prompt.requestFocus()
        }, LinearLayout.LayoutParams(dp(166), dp(64)).apply { rightMargin = dp(8) })
        quickActions.addView(workspaceTile("⌘", "Fix a bug", "خرابی درست کریں", Color.rgb(23, 111, 117)) {
            showBugFixer()
        }, LinearLayout.LayoutParams(dp(166), dp(64)).apply { rightMargin = dp(8) })
        quickActions.addView(workspaceTile("▣", "Project builder", "مکمل پروجیکٹ", Color.rgb(112, 54, 174)) {
            showProjectBuilder()
        }, LinearLayout.LayoutParams(dp(166), dp(64)).apply { rightMargin = dp(8) })
        quickActions.addView(workspaceTile("◈", "AI agents", "ذہین ایجنٹس", Color.rgb(145, 91, 35)) {
            showAgents()
        }, LinearLayout.LayoutParams(dp(166), dp(64)).apply { rightMargin = dp(8) })
        quickActions.addView(workspaceTile("⌨", "Code editor", "کوڈ لکھیں اور ترمیم کریں", Color.rgb(37, 93, 166)) {
            startActivity(Intent(this, CodeEditorActivity::class.java))
        }, LinearLayout.LayoutParams(dp(166), dp(64)).apply { rightMargin = dp(8) })
        quickActions.addView(workspaceTile("▣", "Terminal", "کمانڈز چلائیں", Color.rgb(28, 111, 91)) {
            startActivity(Intent(this, ProjectTerminalActivity::class.java))
        }, LinearLayout.LayoutParams(dp(166), dp(64)).apply { rightMargin = dp(8) })
        quickActions.addView(workspaceTile("▤", "Project files", "فائلیں منظم کریں", Color.rgb(52, 78, 150)) {
            startActivity(Intent(this, ProjectFilesActivity::class.java))
        }, LinearLayout.LayoutParams(dp(166), dp(64)).apply { rightMargin = dp(8) })
        quickActions.addView(workspaceTile("✧", "All AI tools", "تمام ڈیولپمنٹ ٹولز", Color.rgb(111, 57, 153)) {
            startActivity(Intent(this, AIWorkspaceActivity::class.java))
        }, LinearLayout.LayoutParams(dp(166), dp(64)).apply { rightMargin = dp(8) })
        quickActions.addView(workspaceTile("◷", "Chat sessions", "محفوظ گفتگو تلاش کریں", Color.rgb(113, 75, 151)) {
            showChatHistory()
        }, LinearLayout.LayoutParams(dp(166), dp(64)).apply { rightMargin = dp(8) })
        quickActions.addView(workspaceTile("⇄", "STAR CONNECT", "محفوظ Termux رابطہ", Color.rgb(27, 112, 125)) {
            startActivity(Intent(this, StarConnectActivity::class.java))
        }, LinearLayout.LayoutParams(dp(166), dp(64)).apply { rightMargin = dp(8) })

        val quickScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            addView(quickActions)
        }
        root.addView(quickScroll, margin(bottom = 10))

        val chatHeading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(7))
        }
        chatHeading.addView(TextView(this).apply {
            text = "AI Workspace"
            textSize = 17f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        chatHeading.addView(TextView(this).apply {
            text = "●  ONLINE"
            textSize = 9f
            letterSpacing = 0.45f
            setTextColor(Color.rgb(79, 230, 165))
            background = rounded(Color.rgb(17, 57, 54), 30)
            setPadding(dp(10), dp(6), dp(10), dp(6))
        })
        root.addView(chatHeading)

        scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            isVerticalScrollBarEnabled = false
            background = rounded(Color.rgb(11, 16, 31), 19)
            setPadding(dp(10), dp(9), dp(10), dp(9))
        }
        messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        scroll.addView(messages)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val greeting = "السلام علیکم! میں STAR DEVELOPER AI ہوں۔ آپ کس قسم کا سافٹ ویئر یا کوڈ بنانا چاہتے ہیں؟"
        addMessage("assistant", greeting)
        latestAssistantResponse = greeting
        chatHistory.add(JSONObject().put("role", "assistant").put("content", greeting))

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(9), dp(6), dp(6), dp(6))
            background = rounded(Color.rgb(20, 24, 48), 19)
        }
        prompt = EditText(this).apply {
            hint = "اپنا سوال یا کوڈ لکھیں..."
            setHintTextColor(muted)
            setTextColor(Color.WHITE)
            textSize = 15f
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            background = null
            setSingleLine(false)
            maxLines = 3
            setPadding(dp(8), dp(7), dp(8), dp(7))
        }
        composer.addView(prompt, LinearLayout.LayoutParams(0, -2, 1f))
        val voice = compactComposerButton("🎙", Color.rgb(42, 48, 78)) { startVoiceInput() }
        composer.addView(voice, LinearLayout.LayoutParams(dp(40), dp(43)).apply { rightMargin = dp(5) })
        val speak = compactComposerButton("🔊", Color.rgb(42, 48, 78)) { speakLatestAnswer() }
        composer.addView(speak, LinearLayout.LayoutParams(dp(40), dp(43)).apply { rightMargin = dp(5) })
        val send = compactComposerButton("➤", accent) {
            val initial = prompt.text.toString().trim()
            val chatIntent = Intent(this, ChatActivity::class.java)
            if (initial.isNotEmpty()) chatIntent.putExtra("initial_prompt", initial)
            prompt.text.clear()
            startActivity(chatIntent)
        }
        composer.addView(send, LinearLayout.LayoutParams(dp(46), dp(43)))
        root.addView(composer, margin(top = 9, bottom = 7))

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = rounded(Color.rgb(15, 19, 39), 17)
            setPadding(dp(3), dp(4), dp(3), dp(4))
        }
        bottomBar.addView(bottomNavButton("⌂", "Home", active = true) { startNewChat() }, LinearLayout.LayoutParams(0, dp(47), 1f))
        bottomBar.addView(bottomNavButton("▤", "Sessions") { showChatHistory() }, LinearLayout.LayoutParams(0, dp(47), 1f))
        bottomBar.addView(bottomNavButton("▦", "Tools") { startActivity(Intent(this, AIWorkspaceActivity::class.java)) }, LinearLayout.LayoutParams(0, dp(47), 1f))
        bottomBar.addView(bottomNavButton("▣", "Files") { startActivity(Intent(this, ProjectFilesActivity::class.java)) }, LinearLayout.LayoutParams(0, dp(47), 1f))
        bottomBar.addView(bottomNavButton("⚙", "Settings") { showBackendSettings() }, LinearLayout.LayoutParams(0, dp(47), 1f))
        root.addView(bottomBar)

        setContentView(root)
        root.post {
            when (intent.getStringExtra("workspace_action")) {
                "builder" -> showProjectBuilder()
                "bugfix" -> showBugFixer()
                "agents" -> showAgents()
                "memory" -> showMemory()
                "history" -> showChatHistory()
                "file" -> chooseFileToAnalyze()
                "image" -> chooseImageToAnalyze()
                "export" -> exportProject()
                "chat" -> prompt.requestFocus()
            }
            intent.removeExtra("workspace_action")
        }
    }

    private fun workspaceTile(icon: String, title: String, subtitle: String, tint: Int, action: () -> Unit): View {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(8), dp(8))
            background = rounded(Color.rgb(19, 28, 48), 15)
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }
        val mark = TextView(this).apply {
            text = icon
            textSize = 19f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(tint, 11)
        }
        tile.addView(mark, LinearLayout.LayoutParams(dp(39), dp(39)).apply { rightMargin = dp(9) })
        val copy = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        copy.addView(TextView(this).apply {
            text = title
            textSize = 12f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
        })
        copy.addView(TextView(this).apply {
            text = subtitle
            textSize = 9f
            setTextColor(muted)
            maxLines = 1
        })
        tile.addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
        tile.addView(TextView(this).apply {
            text = "›"
            textSize = 21f
            setTextColor(muted)
        })
        return tile
    }

    private fun compactComposerButton(label: String, color: Int, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 16f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(color, 13)
            setPadding(0, 0, 0, 0)
            minWidth = 0
            minHeight = 0
            setOnClickListener { action() }
        }

    private fun bottomNavButton(
        symbol: String,
        label: String,
        active: Boolean = false,
        action: () -> Unit
    ): View {
        val activeTint = Color.rgb(190, 160, 255)
        val item = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            background = if (active) rounded(Color.rgb(43, 31, 77), 13) else rounded(Color.TRANSPARENT, 13)
            setPadding(dp(2), dp(4), dp(2), dp(4))
            setOnClickListener { action() }
        }
        item.addView(TextView(this).apply {
            text = symbol
            textSize = 17f
            gravity = Gravity.CENTER
            setTextColor(if (active) activeTint else Color.rgb(143, 170, 235))
        })
        item.addView(TextView(this).apply {
            text = label
            textSize = 9f
            letterSpacing = 0.1f
            gravity = Gravity.CENTER
            setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(if (active) activeTint else muted)
        })
        return item
    }

    private fun showMoreTools() {
        val labels = arrayOf(
            "AI Workspace", "Compare AI", "AI Code Editor", "Terminal",
            "Bug Fixer", "Project Memory", "Chat History", "File Analyzer",
            "Analyze Image", "Export Project ZIP", "Backend Settings", "STAR CONNECT",\n            "Manage AI Provider Keys", "Select AI Provider / Model", "Paired Developer Worker"
        )
        AlertDialog.Builder(this).setTitle("STAR AI Tools")
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> startActivity(Intent(this, AIWorkspaceActivity::class.java))
                    1 -> compareAiResponses()
                    2 -> startActivity(Intent(this, CodeEditorActivity::class.java))
                    3 -> startActivity(Intent(this, ProjectTerminalActivity::class.java))
                    4 -> showBugFixer()
                    5 -> showMemory()
                    6 -> showChatHistory()
                    7 -> chooseFileToAnalyze()
                    8 -> chooseImageToAnalyze()
                    9 -> exportProject()
                    10 -> showBackendSettings()
                    11 -> startActivity(Intent(this, StarConnectActivity::class.java))\n                    12 -> showApiKeySettings()\n                    13 -> showActiveProviderSelector()\n                    14 -> showDeveloperWorkerControls()
                }
            }.show()
    }

    private fun header(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(3), 0, dp(3))
        }
        fun actionButton(symbol: String, description: String, action: () -> Unit): TextView =
            TextView(this).apply {
                text = symbol
                contentDescription = description
                textSize = 22f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = rounded(Color.rgb(25, 32, 49), 13)
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
        row.addView(actionButton("☰", "Open tools and navigation") { showMoreTools() },
            LinearLayout.LayoutParams(dp(42), dp(42)))
        row.addView(TextView(this).apply {
            text = "✦"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(174, 113, 255))
        }, LinearLayout.LayoutParams(dp(35), dp(42)))
        val title = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(11), 0, 0, 0)
        }
        title.addView(TextView(this).apply {
            text = "STAR DEVELOPER AI"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        title.addView(TextView(this).apply {
            text = "BUILD  •  CODE  •  INNOVATE"
            textSize = 9f
            letterSpacing = 0.8f
            setTextColor(muted)
        })
        row.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(actionButton("◷", "Open saved sessions") { showChatHistory() },
            LinearLayout.LayoutParams(dp(42), dp(42)).apply { rightMargin = dp(7) })
        row.addView(actionButton("＋", "Start a new chat") { startNewChat() },
            LinearLayout.LayoutParams(dp(42), dp(42)))
        return row
    }

    private fun startNewChat() {
        if (chatHistory.any { it.optString("role") == "user" }) saveCurrentConversation()
        chatHistory.clear()
        messages.removeAllViews()
        currentConversationId = "chat-" + System.currentTimeMillis()
        val greeting = "السلام علیکم! میں STAR DEVELOPER AI ہوں۔ آپ کس قسم کا سافٹ ویئر یا کوڈ بنانا چاہتے ہیں؟"
        chatHistory.add(JSONObject().put("role", "assistant").put("content", greeting))
        latestAssistantResponse = greeting
        addMessage("assistant", greeting)
        prompt.setText("")
        Toast.makeText(this, "نئی گفتگو شروع ہوگئی", Toast.LENGTH_SHORT).show()
    }

    private fun welcomeCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(13), dp(15), dp(12))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(48, 25, 105), Color.rgb(17, 34, 78), Color.rgb(13, 20, 43))
            ).apply {
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.rgb(87, 62, 166))
            }
        }
        card.addView(TextView(this).apply {
            text = "Your ideas. Built with AI."
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        card.addView(TextView(this).apply {
            text = "Code لکھیں، bugs حل کریں اور اپنے پروجیکٹس بنائیں۔"
            textSize = 12f
            setTextColor(Color.rgb(211, 222, 245))
            setPadding(0, dp(4), 0, dp(8))
        })
        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val metrics = TextView(this).apply {
            text = "AI Chat  •  Code Editor  •  Projects  •  Terminal"
            textSize = 11f
            setTextColor(Color.rgb(220, 229, 248))
            gravity = Gravity.CENTER_VERTICAL
        }
        bottomRow.addView(metrics, LinearLayout.LayoutParams(0, dp(38), 1f))
        val serverCheck = Button(this).apply {
            text = "سرور چیک"
            textSize = 10f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(48, 83, 164), 10)
            setPadding(dp(8), 0, dp(8), 0)
            minHeight = dp(36)
            setOnClickListener { checkBackendStatus() }
        }
        bottomRow.addView(serverCheck, LinearLayout.LayoutParams(-2, dp(36)))
        card.addView(bottomRow)
        card.addView(systemStatusRow(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })
        card.addView(projectOverviewCard(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })
        card.addView(aiServiceStatusCard(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })
        return card
    }

    private fun aiServiceStatusCard(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(9), dp(8))
            background = rounded(Color.rgb(13, 20, 43), 12)
        }
        val copy = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        copy.addView(TextView(this).apply {
            text = "AI SERVICE STATUS"
            textSize = 9f
            letterSpacing = 0.6f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.rgb(190, 177, 255))
        })
        copy.addView(TextView(this).apply {
            text = "Backend health check • Model availability is confirmed by a successful AI request"
            textSize = 9f
            setTextColor(muted)
            setPadding(0, dp(3), 0, 0)
            maxLines = 2
        })
        row.addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
        val check = Button(this).apply {
            text = "Check"
            textSize = 10f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(48, 83, 164), 10)
            setPadding(dp(9), 0, dp(9), 0)
            minHeight = dp(34)
            setOnClickListener { checkBackendStatus() }
        }
        row.addView(check)
        return row
    }

    private fun projectOverviewCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), dp(9), dp(11), dp(9))
            background = rounded(Color.rgb(13, 20, 43), 13)
        }
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        heading.addView(TextView(this).apply {
            text = "PROJECT OVERVIEW"
            textSize = 9f
            letterSpacing = 0.7f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.rgb(190, 177, 255))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(TextView(this).apply {
            text = "OPEN FILES  ›"
            textSize = 9f
            setTextColor(Color.rgb(165, 133, 255))
            isClickable = true
            setOnClickListener { startActivity(Intent(this@MainActivity, ProjectFilesActivity::class.java)) }
        })
        card.addView(heading)
        val summary = TextView(this).apply {
            text = "پروجیکٹ ڈیٹا لوڈ ہو رہا ہے..."
            textSize = 11f
            setTextColor(Color.rgb(220, 229, 248))
            setPadding(0, dp(6), 0, dp(5))
        }
        card.addView(summary)
        val recentContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        card.addView(recentContainer)
        projectExecutor.execute {
            val projectsRoot = File(filesDir, "STARProjects")
            val projects = projectsRoot.listFiles()?.filter { it.isDirectory }
                ?.sortedByDescending { it.lastModified() } ?: emptyList()
            var fileCount = 0
            var folderCount = 0
            var totalBytes = 0L
            try {
                if (projectsRoot.exists()) {
                    projectsRoot.walkTopDown().maxDepth(8).take(5000).forEach { entry ->
                        if (entry.isDirectory) folderCount++ else {
                            fileCount++
                            totalBytes += entry.length()
                        }
                    }
                }
            } catch (_: Exception) { }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                summary.text = "${projects.size} projects  •  ${fileCount} files  •  ${folderCount} folders  •  ${formatBytes(totalBytes)}"
                recentContainer.removeAllViews()
                if (projects.isEmpty()) {
                    recentContainer.addView(TextView(this).apply {
                        text = "ابھی کوئی پروجیکٹ موجود نہیں — Project Builder سے پہلا پروجیکٹ بنائیں۔"
                        textSize = 10f
                        setTextColor(muted)
                    })
                } else {
                    projects.take(3).forEach { project ->
                        val row = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(0, dp(4), 0, dp(4))
                            isClickable = true
                            isFocusable = true
                            setOnClickListener { startActivity(Intent(this@MainActivity, ProjectFilesActivity::class.java)) }
                        }
                        row.addView(TextView(this).apply {
                            text = "▣  " + project.name
                            textSize = 11f
                            setTextColor(Color.WHITE)
                        }, LinearLayout.LayoutParams(0, -2, 1f))
                        row.addView(TextView(this).apply {
                            text = java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT).format(java.util.Date(project.lastModified()))
                            textSize = 9f
                            setTextColor(muted)
                        })
                        recentContainer.addView(row)
                    }
                }
            }
        }
        return card
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        if (bytes < 1024L * 1024L * 1024L) return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        return String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }

    private fun systemStatusRow(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dataStats = try {
            val stat = StatFs(Environment.getDataDirectory().absolutePath)
            val total = stat.totalBytes.coerceAtLeast(1L)
            val free = stat.availableBytes.coerceAtLeast(0L)
            val usedPercent = (((total - free).toDouble() / total) * 100.0).toInt().coerceIn(0, 100)
            val totalGb = total / (1024.0 * 1024.0 * 1024.0)
            val freeGb = free / (1024.0 * 1024.0 * 1024.0)
            Pair("$usedPercent% used", String.format(Locale.US, "%.1f GB free / %.1f GB", freeGb, totalGb))
        } catch (_: Exception) {
            Pair("Unavailable", "Storage information unavailable")
        }
        val memoryStats = try {
            val manager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val info = ActivityManager.MemoryInfo()
            manager.getMemoryInfo(info)
            val total = info.totalMem.coerceAtLeast(1L)
            val used = (total - info.availMem).coerceAtLeast(0L)
            val percent = ((used.toDouble() / total) * 100.0).toInt().coerceIn(0, 100)
            Pair("$percent% used", String.format(Locale.US, "%.1f / %.1f GB", used / (1024.0 * 1024.0 * 1024.0), total / (1024.0 * 1024.0 * 1024.0)))
        } catch (_: Exception) {
            Pair("Unavailable", "Memory information unavailable")
        }
        fun metric(title: String, value: String, detail: String, tint: Int): View {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(9), dp(8), dp(7), dp(8))
                background = rounded(Color.rgb(13, 20, 43), 12)
            }
            item.addView(TextView(this).apply {
                text = title.uppercase(Locale.US)
                textSize = 8f
                letterSpacing = 0.6f
                setTextColor(muted)
            })
            item.addView(TextView(this).apply {
                text = value
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(tint)
                setPadding(0, dp(3), 0, dp(2))
            })
            item.addView(TextView(this).apply {
                text = detail
                textSize = 9f
                setTextColor(Color.rgb(190, 201, 226))
                maxLines = 1
            })
            return item
        }
        row.addView(metric("Device storage", dataStats.first, dataStats.second, Color.rgb(74, 211, 183)),
            LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(6) })
        row.addView(metric("System RAM", memoryStats.first, memoryStats.second, Color.rgb(151, 132, 255)),
            LinearLayout.LayoutParams(0, -2, 1f))
        return row
    }

    private fun showApiKeySettings() {
        val providers = arrayOf("Groq", "OpenAI", "DeepSeek", "Google Gemini", "OpenRouter (Free Models)")
        val ids = arrayOf("groq", "openai", "deepseek", "gemini", "openrouter")
        val labels = providers.indices.map { index ->
            providers[index] + if (ApiKeyStore.get(this, ids[index]).isNotBlank()) "  •  Saved" else "  •  Not added"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Manage AI Provider Keys")
            .setItems(labels) { _, index ->
                val keyField = EditText(this).apply {
                    hint = "Paste your ${providers[index]} API key"
                    setTextColor(Color.WHITE)
                    setHintTextColor(muted)
                    inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                    setSingleLine(true)
                }
                val existing = ApiKeyStore.get(this, ids[index])
                if (existing.isNotBlank()) keyField.setText(existing)
                AlertDialog.Builder(this)
                    .setTitle(providers[index] + " API Key")
                    .setMessage("The key is encrypted on this device. It is used only for requests sent to this provider.")
                    .setView(keyField)
                    .setNegativeButton("Cancel", null)
                    .setNeutralButton("Remove") { _, _ ->
                        ApiKeyStore.remove(this, ids[index])
                        Toast.makeText(this, "API key removed", Toast.LENGTH_SHORT).show()
                    }
                    .setPositiveButton("Save") { _, _ ->
                        val key = keyField.text.toString().trim()
                        if (key.length < 12) {
                            Toast.makeText(this, "Enter a valid API key", Toast.LENGTH_LONG).show()
                        } else {
                            ApiKeyStore.save(this, ids[index], key)
                            Toast.makeText(this, "API key saved securely", Toast.LENGTH_SHORT).show()
                        }
                    }.show()
            }.setNegativeButton("Close", null).show()
    }

    private fun showActiveProviderSelector() {
        val ids = ApiKeyStore.savedProviders(this)
        if (ids.isEmpty()) {
            Toast.makeText(this, "Add an AI API key first.", Toast.LENGTH_LONG).show()
            showApiKeySettings()
            return
        }
        val names = mapOf("groq" to "Groq", "openai" to "OpenAI", "deepseek" to "DeepSeek", "gemini" to "Google Gemini", "openrouter" to "OpenRouter Free")
        val current = ApiKeyStore.selectedProvider(this)
        val labels = ids.map { (names[it] ?: it) + if (it == current) "  ✓ ACTIVE" else "" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Select Active AI Provider")
            .setSingleChoiceItems(labels, ids.indexOf(current)) { dialog, which ->
                val selected = ids[which]
                ApiKeyStore.setActiveProvider(this, selected)
                dialog.dismiss()
                showModelSelector(selected)
                Toast.makeText(this, (names[selected] ?: selected) + " is now active.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showModelSelector(provider: String) {
        val models = when (provider) {
            "openai" -> arrayOf("gpt-4o-mini", "gpt-4o")
            "groq" -> arrayOf("openai/gpt-oss-120b", "llama-3.3-70b-versatile")
            "deepseek" -> arrayOf("deepseek-chat", "deepseek-reasoner")
            "openrouter" -> arrayOf("openrouter/free")
            "gemini" -> arrayOf("gemini-4-hydrogen", "gemini-helium", "gemini-3.8-flash", "gemini-3.5-flash-lite")
            else -> return
        }
        val current = ApiKeyStore.model(this, provider)
        AlertDialog.Builder(this)
            .setTitle("Select ${provider.uppercase()} Model")
            .setSingleChoiceItems(models, models.indexOf(current).coerceAtLeast(0)) { dialog, which ->
                ApiKeyStore.setModel(this, provider, models[which])
                dialog.dismiss()
                Toast.makeText(this, "Model saved: " + models[which], Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showDeveloperWorkerControls() {
        val details = TextView(this).apply {
            text = "Worker connection: UNKNOWN\\n\\nUse CHECK WORKER to verify the last authenticated poll received by the backend. Connected means the worker polled within the last 30 seconds. Starting the worker only requests a Termux launch; it does not prove a connection."
            setTextColor(muted)
            textSize = 13f
            setPadding(dp(18), dp(8), dp(18), dp(8))
        }
        AlertDialog.Builder(this)
            .setTitle("Developer Worker")
            .setView(details)
            .setNegativeButton("Close", null)
            .setPositiveButton("START PAIRED WORKER") { _, _ -> TermuxBridge.startWorker(this) }
            .setNeutralButton("CHECK WORKER") { _, _ -> showWorkerStatusCheck() }
            .show()
    }

    private fun showWorkerStatusCheck() {
        val tokenInput = EditText(this).apply {
            hint = "Remote Agent Admin Token"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Check paired worker")
            .setMessage("Enter the backend Remote Agent Admin Token.")
            .setView(tokenInput)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("CHECK") { _, _ ->
                val token = tokenInput.text.toString().trim()
                if (token.length < 32) {
                    Toast.makeText(this, "Admin token must be at least 32 characters.", Toast.LENGTH_LONG).show()
                } else networkExecutor.execute {
                    try {
                        val base = backendBaseUrl().trimEnd('/')
                        val url = URL(base + "/api/v1/remote-agent/worker/status")
                        val conn = (url.openConnection() as HttpURLConnection).apply {
                            requestMethod = "GET"
                            connectTimeout = 10000
                            readTimeout = 10000
                            setRequestProperty("X-Remote-Agent-Admin-Token", token)
                            setRequestProperty("Accept", "application/json")
                        }
                        val code = conn.responseCode
                        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                        val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                        conn.disconnect()
                        if (code !in 200..299) throw IllegalStateException("HTTP $code: " + raw.take(300))
                        val data = JSONObject(raw)
                        val connected = data.optBoolean("connected", false)
                        val age = if (data.isNull("seconds_since_last_seen")) "never" else data.optInt("seconds_since_last_seen").toString() + " seconds ago"
                        runOnUiThread {
                            AlertDialog.Builder(this)
                                .setTitle(if (connected) "Worker connected" else "Worker disconnected")
                                .setMessage("Status: " + data.optString("status") + "\\nLast worker poll: " + age + "\\nConnection threshold: 30 seconds")
                                .setPositiveButton("OK", null)
                                .show()
                        }
                    } catch (e: Exception) {
                        runOnUiThread {
                            AlertDialog.Builder(this).setTitle("Worker status check failed")
                                .setMessage(e.message ?: "Could not contact the backend.")
                                .setPositiveButton("OK", null).show()
                        }
                    }
                }
            }
            .show()
    }

    private fun checkBackendStatus(baseUrl: String = backendBaseUrl()) {
        networkExecutor.execute {
            try {
                val conn = (URL(baseUrl.removeSuffix("/") + "/health").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                val code = conn.responseCode
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val status = JSONObject(raw).optString("status", "unknown")
                runOnUiThread {
                    Toast.makeText(this, if (code == 200 && status == "healthy") "Backend is online" else "Backend status: " + status, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Backend offline or unreachable: " + e.message, Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun sectionLabel(value: String): TextView = TextView(this).apply {
        text = value
        textSize = 10f
        letterSpacing = 0.65f
        setTypeface(null, Typeface.BOLD)
        setTextColor(muted)
    }

    private fun actionButton(label: String, value: String): Button = Button(this).apply {
        text = label
        textSize = 11f
        isAllCaps = false
        setTextColor(Color.rgb(220, 229, 248))
        background = rounded(panel, 12)
        setPadding(dp(4), 0, dp(4), 0)
        setOnClickListener {
            prompt.setText(value)
            prompt.setSelection(prompt.text.length)
            prompt.requestFocus()
        }
    }



    private fun saveCurrentConversation() {
        if (chatHistory.isEmpty()) return
        val snapshot = JSONArray()
        chatHistory.takeLast(100).forEach { snapshot.put(JSONObject(it.toString())) }
        val title = chatHistory.firstOrNull { it.optString("role") == "user" }?.optString("content")?.take(80) ?: "New conversation"
        val body = JSONObject().put("id", currentConversationId).put("title", title).put("messages", snapshot)
        networkExecutor.execute {
            try {
                val conn = (URL(backendBaseUrl().removeSuffix("/") + "/api/v1/conversations").openConnection() as HttpURLConnection).apply {
                    requestMethod = "PUT"; connectTimeout = 10000; readTimeout = 20000; doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                conn.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
                conn.responseCode
                conn.disconnect()
            } catch (_: Exception) { }
        }
    }

    private fun showChatHistory() {
        startActivity(Intent(this, ChatActivity::class.java).putExtra("open_sessions", true))
    }

    private fun deleteConversation(id: String) {
        networkExecutor.execute {
            try {
                val conn = (URL(backendBaseUrl().removeSuffix("/") +
                    "/api/v1/conversations/" + Uri.encode(id)).openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    connectTimeout = 10000
                    readTimeout = 15000
                }
                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() }
                conn.disconnect()
                if (code !in 200..299) throw IllegalStateException("HTTP $code: $raw")
                runOnUiThread {
                    if (id == currentConversationId) {
                        chatHistory.clear()
                        messages.removeAllViews()
                        currentConversationId = "chat-" + System.currentTimeMillis()
                        val greeting = "Hello! I am STAR DEVELOPER AI. What software or code would you like to build?"
                        addMessage("assistant", greeting)
                        chatHistory.add(JSONObject().put("role", "assistant").put("content", greeting))
                        latestAssistantResponse = greeting
                    }
                    Toast.makeText(this, "Conversation deleted", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Delete failed: " + e.message, Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun compareAiResponses() {
        if (chatHistory.none { it.optString("role") == "user" }) {
            Toast.makeText(this, "Please send a message in Chat first.", Toast.LENGTH_LONG).show()
            return
        }
        val request = JSONObject()
            .put("task_type", "coding")
            .put("max_tokens", 2048)
            .put("messages", JSONArray(chatHistory.map { JSONObject(it.toString()) }))
        Toast.makeText(this, "Please try again.", Toast.LENGTH_SHORT).show()
        apiPost("/api/v1/chat/compare", request) { result ->
            val results = result.optJSONArray("results") ?: JSONArray()
            if (results.length() == 0) {
                addMessage("assistant", "No items available.")
                return@apiPost
            }
            val report = (0 until results.length()).joinToString("\n\n") { index ->
                val item = results.getJSONObject(index)
                val provider = item.optString("provider",
                    item.optString("requested_provider", "AI"))
                val answer = item.optString("response")
                if (answer.isNotBlank()) "【$provider】\n$answer"
                else "Please try again." + item.optString("error", "No response")
            }
            latestAssistantResponse = report
            addMessage("assistant", "AI PROVIDER COMPARISON\n\n$report")
        }
    }

    private fun loadConversation(id: String) {
        networkExecutor.execute {
            try {
                val conn = (URL(backendBaseUrl().removeSuffix("/") + "/api/v1/conversations/" + Uri.encode(id)).openConnection() as HttpURLConnection)
                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() }
                conn.disconnect()
                if (code !in 200..299) throw IllegalStateException("HTTP " + code)
                val loaded = JSONObject(raw).optJSONArray("messages") ?: JSONArray()
                runOnUiThread {
                    chatHistory.clear()
                    messages.removeAllViews()
                    for (i in 0 until loaded.length()) {
                        val msg = loaded.getJSONObject(i)
                        val role = msg.optString("role")
                        val content = msg.optString("content")
                        if (role == "user" || role == "assistant") {
                            chatHistory.add(JSONObject().put("role", role).put("content", content))
                            addMessage(role, content)
                        }
                    }
                    currentConversationId = id
                    Toast.makeText(this, "Conversation loaded", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Could not load chat: " + e.message, Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun chooseFileToAnalyze() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, filePickerRequest)
    }

    @Deprecated("Uses Android document picker")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == filePickerRequest && resultCode == Activity.RESULT_OK) {
            data?.data?.let { analyzeSelectedFile(it) }
        } else if (requestCode == imagePickerRequest && resultCode == Activity.RESULT_OK) {
            data?.data?.let { analyzeSelectedImage(it) }
        } else if (requestCode == voiceRequest && resultCode == Activity.RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                val existing = prompt.text.toString()
                val combined = if (existing.isBlank()) spoken else "$existing $spoken"
                prompt.setText(combined)
                prompt.setSelection(prompt.text.length)
            }
        }
    }

    private fun chooseImageToAnalyze() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        startActivityForResult(intent, imagePickerRequest)
    }
    private fun analyzeSelectedImage(uri: Uri) {        val question = prompt.text.toString().trim().ifBlank { "Describe the contents of this image in detail." }
        networkExecutor.execute {
            try {
                val name = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else "image"
                } ?: "image"
                val mime = contentResolver.getType(uri) ?: "image/jpeg"
                val boundary = "----STARIMAGE" + System.currentTimeMillis()
                val conn = (URL(backendBaseUrl().removeSuffix("/") + "/api/v1/images/analyze").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 180000
                    doOutput = true
                    setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary)
                }
                conn.outputStream.use { output ->
                    fun write(value: String) { output.write(value.toByteArray(StandardCharsets.UTF_8)) }
                    write("--" + boundary + "\r\nContent-Disposition: form-data; name=\"question\"\r\n\r\n" + question + "\r\n")
                    write("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + name.replace("\"", "") + "\"\r\nContent-Type: " + mime + "\r\n\r\n")
                    contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > 5 * 1024 * 1024) throw IllegalArgumentException("Image must be 5 MB or smaller.")
                            output.write(buffer, 0, count)
                        }
                    } ?: throw IllegalStateException("Image operation completed.")
                    write("\r\n--" + boundary + "--\r\n")
                }
                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() }
                conn.disconnect()
                if (code !in 200..299) throw IllegalStateException("HTTP " + code + ": " + raw)
                val result = JSONObject(raw)
                val answer = "Image operation completed." + name + ") — " + result.optString("provider") + "\n\n" + result.optString("analysis")
                runOnUiThread {
                    latestAssistantResponse = answer
                    addMessage("assistant", answer)
                    prompt.text.clear()
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Image analysis failed: " + e.message, Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun speakLatestAnswer() {
        if (latestAssistantResponse.isBlank()) {
            Toast.makeText(this, "No items available.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!ttsReady || textToSpeech == null) {
            Toast.makeText(this, "Please try again.", Toast.LENGTH_LONG).show()
            return
        }
        textToSpeech?.speak(latestAssistantResponse, TextToSpeech.QUEUE_FLUSH, null, "star-ai-answer")
    }

    private fun startVoiceInput() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your question.")
            }
            startActivityForResult(intent, voiceRequest)
        } catch (_: Exception) {
            Toast.makeText(this, "This feature is not available.", Toast.LENGTH_LONG).show()
        }
    }

    private fun analyzeSelectedFile(uri: Uri) {
        networkExecutor.execute {
            try {
                val name = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else "upload.txt"
                } ?: "upload.txt"
                val boundary = "----STARAI" + System.currentTimeMillis()
                val conn = (URL(backendBaseUrl().removeSuffix("/") + "/api/v1/files/analyze").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; connectTimeout = 15000; readTimeout = 180000; doOutput = true
                    setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary)
                }
                conn.outputStream.use { output ->
                    fun write(value: String) { output.write(value.toByteArray(StandardCharsets.UTF_8)) }
                    write("--" + boundary + "\r\nContent-Disposition: form-data; name=\"question\"\r\n\r\nSummarize this file and identify important issues.\r\n")
                    write("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + name.replace("\"", "") + "\"\r\nContent-Type: application/octet-stream\r\n\r\n")
                    contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > 5 * 1024 * 1024) throw IllegalArgumentException("File must be 5 MB or smaller")
                            output.write(buffer, 0, count)
                        }
                    } ?: throw IllegalStateException("Cannot open selected file")
                    write("\r\n--" + boundary + "--\r\n")
                }
                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() }
                conn.disconnect()
                if (code !in 200..299) throw IllegalStateException("HTTP " + code + ": " + raw)
                val result = JSONObject(raw)
                runOnUiThread {
                    latestAssistantResponse = "File analysis: " + name + "\n\n" + result.optString("analysis")
                    addMessage("assistant", latestAssistantResponse)
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "File analysis failed: " + e.message, Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun toolButton(label: String, action: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 11f
        isAllCaps = false
        setTextColor(Color.rgb(220, 229, 248))
        background = rounded(panel, 12)
        setPadding(dp(8), 0, dp(8), 0)
        layoutParams = LinearLayout.LayoutParams(-2, dp(42)).apply { rightMargin = dp(7) }
        setOnClickListener { action() }
    }

    private fun inputDialog(title: String, hint: String, onSubmit: (String) -> Unit) {
        val field = EditText(this).apply {
            this.hint = hint
            setTextColor(Color.WHITE)
            setHintTextColor(muted)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            minLines = 3
            maxLines = 7
            background = rounded(panel, 12)
        }
        val wrap = LinearLayout(this).apply {
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(field, LinearLayout.LayoutParams(-1, -2))
        }
        AlertDialog.Builder(this).setTitle(title).setView(wrap)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Continue") { _, _ ->
                val value = field.text.toString().trim()
                if (value.isNotEmpty()) onSubmit(value)
            }.show()
    }

    private fun apiPost(path: String, body: JSONObject, onSuccess: (JSONObject) -> Unit) {
        networkExecutor.execute {
            try {
                val base = backendBaseUrl().removeSuffix("/")
                val conn = (URL("$base$path").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 180000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                conn.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
                val status = conn.responseCode
                val stream = if (status in 200..299) conn.inputStream else conn.errorStream
                val raw = stream.bufferedReader().use { it.readText() }
                conn.disconnect()
                if (status !in 200..299) throw IllegalStateException("HTTP $status: $raw")
                val result = JSONObject(raw)
                runOnUiThread { onSuccess(result) }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Request failed: ${e.message}", Toast.LENGTH_LONG).show()
                    addMessage("assistant", "Backend error: ${e.message}")
                }
            }
        }
    }

    private fun showProjectBuilder() {
        inputDialog("AI Project Builder", "Example: Build an expense tracker in Python.") { description ->
            Toast.makeText(this, "Please try again.", Toast.LENGTH_SHORT).show()
            apiPost("/api/v1/projects/generate", JSONObject()
                .put("description", description).put("language", "python")
                .put("project_id", "star-project")) { result ->
                val files = result.optJSONObject("files")
                if (files == null || files.length() == 0) {
                    addMessage("assistant", "Please try again.")
                    return@apiPost
                }
                latestProjectFiles = files
                val names = files.keys().asSequence().toList().joinToString("\n")
                addMessage("assistant", "Saved successfully.")
                persistGeneratedProject(description, files) { savedDir ->
                    latestProjectDirectory = savedDir
                    addMessage("assistant", "Project files saved. You can now ask AI agents to prepare changes for review.")
                    Toast.makeText(this, "Project saved in STARProjects/${savedDir.name}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun persistGeneratedProject(description: String, files: JSONObject, onSaved: (File) -> Unit) {
        projectExecutor.execute {
            var projectDir: File? = null
            try {
                if (files.length() > 500) throw IllegalArgumentException("Project contains more than 500 files.")
                val root = File(filesDir, "STARProjects").apply { if (!exists() && !mkdirs()) error("Please try again.") }
                val slug = description.lowercase()
                    .replace(Regex("[^a-z0-9\\u0600-\\u06FF]+"), "-")
                    .trim('-').take(36).ifBlank { "generated-project" }
                var candidate = File(root, slug)
                var suffix = 2
                while (candidate.exists()) {
                    candidate = File(root, "$slug-$suffix")
                    suffix++
                }
                if (!candidate.mkdir()) throw IllegalStateException("Please try again.")
                projectDir = candidate
                var totalBytes = 0L
                val rootCanonical = candidate.canonicalFile
                val iterator = files.keys()
                while (iterator.hasNext()) {
                    val relative = iterator.next()
                    if (relative.isBlank() || relative.startsWith("/") || relative.contains("\\") ||
                        relative.split("/").any { it.isBlank() || it == "." || it == ".." }) {
                        throw IllegalArgumentException("Please try again.")
                    }
                    val value = files.opt(relative)
                    if (value !is String) throw IllegalArgumentException("File content is not text: $relative")
                    val bytes = value.toByteArray(StandardCharsets.UTF_8)
                    totalBytes += bytes.size
                    if (bytes.size > 2 * 1024 * 1024 || totalBytes > 10L * 1024 * 1024) {
                        throw IllegalArgumentException("Please try again.")
                    }
                    val target = File(candidate, relative)
                    if (!ProjectPathGuard.isSafeChild(rootCanonical, target)) {
                        throw SecurityException("Saved successfully.")
                    }
                    target.parentFile?.let { if (!it.exists() && !it.mkdirs()) error("Please try again.") }
                    val temporary = File(target.parentFile, target.name + ".star-tmp")
                    temporary.writeBytes(bytes)
                    if (!temporary.renameTo(target)) {
                        temporary.delete()
                        throw IllegalStateException("Saved successfully.")
                    }
                }
                runOnUiThread { onSaved(candidate) }
            } catch (e: Exception) {
                projectDir?.deleteRecursively()
                runOnUiThread {
                    addMessage("assistant", "Saved successfully.")
                    Toast.makeText(this, "Project save failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun showBugFixer() {
        inputDialog("AI Bug Fixer", "Code operation completed.") { input ->
            val split = input.split("\nERROR:\n", limit = 2)
            val code = split[0]
            val error = if (split.size > 1) split[1] else "Please review and fix any bugs in this code."
            apiPost("/api/v1/code/fix", JSONObject()
                .put("language", "python").put("code", code).put("error", error)) { result ->
                latestAssistantResponse = "Corrected code:\n" + result.optString("corrected_code")
                addMessage("assistant", latestAssistantResponse)
            }
        }
    }

    private fun showAgents() {
        val files = latestProjectFiles
        if (files == null || files.length() == 0 || latestProjectDirectory?.isDirectory != true) {
            Toast.makeText(this, "Generate a project first, then ask AI agents to modify it.", Toast.LENGTH_LONG).show()
            return
        }
        inputDialog("AI Coding Agent", "Describe the feature or bug you want changed...") { task ->
            Toast.makeText(this, "Preparing a reviewable code change...", Toast.LENGTH_SHORT).show()
            apiPost("/api/v1/agents/changes/propose", JSONObject()
                .put("task", task)
                .put("files", JSONObject(files.toString()))) { result ->
                val changes = result.optJSONArray("changes") ?: JSONArray()
                if (changes.length() == 0) {
                    Toast.makeText(this, "No code changes were proposed.", Toast.LENGTH_LONG).show()
                    return@apiPost
                }
                showProjectChangeReview(task, changes, result.optString("provider", "AI"))
            }
        }
    }

    private fun showBackendSettings() {
        val field = EditText(this).apply {
            hint = "http://127.0.0.1:8000"
            setText(backendBaseUrl())
            setTextColor(Color.WHITE)
            setHintTextColor(muted)
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = rounded(panel, 12)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(TextView(this@MainActivity).apply {
                text = "تمام API requests اس سرور پر بھیجی جائیں گی۔ اسی فون کے Termux کے لیے http://127.0.0.1:8000 استعمال کریں۔"
                setTextColor(muted)
                textSize = 12f
                setPadding(0, 0, 0, dp(10))
            })
            addView(field, LinearLayout.LayoutParams(-1, -2))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Backend Settings")
            .setView(content)
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Test Connection", null)
            .setPositiveButton("Save", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = field.text.toString().trim().trimEnd('/')
                val parsed = Uri.parse(value)
                if ((parsed.scheme != "http" && parsed.scheme != "https") || parsed.host.isNullOrBlank()) {
                    field.error = "درست URL درج کریں، مثلاً http://127.0.0.1:8000"
                    return@setOnClickListener
                }
                backendPrefs.edit().putString("base_url", value).apply()
                Toast.makeText(this, "Backend URL محفوظ ہوگیا", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val value = field.text.toString().trim().trimEnd('/')
                val parsed = Uri.parse(value)
                if ((parsed.scheme != "http" && parsed.scheme != "https") || parsed.host.isNullOrBlank()) {
                    field.error = "درست URL درج کریں"
                } else {
                    checkBackendStatus(value)
                }
            }
        }
        dialog.show()
    }

    private fun checkBackendStatus(baseUrl: String = backendBaseUrl()) {
        networkExecutor.execute {
            try {
                val conn = (URL(baseUrl.removeSuffix("/") + "/health").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                val code = conn.responseCode
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val status = JSONObject(raw).optString("status", "unknown")
                runOnUiThread {
                    Toast.makeText(this, if (code == 200 && status == "healthy") "Backend is online" else "Backend status: " + status, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Backend offline or unreachable: " + e.message, Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun sectionLabel(value: String): TextView = TextView(this).apply {
        text = value
        textSize = 10f
        letterSpacing = 0.65f
        setTypeface(null, Typeface.BOLD)
        setTextColor(muted)
    }

    private fun actionButton(label: String, value: String): Button = Button(this).apply {
        text = label
        textSize = 11f
        isAllCaps = false
        setTextColor(Color.rgb(220, 229, 248))
        background = rounded(panel, 12)
        setPadding(dp(4), 0, dp(4), 0)
        setOnClickListener {
            prompt.setText(value)
            prompt.setSelection(prompt.text.length)
            prompt.requestFocus()
        }
    }



    private fun saveCurrentConversation() {
        if (chatHistory.isEmpty()) return
        val snapshot = JSONArray()
        chatHistory.takeLast(100).forEach { snapshot.put(JSONObject(it.toString())) }
        val title = chatHistory.firstOrNull { it.optString("role") == "user" }?.optString("content")?.take(80) ?: "New conversation"
        val body = JSONObject().put("id", currentConversationId).put("title", title).put("messages", snapshot)
        networkExecutor.execute {
            try {
                val conn = (URL(backendBaseUrl().removeSuffix("/") + "/api/v1/conversations").openConnection() as HttpURLConnection).apply {
                    requestMethod = "PUT"; connectTimeout = 10000; readTimeout = 20000; doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                conn.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
                conn.responseCode
                conn.disconnect()
            } catch (_: Exception) { }
        }
    }

    private fun showChatHistory() {
        startActivity(Intent(this, ChatActivity::class.java).putExtra("open_sessions", true))
    }

    private fun deleteConversation(id: String) {
        networkExecutor.execute {
            try {
                val conn = (URL(backendBaseUrl().removeSuffix("/") +
                    "/api/v1/conversations/" + Uri.encode(id)).openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    connectTimeout = 10000
                    readTimeout = 15000
                }
                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() }
                conn.disconnect()
                if (code !in 200..299) throw IllegalStateException("HTTP $code: $raw")
                runOnUiThread {
                    if (id == currentConversationId) {
                        chatHistory.clear()
                        messages.removeAllViews()
                        currentConversationId = "chat-" + System.currentTimeMillis()
                        val greeting = "نئی گفتگو شروع کریں۔ میں STAR DEVELOPER AI ہوں۔"
                        addMessage("assistant", greeting)
                        chatHistory.add(JSONObject().put("role", "assistant").put("content", greeting))
                        latestAssistantResponse = greeting
                    }
                    Toast.makeText(this, "Conversation deleted", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Delete failed: " + e.message, Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun compareAiResponses() {
        if (chatHistory.none { it.optString("role") == "user" }) {
            Toast.makeText(this, "پہلے چیٹ میں اپنا سوال بھیجیں۔", Toast.LENGTH_LONG).show()
            return
        }
        val request = JSONObject()
            .put("task_type", "coding")
            .put("max_tokens", 2048)
            .put("messages", JSONArray(chatHistory.map { JSONObject(it.toString()) }))
        Toast.makeText(this, "مختلف AI providers کے جوابات حاصل ہو رہے ہیں…", Toast.LENGTH_SHORT).show()
        apiPost("/api/v1/chat/compare", request) { result ->
            val results = result.optJSONArray("results") ?: JSONArray()
            if (results.length() == 0) {
                addMessage("assistant", "Compare API نے کوئی جواب واپس نہیں کیا۔")
                return@apiPost
            }
            val report = (0 until results.length()).joinToString("\n\n") { index ->
                val item = results.getJSONObject(index)
                val provider = item.optString("provider",
                    item.optString("requested_provider", "AI"))
                val answer = item.optString("response")
                if (answer.isNotBlank()) "【$provider】\n$answer"
                else "【$provider】\nناکامی: " + item.optString("error", "No response")
            }
            latestAssistantResponse = report
            addMessage("assistant", "AI PROVIDER COMPARISON\n\n$report")
        }
    }

    private fun loadConversation(id: String) {
        networkExecutor.execute {
            try {
                val conn = (URL(backendBaseUrl().removeSuffix("/") + "/api/v1/conversations/" + Uri.encode(id)).openConnection() as HttpURLConnection)
                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() }
                conn.disconnect()
                if (code !in 200..299) throw IllegalStateException("HTTP " + code)
                val loaded = JSONObject(raw).optJSONArray("messages") ?: JSONArray()
                runOnUiThread {
                    chatHistory.clear()
                    messages.removeAllViews()
                    for (i in 0 until loaded.length()) {
                        val msg = loaded.getJSONObject(i)
                        val role = msg.optString("role")
                        val content = msg.optString("content")
                        if (role == "user" || role == "assistant") {
                            chatHistory.add(JSONObject().put("role", role).put("content", content))
                            addMessage(role, content)
                        }
                    }
                    currentConversationId = id
                    Toast.makeText(this, "Conversation loaded", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Could not load chat: " + e.message, Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun chooseFileToAnalyze() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, filePickerRequest)
    }

    @Deprecated("Uses Android document picker")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == filePickerRequest && resultCode == Activity.RESULT_OK) {
            data?.data?.let { analyzeSelectedFile(it) }
        } else if (requestCode == imagePickerRequest && resultCode == Activity.RESULT_OK) {
            data?.data?.let { analyzeSelectedImage(it) }
        } else if (requestCode == voiceRequest && resultCode == Activity.RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                val existing = prompt.text.toString()
                val combined = if (existing.isBlank()) spoken else "$existing $spoken"
                prompt.setText(combined)
                prompt.setSelection(prompt.text.length)
            }
        }
    }

    private fun chooseImageToAnalyze() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        startActivityForResult(intent, imagePickerRequest)
    }
    private fun analyzeSelectedImage(uri: Uri) {        val question = prompt.text.toString().trim().ifBlank { "اس تصویر میں کیا نظر آ رہا ہے؟ تفصیل سے بتائیں۔" }
        networkExecutor.execute {
            try {
                val name = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else "image"
                } ?: "image"
                val mime = contentResolver.getType(uri) ?: "image/jpeg"
                val boundary = "----STARIMAGE" + System.currentTimeMillis()
                val conn = (URL(backendBaseUrl().removeSuffix("/") + "/api/v1/images/analyze").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 180000
                    doOutput = true
                    setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary)
                }
                conn.outputStream.use { output ->
                    fun write(value: String) { output.write(value.toByteArray(StandardCharsets.UTF_8)) }
                    write("--" + boundary + "\r\nContent-Disposition: form-data; name=\"question\"\r\n\r\n" + question + "\r\n")
                    write("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + name.replace("\"", "") + "\"\r\nContent-Type: " + mime + "\r\n\r\n")
                    contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > 5 * 1024 * 1024) throw IllegalArgumentException("تصویر 5 MB یا اس سے چھوٹی ہونی چاہیے۔")
                            output.write(buffer, 0, count)
                        }
                    } ?: throw IllegalStateException("تصویر نہیں کھل سکی۔")
                    write("\r\n--" + boundary + "--\r\n")
                }
                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() }
                conn.disconnect()
                if (code !in 200..299) throw IllegalStateException("HTTP " + code + ": " + raw)
                val result = JSONObject(raw)
                val answer = "تصویر کا تجزیہ (" + name + ") — " + result.optString("provider") + "\n\n" + result.optString("analysis")
                runOnUiThread {
                    latestAssistantResponse = answer
                    addMessage("assistant", answer)
                    prompt.text.clear()
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Image analysis failed: " + e.message, Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun speakLatestAnswer() {
        if (latestAssistantResponse.isBlank()) {
            Toast.makeText(this, "ابھی سنانے کے لیے کوئی AI جواب موجود نہیں۔", Toast.LENGTH_SHORT).show()
            return
        }
        if (!ttsReady || textToSpeech == null) {
            Toast.makeText(this, "Text-to-Speech ابھی تیار نہیں۔ فون کی Speech سروس چیک کریں۔", Toast.LENGTH_LONG).show()
            return
        }
        textToSpeech?.speak(latestAssistantResponse, TextToSpeech.QUEUE_FLUSH, null, "star-ai-answer")
    }

    private fun startVoiceInput() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "بول کر اپنا سوال بتائیں")
            }
            startActivityForResult(intent, voiceRequest)
        } catch (_: Exception) {
            Toast.makeText(this, "اس فون میں Voice Input دستیاب نہیں۔", Toast.LENGTH_LONG).show()
        }
    }

    private fun analyzeSelectedFile(uri: Uri) {
        networkExecutor.execute {
            try {
                val name = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else "upload.txt"
                } ?: "upload.txt"
                val boundary = "----STARAI" + System.currentTimeMillis()
                val conn = (URL(backendBaseUrl().removeSuffix("/") + "/api/v1/files/analyze").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; connectTimeout = 15000; readTimeout = 180000; doOutput = true
                    setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary)
                }
                conn.outputStream.use { output ->
                    fun write(value: String) { output.write(value.toByteArray(StandardCharsets.UTF_8)) }
                    write("--" + boundary + "\r\nContent-Disposition: form-data; name=\"question\"\r\n\r\nSummarize this file and identify important issues.\r\n")
                    write("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + name.replace("\"", "") + "\"\r\nContent-Type: application/octet-stream\r\n\r\n")
                    contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > 5 * 1024 * 1024) throw IllegalArgumentException("File must be 5 MB or smaller")
                            output.write(buffer, 0, count)
                        }
                    } ?: throw IllegalStateException("Cannot open selected file")
                    write("\r\n--" + boundary + "--\r\n")
                }
                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() }
                conn.disconnect()
                if (code !in 200..299) throw IllegalStateException("HTTP " + code + ": " + raw)
                val result = JSONObject(raw)
                runOnUiThread {
                    latestAssistantResponse = "File analysis: " + name + "\n\n" + result.optString("analysis")
                    addMessage("assistant", latestAssistantResponse)
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "File analysis failed: " + e.message, Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun toolButton(label: String, action: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 11f
        isAllCaps = false
        setTextColor(Color.rgb(220, 229, 248))
        background = rounded(panel, 12)
        setPadding(dp(8), 0, dp(8), 0)
        layoutParams = LinearLayout.LayoutParams(-2, dp(42)).apply { rightMargin = dp(7) }
        setOnClickListener { action() }
    }

    private fun inputDialog(title: String, hint: String, onSubmit: (String) -> Unit) {
        val field = EditText(this).apply {
            this.hint = hint
            setTextColor(Color.WHITE)
            setHintTextColor(muted)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            minLines = 3
            maxLines = 7
            background = rounded(panel, 12)
        }
        val wrap = LinearLayout(this).apply {
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(field, LinearLayout.LayoutParams(-1, -2))
        }
        AlertDialog.Builder(this).setTitle(title).setView(wrap)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Continue") { _, _ ->
                val value = field.text.toString().trim()
                if (value.isNotEmpty()) onSubmit(value)
            }.show()
    }

    private fun apiPost(path: String, body: JSONObject, onSuccess: (JSONObject) -> Unit) {
        networkExecutor.execute {
            try {
                val base = backendBaseUrl().removeSuffix("/")
                val conn = (URL("$base$path").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 180000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                conn.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
                val status = conn.responseCode
                val stream = if (status in 200..299) conn.inputStream else conn.errorStream
                val raw = stream.bufferedReader().use { it.readText() }
                conn.disconnect()
                if (status !in 200..299) throw IllegalStateException("HTTP $status: $raw")
                val result = JSONObject(raw)
                runOnUiThread { onSuccess(result) }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Request failed: ${e.message}", Toast.LENGTH_LONG).show()
                    addMessage("assistant", "Backend error: ${e.message}")
                }
            }
        }
    }

    private fun showProjectBuilder() {
        inputDialog("AI Project Builder", "مثلاً: Python میں expense tracker بنائیں") { description ->
            Toast.makeText(this, "Project generate ہو رہا ہے…", Toast.LENGTH_SHORT).show()
            apiPost("/api/v1/projects/generate", JSONObject()
                .put("description", description).put("language", "python")
                .put("project_id", "star-project")) { result ->
                val files = result.optJSONObject("files")
                if (files == null || files.length() == 0) {
                    addMessage("assistant", "AI نے project files واپس نہیں کیں۔")
                    return@apiPost
                }
                latestProjectFiles = files
                val names = files.keys().asSequence().toList().joinToString("\n")
                addMessage("assistant", "Project تیار ہے! ${files.length()} فائلیں:\n$names\n\nپروجیکٹ کو محفوظ کیا جا رہا ہے…")
                persistGeneratedProject(description, files) { savedDir ->
                    addMessage("assistant", "پروجیکٹ Project Files میں محفوظ ہوگیا:\n${savedDir.name}/\n\nاب Project Files کھول کر فائلیں دیکھیں یا ترمیم کریں۔ ZIP کے لیے Export ZIP استعمال کریں۔")
                    Toast.makeText(this, "Project saved in STARProjects/${savedDir.name}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun persistGeneratedProject(description: String, files: JSONObject, onSaved: (File) -> Unit) {
        projectExecutor.execute {
            var projectDir: File? = null
            try {
                if (files.length() > 500) throw IllegalArgumentException("Project میں 500 سے زیادہ فائلیں ہیں۔")
                val root = File(filesDir, "STARProjects").apply { if (!exists() && !mkdirs()) error("Project storage نہیں بن سکی۔") }
                val slug = description.lowercase()
                    .replace(Regex("[^a-z0-9\\u0600-\\u06FF]+"), "-")
                    .trim('-').take(36).ifBlank { "generated-project" }
                var candidate = File(root, slug)
                var suffix = 2
                while (candidate.exists()) {
                    candidate = File(root, "$slug-$suffix")
                    suffix++
                }
                if (!candidate.mkdir()) throw IllegalStateException("نیا project folder نہیں بن سکا۔")
                projectDir = candidate
                var totalBytes = 0L
                val rootCanonical = candidate.canonicalFile
                val iterator = files.keys()
                while (iterator.hasNext()) {
                    val relative = iterator.next()
                    if (relative.isBlank() || relative.startsWith("/") || relative.contains("\\") ||
                        relative.split("/").any { it.isBlank() || it == "." || it == ".." }) {
                        throw IllegalArgumentException("غلط project file path: $relative")
                    }
                    val value = files.opt(relative)
                    if (value !is String) throw IllegalArgumentException("فائل کا مواد text نہیں ہے: $relative")
                    val bytes = value.toByteArray(StandardCharsets.UTF_8)
                    totalBytes += bytes.size
                    if (bytes.size > 2 * 1024 * 1024 || totalBytes > 10L * 1024 * 1024) {
                        throw IllegalArgumentException("Project کا سائز مقررہ حد سے زیادہ ہے۔")
                    }
                    val target = File(candidate, relative)
                    if (!ProjectPathGuard.isSafeChild(rootCanonical, target)) {
                        throw SecurityException("غیر محفوظ file path مسترد کردیا گیا۔")
                    }
                    target.parentFile?.let { if (!it.exists() && !it.mkdirs()) error("فولڈر نہیں بن سکا: $relative") }
                    val temporary = File(target.parentFile, target.name + ".star-tmp")
                    temporary.writeBytes(bytes)
                    if (!temporary.renameTo(target)) {
                        temporary.delete()
                        throw IllegalStateException("فائل محفوظ نہیں ہو سکی: $relative")
                    }
                }
                runOnUiThread { onSaved(candidate) }
            } catch (e: Exception) {
                projectDir?.deleteRecursively()
                runOnUiThread {
                    addMessage("assistant", "Project فائلوں میں محفوظ نہیں ہو سکا: ${e.message}\nآپ کا generated project ابھی اسی گفتگو میں موجود ہے؛ Export ZIP استعمال کر سکتے ہیں۔")
                    Toast.makeText(this, "Project save failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun showBugFixer() {
        inputDialog("AI Bug Fixer", "اپنا کوڈ اور error message یہاں لکھیں…") { input ->
            val split = input.split("\nERROR:\n", limit = 2)
            val code = split[0]
            val error = if (split.size > 1) split[1] else "Please review and fix any bugs in this code."
            apiPost("/api/v1/code/fix", JSONObject()
                .put("language", "python").put("code", code).put("error", error)) { result ->
                latestAssistantResponse = "Corrected code:\n" + result.optString("corrected_code")
                addMessage("assistant", latestAssistantResponse)
            }
        }
    }

    private fun showAgents() {
        inputDialog("Multi-Agent Workspace", "ایجنٹس کو کون سا کام کرنا ہے؟") { task ->
            apiPost("/api/v1/agents/run", JSONObject().put("task", task)) { result ->
                val agents = result.optJSONArray("agents") ?: JSONArray()
                val report = (0 until agents.length()).joinToString("\n\n") { i ->
                    val item = agents.getJSONObject(i)
                    "【${item.optString("role")}】\n${item.optString("result")}"
                }
                latestAssistantResponse = report
                addMessage("assistant", report)            }
        }    }

    private fun showMemory() {
        networkExecutor.execute {
            try {
                val base = backendBaseUrl().removeSuffix("/")
                val connection = (URL("$base/api/v1/memory/star-project").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15000
                    readTimeout = 30000
                }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val raw = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
                connection.disconnect()
                if (status !in 200..299) throw IllegalStateException("HTTP $status: $raw")
                val memories = JSONObject(raw).optJSONArray("memories") ?: JSONArray()
                runOnUiThread {
                    val labels = (0 until memories.length()).map { index ->
                        val item = memories.getJSONObject(index)
                        val note = item.optString("note")
                        val date = item.optString("created_at").replace("T", " ").removeSuffix("Z")
                        "${index + 1}. $note\n$date"
                    }.toTypedArray()
                    val builder = AlertDialog.Builder(this).setTitle("Project Memory · ${memories.length()} notes")
                        .setItems(labels) { _, which ->
                            val item = memories.optJSONObject(which) ?: return@setItems
                            val memoryId = item.optLong("id", -1L)
                            if (memoryId <= 0L) return@setItems
                            AlertDialog.Builder(this).setTitle("Delete memory note?")
                                .setMessage(item.optString("note"))
                                .setNegativeButton("Cancel", null)
                                .setPositiveButton("Delete") { _, _ -> deleteProjectMemory(memoryId) }
                                .show()
                        }
                        .setNegativeButton("Close", null)
                        .setPositiveButton("Add note") { _, _ ->
                            inputDialog("Add Project Memory", "اس project کے لیے یاد رکھنے والی بات لکھیں…") { note ->
                                apiPost("/api/v1/memory", JSONObject().put("project_id", "star-project").put("note", note)) {
                                    Toast.makeText(this, "Memory note saved", Toast.LENGTH_SHORT).show()
                                    showMemory()
                                }
                            }
                        }
                    if (memories.length() == 0) builder.setMessage("ابھی کوئی محفوظ memory note موجود نہیں۔ Add note سے پہلی یادداشت محفوظ کریں۔")
                    builder.show()
                }
            } catch (error: Exception) {
                runOnUiThread { Toast.makeText(this, "Memory load failed: ${error.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun deleteProjectMemory(memoryId: Long) {
        networkExecutor.execute {
            try {
                val base = backendBaseUrl().removeSuffix("/")
                val connection = (URL("$base/api/v1/memory/$memoryId").openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    connectTimeout = 15000
                    readTimeout = 30000
                }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val raw = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
                connection.disconnect()
                if (status !in 200..299) throw IllegalStateException("HTTP $status: $raw")
                runOnUiThread {
                    Toast.makeText(this, "Memory note deleted", Toast.LENGTH_SHORT).show()
                    showMemory()
                }
            } catch (error: Exception) {
                runOnUiThread { Toast.makeText(this, "Memory delete failed: ${error.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }
    private fun exportProject() {
        val files = latestProjectFiles
        if (files == null || files.length() == 0) {
            Toast.makeText(this, "پہلے Project Builder سے project بنائیں۔", Toast.LENGTH_LONG).show()
            return
        }
        downloadProjectZip(files)
    }

    private fun downloadProjectZip(files: JSONObject) {
        networkExecutor.execute {
            try {
                val base = backendBaseUrl().removeSuffix("/")
                val conn = (URL("$base/api/v1/projects/export").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 120000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                conn.outputStream.use {
                    it.write(JSONObject().put("project_name", "star-project").put("files", files)
                        .toString().toByteArray(StandardCharsets.UTF_8))
                }
                if (conn.responseCode !in 200..299) throw IllegalStateException("ZIP export HTTP ${conn.responseCode}")
                val bytes = conn.inputStream.use { it.readBytes() }
                conn.disconnect()
                val savedLocation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, "star-project.zip")
                        put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    }
                    val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: throw IllegalStateException("Could not create download file")
                    contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: throw IllegalStateException("Could not save ZIP")
                    "Downloads/star-project.zip"
                } else {
                    val downloadDir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                        ?: File(filesDir, "Downloads")
                    if (!downloadDir.exists() && !downloadDir.mkdirs()) {
                        throw IllegalStateException("Could not create app download folder")
                    }
                    File(downloadDir, "star-project.zip").writeBytes(bytes)
                    "Android/data/com.stardeveloperai.app/files/Download/star-project.zip"
                }
                runOnUiThread {
                    Toast.makeText(this, "ZIP محفوظ: $savedLocation", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Export failed: ${e.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun addMessage(role: String, text: String): TextView {
        val isUser = role == "user"
        val bubble = TextView(this).apply {
            this.text = text
            textSize = 14f
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setLineSpacing(dp(2).toFloat(), 1.04f)
            setTextColor(if (isUser) Color.WHITE else Color.rgb(222, 230, 245))
            setTextIsSelectable(true)
            if (text.toString().trimStart().startsWith("```") || text.contains("\n```")) setTypeface(Typeface.MONOSPACE)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            background = rounded(if (isUser) Color.rgb(48, 83, 164) else panel, 16)
        }
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (isUser) Gravity.END else Gravity.START
            setPadding(0, dp(5), 0, dp(5))
        }
        val tag = TextView(this).apply {
            this.text = if (isUser) "YOU" else "STAR AI"
            textSize = 9f
            letterSpacing = 1f
            textDirection = View.TEXT_DIRECTION_LTR
            setTextColor(muted)
            setPadding(dp(4), 0, dp(4), dp(4))
        }
        line.addView(tag)
        line.addView(bubble, LinearLayout.LayoutParams(-2, -2).apply { width = (resources.displayMetrics.widthPixels * 0.82f).toInt() })
        messages.addView(line)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        return bubble
    }

    // Repair UTF-8 text that was accidentally decoded as ISO-8859-1/Windows-1252 upstream.
    private fun repairMojibake(value: String): String {
        if (!(value.contains("Ø") || value.contains("Û") || value.contains("Ù") || value.contains("Ã"))) return value
        return try {
            val repaired = String(value.toByteArray(Charsets.ISO_8859_1), StandardCharsets.UTF_8)
            val originalMarkers = listOf("Ø", "Û", "Ù", "Ã").count { value.contains(it) }
            val repairedMarkers = listOf("Ø", "Û", "Ù", "Ã").count { repaired.contains(it) }
            if (repairedMarkers < originalMarkers && !repaired.contains("\uFFFD")) repaired else value
        } catch (_: Exception) {
            value
        }
    }

    private fun expandChatForConversation() {
        // The dashboard cards otherwise consume nearly all vertical space on phones.
        // Once a message is sent, give the conversation viewport the available height.
        val root = scroll.parent as? LinearLayout ?: return
        for (index in 1..3) {
            root.getChildAt(index)?.visibility = View.GONE
        }
        scroll.post {
            scroll.requestLayout()
            scroll.fullScroll(View.FOCUS_DOWN)
        }
    }

    private fun sendMessage() {
        val text = prompt.text.toString().trim()
        if (text.isEmpty()) return
        expandChatForConversation()
        addMessage("user", text)
        prompt.text.clear()
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(prompt.windowToken, 0)
        chatHistory.add(JSONObject().put("role", "user").put("content", text))
        saveCurrentConversation()
        val responseBubble = addMessage("assistant", "STAR AI جواب تیار کر رہا ہے...")
        val requestMessages = mutableListOf<JSONObject>()
        val containsUrdu = text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }
        if (containsUrdu) {
            requestMessages.add(JSONObject()
                .put("role", "system")
                .put("content", "آپ STAR DEVELOPER AI ہیں۔ صارف نے اردو میں بات کی ہے، اس لیے جواب صاف، فطری اور مکمل اردو میں دیں۔ جملے کے الفاظ یا ضروری وضاحتیں نہ چھوڑیں۔ تکنیکی اصطلاحات اور کوڈ ضرورت کے مطابق انگریزی میں رکھیں۔ جواب دینے سے پہلے اپنی اردو عبارت کی روانی اور مکمل ہونے کی جانچ کریں۔"))
        }
        chatHistory.takeLast(if (containsUrdu) 99 else 100).forEach { requestMessages.add(JSONObject(it.toString())) }
        networkExecutor.execute {
            val answer = StringBuilder()
            var provider = "AI"
            try {
                val baseUrl = backendBaseUrl().removeSuffix("/")
                val connection = (URL("$baseUrl/api/v1/chat/stream").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 180000
                    doOutput = true
                    setRequestProperty("Accept", "text/event-stream")
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                val request = JSONObject().put("task_type", "coding").put("max_tokens", 2048)
                    .put("messages", JSONArray(requestMessages))
                connection.outputStream.use { it.write(request.toString().toByteArray(StandardCharsets.UTF_8)) }
                val status = connection.responseCode
                if (status !in 200..299) {
                    val errorBody = connection.errorStream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
                    throw IllegalStateException("Backend HTTP $status: $errorBody")
                }
                connection.inputStream.bufferedReader(StandardCharsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        if (line.startsWith("data:")) {
                            val event = JSONObject(line.removePrefix("data:").trim())
                            if (event.has("provider")) provider = event.optString("provider", "AI")
                            if (event.has("error")) throw IllegalStateException(event.optString("error"))
                            val delta = event.optString("delta", "")
                            if (delta.isNotEmpty()) {
                                answer.append(delta)
                                val visible = repairMojibake(answer.toString())
                                runOnUiThread {
                                    responseBubble.text = visible
                                    scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                                }
                            }
                        }
                    }
                }
                connection.disconnect()
                if (answer.isEmpty()) throw IllegalStateException("AI provider نے خالی جواب دیا۔")
                val finalAnswer = repairMojibake(answer.toString())
                chatHistory.add(JSONObject().put("role", "assistant").put("content", finalAnswer))
                runOnUiThread {
                    latestAssistantResponse = finalAnswer
                    responseBubble.text = finalAnswer
                    saveCurrentConversation()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    responseBubble.text = "Streaming error: " + error.message + "\\nBackend URL، Provider اور سرور کی حالت چیک کریں۔"
                }
            }
        }
    }

    override fun onDestroy() {
        networkExecutor.shutdown()
        projectExecutor.shutdown()
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        super.onDestroy()
    }
    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun margin(top: Int = 0, bottom: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top); bottomMargin = dp(bottom) }
}