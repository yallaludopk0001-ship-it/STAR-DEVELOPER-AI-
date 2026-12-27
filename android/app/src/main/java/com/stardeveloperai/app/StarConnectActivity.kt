package com.stardeveloperai.app

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * STAR CONNECT status screen for the legacy STAR DEVELOPER AI package.
 *
 * This screen reports the backend contract accurately. It does not claim that
 * an MCP/Termux gateway is connected until a real authenticated handshake exists.
 */
class StarConnectActivity : Activity() {
    private val bg = Color.rgb(7, 9, 22)
    private val panel = Color.rgb(20, 23, 47)
    private val accent = Color.rgb(126, 55, 255)
    private val muted = Color.rgb(164, 172, 204)
    private val io = Executors.newSingleThreadExecutor()
    private val prefs by lazy {
        getSharedPreferences("star_backend_settings", Context.MODE_PRIVATE)
    }
    private lateinit var backendUrl: EditText
    private lateinit var statusView: TextView
    private lateinit var securityView: TextView
    private lateinit var refreshButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setBackgroundColor(bg)
        }
        root.addView(TextView(this).apply {
            text = "✦  STAR CONNECT"
            textSize = 23f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        root.addView(TextView(this).apply {
            text = "STAR DEVELOPER AI کے اندر محفوظ کنکشن کی حالت"
            textSize = 12f
            setTextColor(muted)
            setPadding(0, dp(6), 0, dp(14))
        })

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(content)

        content.addView(sectionTitle("BACKEND SERVER"))
        backendUrl = EditText(this).apply {
            setText(prefs.getString("base_url", BuildConfig.BACKEND_BASE_URL) ?: BuildConfig.BACKEND_BASE_URL)
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(muted)
            hint = "https://your-backend.example"
            textSize = 14f
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(panel, 12)
        }
        content.addView(backendUrl, LinearLayout.LayoutParams(-1, dp(50)).apply {
            bottomMargin = dp(8)
        })

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val saveButton = actionButton("SAVE SERVER", accent) {
            val value = backendUrl.text.toString().trim().trimEnd('/')
            if (value.isBlank()) {
                backendUrl.error = "Backend URL درج کریں"
            } else {
                prefs.edit().putString("base_url", value).apply()
                toast("Backend URL محفوظ ہوگیا")
                refreshStatus()
            }
        }
        actions.addView(saveButton, LinearLayout.LayoutParams(0, dp(46), 1f))
        refreshButton = actionButton("REFRESH", Color.rgb(35, 91, 113)) {
            refreshStatus()
        }
        actions.addView(refreshButton, LinearLayout.LayoutParams(0, dp(46), 1f).apply {
            leftMargin = dp(8)
        })
        content.addView(actions, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(16)
        })

        content.addView(sectionTitle("CONNECTION STATUS"))
        statusView = infoCard("ابھی سرور کی حالت چیک نہیں ہوئی۔")
        content.addView(statusView, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(14)
        })

        content.addView(sectionTitle("SECURITY"))
        securityView = infoCard("سیکیورٹی کی شرائط لوڈ ہو رہی ہیں۔")
        content.addView(securityView, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(14)
        })

        content.addView(TextView(this).apply {
            text = "اہم وضاحت: یہ اسکرین backend کے STAR CONNECT status API کو چیک کرتی ہے۔ جب تک authenticated MCP/Termux handshake مکمل نہ ہو، ایپ کنکشن کو Connected نہیں دکھائے گی۔"
            textSize = 12f
            setTextColor(Color.rgb(255, 205, 130))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = rounded(Color.rgb(57, 42, 25), 12)
        })

        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(actionButton("←  BACK TO STAR DEVELOPER AI", panel) {
            finish()
        }, LinearLayout.LayoutParams(-1, dp(48)).apply {
            topMargin = dp(10)
        })
        setContentView(root)
        refreshStatus()
    }

    private fun refreshStatus() {
        val base = backendUrl.text.toString().trim().trimEnd('/')
        if (base.isBlank()) {
            backendUrl.error = "Backend URL درج کریں"
            return
        }
        refreshButton.isEnabled = false
        statusView.text = "سرور سے رابطہ کیا جا رہا ہے..."
        securityView.text = "سیکیورٹی معلومات حاصل کی جا رہی ہیں..."
        io.execute {
            try {
                val status = getJson("$base/api/star-connect/status")
                val security = getJson("$base/api/star-connect/security")
                val connected = status.optBoolean("remote_gateway_connected", false)
                val state = status.optString("connection_status", "unknown")
                val statusText = buildString {
                    append("Module: ").append(status.optString("module", "STAR CONNECT"))
                    append("\nBackend API: Available")
                    append("\nGateway: ").append(if (connected) "Connected" else "Not connected")
                    append("\nState: ").append(state)
                    append("\nTransport: ").append(status.optString("transport", "unknown"))
                    append("\n\n").append(status.optString("message", ""))
                }
                val securityText = buildString {
                    append("Remote HTTPS required: ").append(security.optBoolean("https_required_for_remote"))
                    append("\nProject scope required: ").append(security.optBoolean("project_scope_required"))
                    append("\nArbitrary shell: ").append(if (security.optBoolean("arbitrary_shell_allowed")) "Not restricted" else "Disabled")
                    append("\nApproval for changes: ").append(security.optBoolean("explicit_approval_required_for_mutations"))
                    append("\nSecrets exposed by API: ").append(security.optBoolean("secrets_returned_by_api"))
                }
                runOnUiThread {
                    statusView.text = statusText
                    securityView.text = securityText
                    refreshButton.isEnabled = true
                }
            } catch (error: Exception) {
                runOnUiThread {
                    statusView.text = "Backend API دستیاب نہیں۔\n" + (error.message ?: "Network error")
                    securityView.text = "سرور سے سیکیورٹی معلومات نہیں مل سکیں۔"
                    refreshButton.isEnabled = true
                }
            }
        }
    }

    private fun getJson(address: String): JSONObject {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 7000
            readTimeout = 7000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw IllegalStateException("HTTP $code: $body")
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun sectionTitle(value: String) = TextView(this).apply {
        text = value
        textSize = 10f
        letterSpacing = 0.8f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.rgb(175, 150, 255))
        setPadding(dp(2), dp(5), dp(2), dp(7))
    }

    private fun infoCard(value: String) = TextView(this).apply {
        text = value
        textSize = 13f
        setTextColor(Color.WHITE)
        setPadding(dp(13), dp(13), dp(13), dp(13))
        background = rounded(panel, 13)
    }

    private fun actionButton(label: String, color: Int, action: () -> Unit) =
        Button(this).apply {
            text = label
            textSize = 11f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(color, 12)
            minHeight = 0
            minWidth = 0
            setOnClickListener { action() }
        }

    private fun rounded(color: Int, radius: Int) =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun toast(value: String) =
        android.widget.Toast.makeText(this, value, android.widget.Toast.LENGTH_SHORT).show()

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }
}
