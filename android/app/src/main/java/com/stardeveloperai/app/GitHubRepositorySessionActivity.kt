package com.stardeveloperai.app

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.io.File
import java.util.concurrent.Executors

/**
 * Dedicated GitHub repository browser. Search filters the connected account's
 * repositories locally; selecting a repository exposes its branch and actions.
 */
class GitHubRepositorySessionActivity : Activity() {
    private val bg = Color.rgb(7, 9, 22)
    private val panel = Color.rgb(20, 23, 47)
    private val muted = Color.rgb(164, 172, 204)
    private val accent = Color.rgb(126, 55, 255)
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var list: LinearLayout
    private lateinit var search: EditText
    private lateinit var headline: TextView
    private lateinit var allButton: Button
    private lateinit var clonedButton: Button
    private var showClonedOnly = false
    private var repositories = JSONArray()
    private var loading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(12))
            setBackgroundColor(bg)
        }
        root.addView(TextView(this).apply {
            text = "GITHUB REPOSITORIES"
            textSize = 20f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }, lp(bottom = 6))
        root.addView(TextView(this).apply {
            text = "Browse repositories connected to your GitHub account."
            textSize = 13f
            setTextColor(muted)
        }, lp(bottom = 12))
        search = EditText(this).apply {
            hint = "Search repository name..."
            setHintTextColor(Color.rgb(130, 140, 175))
            setTextColor(Color.WHITE)
            textSize = 14f
            setSingleLine(true)
            setPadding(dp(13), dp(12), dp(13), dp(12))
            background = rounded(panel, 12)
        }
        root.addView(search, lp(bottom = 8))
        val filters = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        allButton = Button(this).apply {
            text = "ALL REPOSITORIES"
            isAllCaps = false
            setOnClickListener {
                showClonedOnly = false
                updateFilterButtons()
                renderRepositories()
            }
        }
        clonedButton = Button(this).apply {
            text = "CLONED"
            isAllCaps = false
            setOnClickListener {
                showClonedOnly = true
                updateFilterButtons()
                renderRepositories()
            }
        }
        filters.addView(allButton, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(5) })
        filters.addView(clonedButton, LinearLayout.LayoutParams(0, dp(48), 1f).apply { leftMargin = dp(5) })
        root.addView(filters, lp(bottom = 8))
        headline = TextView(this).apply {
            text = "Loading repositories..."
            textSize = 12f
            setTextColor(muted)
        }
        root.addView(headline, lp(bottom = 8))
        val scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        actions.addView(Button(this).apply {
            text = "REFRESH"
            isAllCaps = false
            setOnClickListener { loadRepositories() }
        }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { rightMargin = dp(6) })
        actions.addView(Button(this).apply {
            text = "BACK"
            isAllCaps = false
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { leftMargin = dp(6) })
        root.addView(actions, lp(top = 8))
        setContentView(root)
        updateFilterButtons()
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { renderRepositories() }
            override fun afterTextChanged(s: Editable?) {}
        })
        loadRepositories()
    }

    private fun loadRepositories() {
        val token = ApiKeyStore.get(this, "github")
        if (token.isBlank()) {
            headline.text = "GitHub is not connected. Return and connect your account first."
            list.removeAllViews()
            return
        }
        if (loading) return
        loading = true
        headline.text = "Fetching repositories..."
        executor.execute {
            try {
                val connection = (URL("https://api.github.com/user/repos?visibility=all&affiliation=owner,collaborator,organization_member&sort=updated&per_page=100").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15000
                    readTimeout = 25000
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                }
                val code = connection.responseCode
                val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                connection.disconnect()
                if (code !in 200..299) throw IllegalStateException("GitHub repositories request failed (HTTP $code). Check token repository access and Metadata: Read permission.")
                val data = JSONArray(body)
                runOnUiThread {
                    repositories = data
                    loading = false
                    renderRepositories()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    loading = false
                    headline.text = error.message ?: "Could not load repositories."
                    list.removeAllViews()
                }
            }
        }
    }

    private fun renderRepositories() {
        if (!::list.isInitialized) return
        list.removeAllViews()
        val query = search.text.toString().trim().lowercase()
        var shown = 0
        for (i in 0 until repositories.length()) {
            val repo = repositories.optJSONObject(i) ?: continue
            val fullName = repo.optString("full_name")
            val description = repo.optString("description", "").orEmpty()
            val branch = repo.optString("default_branch", "main")
            val privateRepo = repo.optBoolean("private", false)
            val folderName = fullName.substringAfter('/').replace(Regex("[^A-Za-z0-9._-]"), "-")
            val cloned = isClonedRepository(folderName)
            if (showClonedOnly && !cloned) continue
            if (!fullName.lowercase().contains(query) && !description.lowercase().contains(query)) continue
            shown++
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = rounded(panel, 13)
                isClickable = true
                isFocusable = true
                setOnClickListener { showRepository(repo) }
            }
            card.addView(TextView(this).apply {
                text = fullName
                textSize = 15f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
            })
            card.addView(TextView(this).apply {
                text = (if (privateRepo) "Private" else "Public") + "  •  Default branch: " + branch + if (cloned) "  •  CLONED" else ""
                textSize = 12f
                setTextColor(muted)
            })
            if (description.isNotBlank()) card.addView(TextView(this).apply {
                text = description
                textSize = 12f
                setTextColor(muted)
                maxLines = 2
            })
            list.addView(card, lp(bottom = 8))
        }
        headline.text = if (showClonedOnly) "$shown cloned repositories" else if (query.isBlank()) "$shown repositories loaded" else "$shown matching repositories"
        if (shown == 0) list.addView(TextView(this).apply {
            text = if (showClonedOnly) "No cloned repositories found in this app workspace." else if (repositories.length() == 0) "No repositories were returned for this account." else "No matching repositories. Try another search."
            textSize = 13f
            setTextColor(muted)
            setPadding(dp(10), dp(18), dp(10), dp(18))
        })
    }

    private fun isClonedRepository(folderName: String): Boolean {
        return try {
            GitWorkspace.status(File(filesDir, "star-runtime/workspace"), folderName)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun updateFilterButtons() {
        if (!::allButton.isInitialized || !::clonedButton.isInitialized) return
        allButton.isEnabled = showClonedOnly
        clonedButton.isEnabled = !showClonedOnly
        allButton.alpha = if (showClonedOnly) 0.75f else 1f
        clonedButton.alpha = if (showClonedOnly) 1f else 0.75f
    }

    private fun showRepository(repo: org.json.JSONObject) {
        val fullName = repo.optString("full_name")
        val branch = repo.optString("default_branch", "main")
        val description = repo.optString("description", "").orEmpty()
        val privateRepo = repo.optBoolean("private", false)
        val folderName = fullName.substringAfter('/').replace(Regex("[^A-Za-z0-9._-]"), "-")
        val workspace = File(filesDir, "star-runtime/workspace")
        val local = File(workspace, folderName)
        val details = "Repository: $fullName\nVisibility: " + (if (privateRepo) "Private" else "Public") +
            "\nDefault branch: $branch\nLocal workspace: " + if (local.isDirectory) "Folder exists" else "Not cloned"
        android.app.AlertDialog.Builder(this)
            .setTitle(fullName)
            .setMessage((if (description.isBlank()) "" else "$description\n\n") + details)
            .setNegativeButton("PROJECT FILES") { _, _ ->
                if (local.isDirectory) {
                    startActivity(android.content.Intent(this, ProjectFileBrowserActivity::class.java).putExtra(ProjectFileBrowserActivity.EXTRA_FOLDER, folderName))
                } else {
                    Toast.makeText(this, "Clone this repository before opening its files.", Toast.LENGTH_LONG).show()
                }
            }
            .setNeutralButton(if (local.isDirectory) "CHECK LOCAL STATUS" else "CLONE TO WORKSPACE") { _, _ ->
                if (local.isDirectory) {
                    try {
                        val state = GitWorkspace.status(workspace, folderName)
                        android.app.AlertDialog.Builder(this)
                            .setTitle("Local repository status")
                            .setMessage("Folder: $folderName\nBranch: ${state.branch ?: "detached"}\nClean: ${state.clean}\nAdded: ${state.added}\nChanged: ${state.changed}\nRemoved: ${state.removed}\nUntracked: ${state.untracked}")
                            .setPositiveButton("OK", null).show()
                    } catch (error: Exception) {
                        Toast.makeText(this, error.message ?: "Local status unavailable", Toast.LENGTH_LONG).show()
                    }
                } else {
                    cloneRepository(repo.optString("clone_url"), folderName, fullName)
                }
            }
            .setPositiveButton("OPEN ON GITHUB") { _, _ ->
                startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(repo.optString("html_url"))))
            }
            .show()
    }

    private fun cloneRepository(url: String, folder: String, fullName: String) {
        val token = ApiKeyStore.get(this, "github").takeIf { it.isNotBlank() }
        Toast.makeText(this, "Cloning $fullName...", Toast.LENGTH_LONG).show()
        executor.execute {
            try {
                val cloned = GitWorkspace.cloneRepository(File(filesDir, "star-runtime/workspace"), folder, url, token)
                runOnUiThread {
                    Toast.makeText(this, "Cloned to ${cloned.name}", Toast.LENGTH_LONG).show()
                    loadRepositories()
                }
            } catch (error: Exception) {
                runOnUiThread { Toast.makeText(this, error.message ?: "Clone failed", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun lp(bottom: Int = 0, top: Int = 0) = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(bottom); topMargin = dp(top) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
