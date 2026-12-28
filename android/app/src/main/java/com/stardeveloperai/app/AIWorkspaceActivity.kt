package com.stardeveloperai.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class AIWorkspaceActivity : Activity() {
    private val bg = Color.rgb(7, 9, 22)
    private val panel = Color.rgb(19, 24, 45)
    private val muted = Color.rgb(157, 169, 198)
    private val accent = Color.rgb(139, 92, 246)
    private lateinit var toolGrid: LinearLayout
    private lateinit var search: EditText
    private lateinit var resultCount: TextView

    private data class Tool(val icon: String, val title: String, val subtitle: String, val group: String, val action: String, val tint: Int)

    private val tools = listOf(
        Tool("✦", "Project Builder", "Create a project from your requirements.", "CREATE", "builder", Color.rgb(91, 61, 190)),
        Tool("⌘", "Generate Code", "Generate code with the AI assistant.", "CREATE", "chat", Color.rgb(38, 112, 145)),
        Tool("⚒", "Bug Fixer", "Analyze errors and suggest code fixes.", "CREATE", "bugfix", Color.rgb(35, 130, 104)),
        Tool("⌨", "AI Code Editor", "Open and edit project source files.", "DEVELOP", "editor", Color.rgb(76, 83, 176)),
        Tool("▣", "File Manager", "Browse and manage workspace files.", "DEVELOP", "files", Color.rgb(39, 119, 133)),
        Tool(">_", "Project Terminal", "Run supported project operations.", "DEVELOP", "terminal", Color.rgb(35, 125, 88)),
        Tool("◈", "AI Agents", "Launch supported AI workflows.", "AI TOOLS", "agents", Color.rgb(143, 83, 174)),
        Tool("✧", "Project Memory", "Review saved project context.", "AI TOOLS", "memory", Color.rgb(157, 105, 48)),
        Tool("▤", "File Analyzer", "Inspect and summarize project files.", "AI TOOLS", "file", Color.rgb(42, 105, 160)),
        Tool("▧", "Image Analyzer", "Analyze an image with AI.", "AI TOOLS", "image", Color.rgb(145, 73, 111)),
        Tool("◷", "Chat History", "Open saved conversations.", "MANAGE", "history", Color.rgb(77, 100, 150)),
        Tool("⇩", "Export Project", "Package project files as ZIP.", "MANAGE", "export", Color.rgb(52, 126, 105)),
        Tool("⚙", "Development Environment", "Device status, workspace and GitHub projects.", "DEVELOP", "dev_environment", Color.rgb(57, 91, 139))
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.decorView.systemUiVisibility = 0

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(TextView(this).apply {
            text = "✦"
            textSize = 27f
            setTextColor(Color.rgb(177, 137, 255))
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(dp(42), dp(44)))
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(label("STAR DEVELOPER AI", 14f, Color.WHITE, true))
        brand.addView(label("DEVELOPMENT STUDIO", 9f, muted, false))
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(pill("WORKSPACE", Color.rgb(48, 37, 83), Color.rgb(202, 177, 255)))
        root.addView(top, LinearLayout.LayoutParams(-1, dp(48)))

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            clipToPadding = false
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(18))
        }

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(17))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(57, 34, 119), Color.rgb(24, 39, 83), Color.rgb(15, 24, 48))).apply {
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), Color.rgb(91, 72, 155))
            }
        }
        hero.addView(label("YOUR IDEAS, YOUR WORKSPACE.", 9f, Color.rgb(203, 180, 255), true))
        hero.addView(TextView(this).apply {
            text = "Build something\namazing."
            textSize = 27f
            setLineSpacing(dp(1).toFloat(), 1f)
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setPadding(0, dp(7), 0, dp(5))
        })
        hero.addView(label("Please try again.", 12f, Color.rgb(218, 225, 245), false))
        val stats = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(15), 0, 0)
        }
        stats.addView(stat("${tools.size}", "TOOLS"), LinearLayout.LayoutParams(0, -2, 1f))
        stats.addView(stat("04", "WORKFLOWS"), LinearLayout.LayoutParams(0, -2, 1f))
        stats.addView(stat("01", "STUDIO"), LinearLayout.LayoutParams(0, -2, 1f))
        hero.addView(stats)
        content.addView(hero, params(bottom = 17))

        val searchCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(Color.rgb(17, 23, 42), 14, Color.rgb(42, 52, 80))
            setPadding(dp(13), 0, dp(12), 0)
        }
        searchCard.addView(label("⌕", 22f, muted, false))
        search = EditText(this).apply {
            hint = "Search development tools..."
            setHintTextColor(muted)
            setTextColor(Color.WHITE)
            textSize = 13f
            isSingleLine = true
            background = null
            setPadding(dp(9), dp(13), dp(5), dp(13))
        }
        searchCard.addView(search, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(searchCard, params(bottom = 17))

        val sectionHeader = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        sectionHeader.addView(label("EXPLORE TOOLS", 11f, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
        resultCount = label("${tools.size} AVAILABLE", 9f, muted, true)
        sectionHeader.addView(resultCount)
        content.addView(sectionHeader, params(bottom = 10))
        toolGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(toolGrid)
        content.addView(TextView(this).apply {
            text = "STAR DEVELOPER AI   •   BUILD  /  CODE  /  INNOVATE"
            textSize = 9f
            gravity = Gravity.CENTER
            letterSpacing = 0.7f
            setTextColor(muted)
            setPadding(0, dp(22), 0, dp(8))
        })
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(Color.rgb(15, 20, 38), 15)
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        bottom.addView(label("✦  STUDIO", 10f, Color.rgb(195, 171, 255), true), LinearLayout.LayoutParams(0, -2, 1f))
        bottom.addView(TextView(this).apply {
            text = "←  BACK TO CHAT"
            textSize = 10f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = rounded(Color.rgb(48, 57, 88), 10)
            setOnClickListener { finish() }
        })
        root.addView(bottom, params(top = 8))
        setContentView(root)

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { renderTools(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: Editable?) {}
        })
        renderTools("")
    }

    private fun renderTools(query: String) {
        toolGrid.removeAllViews()
        val term = query.trim()
        val filtered = tools.filter { (it.title + " " + it.subtitle + " " + it.group).contains(term, true) }
        resultCount.text = if (term.isEmpty()) "${tools.size} AVAILABLE" else "${filtered.size} MATCHING"
        if (filtered.isEmpty()) {
            toolGrid.addView(TextView(this).apply {
                text = "No matching item found."
                textSize = 13f
                setTextColor(muted)
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(28), dp(12), dp(28))
                background = rounded(panel, 14, Color.TRANSPARENT)
            })
            return
        }
        filtered.groupBy { it.group }.forEach { (group, entries) ->
            toolGrid.addView(label(group, 9f, muted, true), params(top = 7, bottom = 8))
            entries.chunked(2).forEach { pair ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                pair.forEachIndexed { index, tool ->
                    row.addView(toolCard(tool), LinearLayout.LayoutParams(0, dp(116), 1f).apply {
                        if (index == 0) rightMargin = dp(8)
                    })
                }
                if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, dp(116), 1f).apply { leftMargin = dp(8) })
                toolGrid.addView(row, params(bottom = 8))
            }
        }
    }

    private fun toolCard(tool: Tool): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(13), dp(11), dp(10), dp(10))
            background = rounded(panel, 16, Color.rgb(39, 48, 74))
            isClickable = true
            isFocusable = true
            contentDescription = "${tool.title}. ${tool.subtitle}"
            setOnClickListener { openTool(tool.action) }
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(TextView(this).apply {
            text = tool.icon
            textSize = 19f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(tool.tint, 11)
        }, LinearLayout.LayoutParams(dp(38), dp(38)))
        top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        top.addView(label("↗", 14f, muted, false))
        card.addView(top)
        card.addView(label(tool.title, 12f, Color.WHITE, true).apply { setPadding(0, dp(9), 0, dp(3)) })
        card.addView(TextView(this).apply {
            text = tool.subtitle
            textSize = 10f
            setTextColor(muted)
            maxLines = 2
        })
        return card
    }

    private fun stat(value: String, caption: String): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(label(value, 18f, Color.WHITE, true))
        box.addView(label(caption, 8f, Color.rgb(194, 199, 226), true))
        return box
    }

    private fun pill(text: String, fill: Int, color: Int) = TextView(this).apply {
        this.text = text
        textSize = 8f
        letterSpacing = 0.6f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(color)
        gravity = Gravity.CENTER
        setPadding(dp(10), dp(7), dp(10), dp(7))
        background = rounded(fill, 30)
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun openTool(action: String) {
        when (action) {
            "editor" -> startActivity(Intent(this, CodeEditorActivity::class.java))
            "files" -> startActivity(Intent(this, ProjectFilesActivity::class.java))
            "terminal" -> startActivity(Intent(this, ProjectTerminalActivity::class.java))
            "dev_environment" -> startActivity(Intent(this, DevEnvironmentActivity::class.java))
            else -> startActivity(Intent(this, MainActivity::class.java).putExtra("workspace_action", action))
        }
    }

    private fun rounded(color: Int, radius: Int, stroke: Int = Color.TRANSPARENT) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != Color.TRANSPARENT) setStroke(dp(1), stroke)
    }

    private fun params(top: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(top)
            bottomMargin = dp(bottom)
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
