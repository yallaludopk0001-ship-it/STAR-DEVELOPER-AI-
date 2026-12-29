package com.stardeveloperai.app

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.os.StatFs
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import android.app.AlertDialog
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.util.Locale

/**
 * Phase-one app-owned development environment screen.
 *
 * This screen deliberately reports only capabilities that are actually present.
 * It does not pretend that a toolchain has been installed or execute arbitrary shell.
 */
class DevEnvironmentActivity : Activity() {
    private val backgroundColor = Color.rgb(7, 9, 22)
    private val panelColor = Color.rgb(20, 23, 47)
    private val accentColor = Color.rgb(126, 55, 255)
    private lateinit var status: TextView
    private lateinit var workspacePath: File
    private val gitExecutor = Executors.newSingleThreadExecutor()
    private lateinit var repositoryUrl: EditText
    private lateinit var repositoryName: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = backgroundColor
        window.navigationBarColor = backgroundColor

        workspacePath = File(filesDir, "star-runtime/workspace")
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            setBackgroundColor(backgroundColor)
        }
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        content.addView(TextView(this).apply {
            text = "DEVELOPMENT ENVIRONMENT"
            textSize = 19f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }, margin(bottom = 6))
        content.addView(TextView(this).apply {
            text = "An app-managed workspace and toolchain. No separate Termux installation is required for this environment."
            textSize = 13f
            setTextColor(Color.rgb(164, 172, 204))
        }, margin(bottom = 16))

        status = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(panelColor, 16)
        }
        content.addView(status, margin(bottom = 12))

        val createWorkspace = Button(this).apply {
            text = "PREPARE WORKSPACE"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(accentColor, 12)
            setOnClickListener { prepareWorkspace() }
        }
        content.addView(createWorkspace, margin(bottom = 9))

        val refresh = Button(this).apply {
            text = "REFRESH DEVICE STATUS"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(39, 47, 78), 12)
            setOnClickListener { refreshStatus() }
        }
        content.addView(refresh, margin(bottom = 14))

        content.addView(section("GitHub projects"), margin(bottom = 5))
        content.addView(info(
            "GitHub account connection",
            "Connect with a fine-grained GitHub token. Use repository Contents: Read-only permission. The token is encrypted with Android Keystore and is never sent to STAR servers."
        ), margin(bottom = 9))
        val connectButton = Button(this).apply {
            text = if (ApiKeyStore.get(this@DevEnvironmentActivity, "github").isBlank()) "CONNECT GITHUB" else "GITHUB CONNECTED · MANAGE"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(39, 47, 78), 12)
            setOnClickListener { showGitHubConnectionDialog() }
        }
        content.addView(connectButton, margin(bottom = 8))

        repositoryUrl = EditText(this).apply {
            hint = "https://github.com/owner/repository"
            setHintTextColor(Color.rgb(130, 140, 175))
            setTextColor(Color.WHITE)
            textSize = 13f
            isSingleLine = true
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = rounded(panelColor, 10)
        }
        content.addView(repositoryUrl, margin(bottom = 7))

        repositoryName = EditText(this).apply {
            hint = "Folder name (for example: my-project)"
            setHintTextColor(Color.rgb(130, 140, 175))
            setTextColor(Color.WHITE)
            textSize = 13f
            isSingleLine = true
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = rounded(panelColor, 10)
        }
        content.addView(repositoryName, margin(bottom = 8))

        val cloneButton = Button(this).apply {
            text = "CLONE GITHUB REPOSITORY"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(accentColor, 12)
            setOnClickListener { clonePublicRepository() }
        }
        content.addView(cloneButton, margin(bottom = 7))

        val statusButton = Button(this).apply {
            text = "CHECK REPOSITORY STATUS"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(39, 47, 78), 12)
            setOnClickListener { startActivity(android.content.Intent(this@DevEnvironmentActivity, GitHubRepositorySessionActivity::class.java)) }
        }
        content.addView(statusButton, margin(bottom = 14))

        content.addView(section("Runtime catalog"), margin(bottom = 5))
        content.addView(info(
            "Verified packages: " + RuntimeCatalog.verifiedPackages.size,
            RuntimeCatalog.summary(Build.SUPPORTED_ABIS, StatFs(filesDir.absolutePath).availableBytes)
        ), margin(bottom = 8))
        content.addView(info("Android native component", NativeRuntime.status()), margin(bottom = 12))

        content.addView(section("Planned toolchain"), margin(bottom = 5))
        content.addView(info("Git and language runtimes", "Architecture-specific, checksum-verified packages installed on demand."), margin(bottom = 7))
        content.addView(info("Android build tools", "JDK, Gradle and Android SDK components. The app will check available storage and ask before large downloads."), margin(bottom = 7))
        content.addView(info("Project workspace", "Private app storage, preserved across normal app updates. Public GitHub cloning is available above."), margin(bottom = 7))

        content.addView(TextView(this).apply {
            text = "Security: project operations will be confined to the app workspace. No root access or unrestricted AI-generated shell commands."
            textSize = 11f
            setTextColor(Color.rgb(164, 172, 204))
            setPadding(dp(4), dp(12), dp(4), dp(12))
        })
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val back = Button(this).apply {
            text = "BACK"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(39, 47, 78), 12)
            setOnClickListener { finish() }
        }
        root.addView(back, margin(top = 8))
        setContentView(root)
        refreshStatus()
    }


    private fun showGitHubConnectionDialog() {
        val field = EditText(this).apply {
            hint = "GitHub fine-grained access token"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(Color.BLACK)
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(field, LinearLayout.LayoutParams(-1, -2))
            addView(TextView(this@DevEnvironmentActivity).apply {
                text = "Create a fine-grained token for the required repositories with Contents: Read-only. Do not paste the token into chat."
                textSize = 12f
                setTextColor(Color.DKGRAY)
            })
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Connect GitHub")
            .setView(body)
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Disconnect") { _, _ -> ApiKeyStore.remove(this, "github") }
            .setPositiveButton("Verify & Save", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val token = field.text.toString().trim()
                if (token.isBlank()) { field.error = "Enter a token"; return@setOnClickListener }
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                gitExecutor.execute {
                    try {
                        val connection = (URL("https://api.github.com/user").openConnection() as HttpURLConnection).apply {
                            requestMethod = "GET"
                            connectTimeout = 15000
                            readTimeout = 20000
                            setRequestProperty("Authorization", "Bearer $token")
                            setRequestProperty("Accept", "application/vnd.github+json")
                            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                        }
                        val code = connection.responseCode
                        val raw = (if (code in 200..299) connection.inputStream else connection.errorStream)
                            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                        connection.disconnect()
                        if (code !in 200..299) throw IllegalStateException("GitHub rejected token (HTTP $code).")
                        val login = org.json.JSONObject(raw).optString("login", "GitHub user")
                        ApiKeyStore.save(this@DevEnvironmentActivity, "github", token)
                        runOnUiThread {
                            dialog.dismiss()
                            status.text = buildStatus() + "\n\nGitHub connected: " + login
                            Toast.makeText(this, "GitHub connected securely.", Toast.LENGTH_LONG).show()
                        }
                    } catch (error: Exception) {
                        runOnUiThread {
                            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                            Toast.makeText(this, error.message ?: "GitHub verification failed.", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
        dialog.show()
    }

    private fun clonePublicRepository() {
        val url = repositoryUrl.text.toString().trim()
        val name = repositoryName.text.toString().trim()
        if (url.isBlank() || name.isBlank()) {
            Toast.makeText(this, "Enter a repository URL and folder name.", Toast.LENGTH_SHORT).show()
            return
        }
        status.text = "GitHub: cloning repository... Please keep the app open."
        gitExecutor.execute {
            try {
                val token = ApiKeyStore.get(this@DevEnvironmentActivity, "github").takeIf { it.isNotBlank() }
                val cloned = GitWorkspace.cloneRepository(workspacePath, name, url, token)
                runOnUiThread {
                    status.text = buildStatus() + "\n\nGitHub: clone complete\nRepository: " + cloned.name
                    Toast.makeText(this, "Repository cloned successfully.", Toast.LENGTH_LONG).show()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    status.text = buildStatus() + "\n\nGitHub clone failed: " + (error.message ?: "Unknown error")
                    Toast.makeText(this, "Clone failed. Check the repository URL and connection.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun checkRepositoryStatus() {
        val name = repositoryName.text.toString().trim()
        if (name.isBlank()) {
            Toast.makeText(this, "Enter the repository folder name.", Toast.LENGTH_SHORT).show()
            return
        }
        status.text = buildStatus() + "\n\nChecking repository status for: " + name
        Toast.makeText(this, "Checking repository...", Toast.LENGTH_SHORT).show()
        gitExecutor.execute {
            try {
                val result = GitWorkspace.status(workspacePath, name)
                val details = "Repository status\nFolder: $name\nBranch: ${result.branch ?: "detached"}\n" +
                    "Clean: ${result.clean}\nAdded: ${result.added}\nChanged: ${result.changed}\n" +
                    "Removed: ${result.removed}\nUntracked: ${result.untracked}"
                runOnUiThread {
                    status.text = buildStatus() + "\n\n" + details
                    Toast.makeText(this, "Repository status loaded.", Toast.LENGTH_LONG).show()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    val reason = error.message ?: "Unknown error"
                    val folder = File(workspacePath, name)
                    val hint = if (folder.exists() && !File(folder, ".git").isDirectory) {
                        "\nThe folder exists, but it is not a Git repository. Clone into a different folder name or remove the incomplete folder from the app workspace."
                    } else ""
                    status.text = buildStatus() + "\n\nGit status unavailable: " + reason + hint
                    Toast.makeText(this, "Git status unavailable: " + reason, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onDestroy() {
        gitExecutor.shutdown()
        super.onDestroy()
    }

    private fun prepareWorkspace() {
        val ready = workspacePath.isDirectory || workspacePath.mkdirs()
        status.text = buildStatus() + "\n\nWorkspace: " +
            if (ready) "Ready" else "Could not create workspace"
        status.append("\nPath: " + workspacePath.absolutePath)
    }

    private fun refreshStatus() {
        status.text = buildStatus()
    }

    private fun buildStatus(): String {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "Unknown"
        val stats = StatFs(filesDir.absolutePath)
        val freeBytes = stats.availableBytes
        val totalBytes = stats.totalBytes
        return "DEVICE STATUS\n" +
            "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
            "Architecture: $abi\n" +
            "Free app-storage volume: ${formatBytes(freeBytes)} / ${formatBytes(totalBytes)}\n" +
            "Workspace: " + (if (workspacePath.isDirectory) "Ready" else "Not prepared") +
            "\nToolchain: Not installed"
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var index = -1
        do { value /= 1024.0; index++ } while (value >= 1024.0 && index < units.lastIndex)
        return String.format(Locale.US, "%.1f %s", value, units[index.coerceAtMost(units.lastIndex)])
    }

    private fun section(value: String) = TextView(this).apply {
        text = value
        textSize = 14f
        setTextColor(Color.WHITE)
        typeface = Typeface.DEFAULT_BOLD
    }

    private fun info(title: String, description: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(13), dp(11), dp(13), dp(11))
        background = rounded(panelColor, 13)
        addView(TextView(this@DevEnvironmentActivity).apply {
            text = title
            textSize = 13f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        })
        addView(TextView(this@DevEnvironmentActivity).apply {
            text = description
            textSize = 11f
            setTextColor(Color.rgb(164, 172, 204))
        })
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun margin(bottom: Int = 0, top: Int = 0) =
        LinearLayout.LayoutParams(-1, -2).apply {
            this.bottomMargin = dp(bottom)
            this.topMargin = dp(top)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
