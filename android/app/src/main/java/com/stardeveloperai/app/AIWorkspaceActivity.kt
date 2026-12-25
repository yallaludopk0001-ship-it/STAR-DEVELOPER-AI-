package com.stardeveloperai.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class AIWorkspaceActivity : Activity() {
    private val bg = Color.rgb(9, 14, 28)
    private val panel = Color.rgb(19, 28, 48)
    private val accent = Color.rgb(83, 129, 255)
    private val muted = Color.rgb(153, 166, 190)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(18), dp(16), dp(18), dp(18))
        }
        val top = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            orientation = LinearLayout.HORIZONTAL
        }
        val heading = TextView(this).apply {
            text = "✦  AI WORKSPACE"
            textSize = 20f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
        }
        top.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        val home = Button(this).apply {
            text = "HOME"
            textSize = 10f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(42, 59, 91), 10)
            setOnClickListener { finish() }
        }
        top.addView(home)
        root.addView(top)

        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(16), 0, dp(12))
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(35, 66, 132), Color.rgb(22, 34, 65))).apply {
                cornerRadius = dp(18).toFloat()
            }
        }
        hero.addView(TextView(this).apply {
            text = "Everything you need to build."
            textSize = 21f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        hero.addView(TextView(this).apply {
            text = "اپنے پروجیکٹس، کوڈ، AI tools اور فائلز ایک جگہ سے کھولیں۔"
            textSize = 13f
            setTextColor(Color.rgb(218, 228, 248))
            setPadding(0, dp(8), 0, 0)
        })
        content.addView(hero)

        section(content, "BUILD & CREATE")
        addTool(content, "▣  Project Builder", "AI سے نیا مکمل project بنائیں", "builder")
        addTool(content, "✦  Generate Code", "نیا code یا feature تیار کروائیں", "chat")
        addTool(content, "⚒  Bug Fixer", "Errors تلاش کرکے code درست کروائیں", "bugfix")

        section(content, "DEVELOPMENT TOOLS")
        addTool(content, "⌨  AI Code Editor", "Code لکھیں، edit کریں اور AI سے fix کروائیں", "editor")
        addTool(content, "▣  Project File Manager", "اپنی project files اور folders سنبھالیں", "files")
        addTool(content, ">_  Project Terminal", "محفوظ project commands استعمال کریں", "terminal")

        section(content, "AI POWER TOOLS")
        addTool(content, "◈  Multi-Agent Team", "Planner، Engineer اور Reviewer چلائیں", "agents")
        addTool(content, "✧  Project Memory", "اپنے project کے اہم notes محفوظ کریں", "memory")
        addTool(content, "▤  File Analyzer", "Documents اور code files کا تجزیہ", "file")
        addTool(content, "▧  Image Analyzer", "تصاویر سے AI کی مدد سے معلومات لیں", "image")

        section(content, "MANAGE")
        addTool(content, "◷  Chat History", "پچھلی محفوظ گفتگو دوبارہ کھولیں", "history")
        addTool(content, "⇩  Export Project ZIP", "اپنے generated project کو ZIP بنائیں", "export")
        addTool(content, "☰  Open AI Chat", "STAR AI کے ساتھ نئی گفتگو شروع کریں", "chat")

        content.addView(TextView(this).apply {
            text = "STAR DEVELOPER AI  •  BUILD YOUR IDEAS"
            textSize = 10f
            gravity = Gravity.CENTER
            letterSpacing = 1f
            setTextColor(muted)
            setPadding(0, dp(22), 0, dp(8))
        })
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun section(parent: LinearLayout, title: String) {
        parent.addView(TextView(this).apply {
            text = title
            textSize = 10f
            letterSpacing = 1.4f
            setTypeface(null, Typeface.BOLD)
            setTextColor(muted)
            setPadding(dp(2), dp(20), 0, dp(8))
        })
    }

    private fun addTool(parent: LinearLayout, title: String, subtitle: String, action: String) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(13), dp(15), dp(13))
            background = rounded(panel, 14)
            isClickable = true
            isFocusable = true
            setOnClickListener { openTool(action) }
        }
        card.addView(TextView(this).apply {
            text = title
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        card.addView(TextView(this).apply {
            text = subtitle
            textSize = 12f
            setTextColor(muted)
            setPadding(0, dp(4), 0, 0)
        })
        parent.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
    }

    private fun openTool(action: String) {
        when (action) {
            "editor" -> startActivity(Intent(this, CodeEditorActivity::class.java))
            "files" -> startActivity(Intent(this, ProjectFilesActivity::class.java))
            "terminal" -> startActivity(Intent(this, ProjectTerminalActivity::class.java))
            else -> startActivity(Intent(this, MainActivity::class.java).putExtra("workspace_action", action))
        }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
