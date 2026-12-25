package com.stardeveloperai.app

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.widget.Button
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
    private val bg = Color.rgb(9, 14, 28)
    private val panel = Color.rgb(19, 28, 48)
    private val accent = Color.rgb(83, 129, 255)
    private val muted = Color.rgb(153, 166, 190)
    private lateinit var messages: LinearLayout
    private lateinit var prompt: EditText
    private lateinit var scroll: ScrollView
    private val networkExecutor = Executors.newSingleThreadExecutor()
    private val chatHistory = mutableListOf<JSONObject>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.decorView.systemUiVisibility = 0

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(18), dp(14), dp(18), dp(12))
        }
        root.addView(header())
        root.addView(sectionLabel("YOUR AI DEVELOPMENT WORKSPACE"), margin(top = 22, bottom = 10))
        root.addView(welcomeCard(), margin(bottom = 16))

        val chatTitle = TextView(this).apply {
            text = "AI Assistant"
            textSize = 19f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
        }
        root.addView(chatTitle, margin(bottom = 10))

        scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
        }
        messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        scroll.addView(messages)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val greeting = "السلام علیکم! میں STAR DEVELOPER AI ہوں۔ آپ کس قسم کا سافٹ ویئر یا کوڈ بنانا چاہتے ہیں؟"
        addMessage("assistant", greeting)
        chatHistory.add(JSONObject().put("role", "assistant").put("content", greeting))

        root.addView(sectionLabel("QUICK ACTIONS"), margin(top = 8, bottom = 8))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(actionButton("✦  Generate code", "میرے لیے ایک نیا کوڈ پروجیکٹ بنائیں"), LinearLayout.LayoutParams(0, dp(42), 1f))
        actions.addView(actionButton("⌘  Fix a bug", "مجھے کوڈ کی غلطی تلاش کرکے درست کرنے میں مدد دیں"), LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(8) })
        root.addView(actions)

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(7), dp(7), dp(7))
            background = rounded(panel, 18)
        }
        prompt = EditText(this).apply {
            hint = "اپنا سوال یا کوڈ لکھیں..."
            setHintTextColor(muted)
            setTextColor(Color.WHITE)
            textSize = 15f
            background = null
            setSingleLine(false)
            maxLines = 3
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        composer.addView(prompt, LinearLayout.LayoutParams(0, -2, 1f))
        val send = Button(this).apply {
            text = "➤"
            textSize = 18f
            setTextColor(Color.WHITE)
            background = rounded(accent, 14)
            setPadding(0, 0, 0, 0)
            minWidth = dp(48)
            minHeight = dp(46)
            setOnClickListener { sendMessage() }
        }
        composer.addView(send, LinearLayout.LayoutParams(dp(48), dp(46)))
        root.addView(composer, margin(top = 12))

        val footer = TextView(this).apply {
            text = "STAR DEVELOPER AI  •  BUILD YOUR IDEAS"
            textSize = 10f
            letterSpacing = 1.1f
            gravity = Gravity.CENTER
            setTextColor(muted)
            setPadding(0, dp(12), 0, dp(2))
        }
        root.addView(footer)
        setContentView(root)
    }

    private fun header(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mark = TextView(this).apply {
            text = "✦"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(accent, 15)
        }
        row.addView(mark, LinearLayout.LayoutParams(dp(48), dp(48)))
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        titles.addView(TextView(this).apply {
            text = "STAR DEVELOPER AI"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        titles.addView(TextView(this).apply {
            text = "AI Coding Workspace"
            textSize = 12f
            setTextColor(muted)
        })
        row.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        val status = TextView(this).apply {
            text = "●  READY"
            textSize = 11f
            setTextColor(Color.rgb(89, 220, 156))
            background = rounded(Color.rgb(20, 55, 53), 30)
            setPadding(dp(10), dp(7), dp(10), dp(7))
        }
        row.addView(status)
        return row
    }

    private fun welcomeCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(31, 54, 103), Color.rgb(24, 35, 66))).apply { cornerRadius = dp(20).toFloat() }
        }
        card.addView(TextView(this).apply {
            text = "Your ideas. Built with AI."
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        card.addView(TextView(this).apply {
            text = "Code لکھیں، bugs حل کریں اور اپنے اگلے پروجیکٹ کی منصوبہ بندی کریں۔"
            textSize = 13f
            setTextColor(Color.rgb(211, 222, 245))
            setPadding(0, dp(8), 0, 0)
        })
        return card
    }

    private fun sectionLabel(value: String): TextView = TextView(this).apply {
        text = value
        textSize = 10f
        letterSpacing = 1.4f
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

    private fun addMessage(role: String, text: String) {
        val isUser = role == "user"
        val bubble = TextView(this).apply {
            this.text = text
            textSize = 14f
            setTextColor(if (isUser) Color.WHITE else Color.rgb(222, 230, 245))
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
            setTextColor(muted)
            setPadding(dp(4), 0, dp(4), dp(4))
        }
        line.addView(tag)
        line.addView(bubble, LinearLayout.LayoutParams(-2, -2).apply { width = (resources.displayMetrics.widthPixels * 0.82f).toInt() })
        messages.addView(line)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun sendMessage() {
        val text = prompt.text.toString().trim()
        if (text.isEmpty()) return
        addMessage("user", text)
        prompt.text.clear()
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(prompt.windowToken, 0)
        chatHistory.add(JSONObject().put("role", "user").put("content", text))
        addMessage("assistant", "STAR AI جواب تیار کر رہا ہے...")
        networkExecutor.execute {
            try {
                val baseUrl = BuildConfig.BACKEND_BASE_URL.trimEnd("/")
                val connection = (URL("$baseUrl/api/v1/chat").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 120000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                val request = JSONObject().put("task_type", "coding").put("max_tokens", 2048)
                    .put("messages", JSONArray(chatHistory.map { JSONObject(it.toString()) }))
                connection.outputStream.use { it.write(request.toString().toByteArray(StandardCharsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream.bufferedReader().use { it.readText() }
                connection.disconnect()
                if (status !in 200..299) throw IllegalStateException("Backend HTTP $status: $body")
                val result = JSONObject(body)
                val answer = result.optString("response", "AI provider نے خالی جواب دیا۔")
                val provider = result.optString("provider", "AI")
                chatHistory.add(JSONObject().put("role", "assistant").put("content", answer))
                runOnUiThread { addMessage("assistant", "[$provider] $answer") }
            } catch (error: Exception) {
                chatHistory.removeAt(chatHistory.lastIndex)
                runOnUiThread { addMessage("assistant", "Backend سے رابطہ نہیں ہو سکا: " + error.message + "\nBackend URL اور سرور کی حالت چیک کریں۔") }
            }
        }
    }

    override fun onDestroy() {
        networkExecutor.shutdown()
        super.onDestroy()
    }
    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun margin(top: Int = 0, bottom: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top); bottomMargin = dp(bottom) }
}
