package com.stardeveloperai.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/** Workspace-confined project file browser and size-limited UTF-8 editor. */
class ProjectFileBrowserActivity : Activity() {
    private val bg = Color.rgb(7, 9, 22)
    private val panel = Color.rgb(20, 23, 47)
    private val muted = Color.rgb(164, 172, 204)
    private lateinit var repositoryRoot: File
    private lateinit var currentDirectory: File
    private lateinit var pathLabel: TextView
    private lateinit var entries: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val folder = intent.getStringExtra(EXTRA_FOLDER).orEmpty()
        if (!folder.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,79}"))) {
            Toast.makeText(this, "Invalid repository folder.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        val workspace = File(filesDir, "star-runtime/workspace").canonicalFile
        repositoryRoot = File(workspace, folder).canonicalFile
        if (repositoryRoot.parentFile != workspace || !repositoryRoot.isDirectory) {
            Toast.makeText(this, "Repository is not present in the app workspace.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        currentDirectory = repositoryRoot
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(12))
            setBackgroundColor(bg)
        }
        root.addView(TextView(this).apply {
            text = "PROJECT FILES"
            textSize = 20f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }, lp(bottom = 5))
        root.addView(TextView(this).apply {
            text = folder
            textSize = 13f
            setTextColor(muted)
        }, lp(bottom = 10))
        pathLabel = TextView(this).apply {
            textSize = 12f
            setTextColor(muted)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = rounded(panel, 10)
        }
        root.addView(pathLabel, lp(bottom = 8))
        val scroll = ScrollView(this)
        entries = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(entries)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        actions.addView(Button(this).apply {
            text = "NEW FILE"; isAllCaps = false
            setOnClickListener { createFileDialog() }
        }, LinearLayout.LayoutParams(0, dp(50), 1f).apply { rightMargin = dp(4) })
        actions.addView(Button(this).apply {
            text = "UP"; isAllCaps = false
            setOnClickListener { navigateUp() }
        }, LinearLayout.LayoutParams(0, dp(50), 1f).apply { leftMargin = dp(4); rightMargin = dp(4) })
        actions.addView(Button(this).apply {
            text = "BACK"; isAllCaps = false
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(0, dp(50), 1f).apply { leftMargin = dp(4) })
        root.addView(actions, lp(top = 8))
        setContentView(root)
        renderDirectory()
    }

    private fun renderDirectory() {
        entries.removeAllViews()
        pathLabel.text = repositoryRoot.name + currentDirectory.canonicalPath.removePrefix(repositoryRoot.canonicalPath)
        val children = currentDirectory.listFiles()?.sortedWith(
            compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() }
        ).orEmpty()
        if (children.isEmpty()) entries.addView(TextView(this).apply {
            text = "This folder is empty."
            setTextColor(muted)
            setPadding(dp(10), dp(18), dp(10), dp(18))
        })
        for (file in children) {
            val safe = try { file.canonicalFile.toPath().startsWith(repositoryRoot.toPath()) } catch (_: Exception) { false }
            if (!safe) continue
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(13), dp(11), dp(13), dp(11))
                background = rounded(panel, 11)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (file.isDirectory) { currentDirectory = file.canonicalFile; renderDirectory() }
                    else openFile(file)
                }
            }
            row.addView(TextView(this).apply {
                text = (if (file.isDirectory) "📁  " else "📄  ") + file.name
                textSize = 14f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            })
            row.addView(TextView(this).apply {
                text = if (file.isDirectory) "Folder" else formatBytes(file.length())
                textSize = 11f; setTextColor(muted)
            })
            entries.addView(row, lp(bottom = 6))
        }
    }

    private fun openFile(file: File) {
        val target = safeFile(file) ?: return
        if (target.length() > MAX_EDIT_BYTES) {
            Toast.makeText(this, "File is too large to edit here (limit 512 KB).", Toast.LENGTH_LONG).show(); return
        }
        if (target.extension.lowercase() in setOf("png", "jpg", "jpeg", "webp", "gif", "apk", "jar", "so", "zip", "pdf")) {
            Toast.makeText(this, "Binary file preview/edit is not supported.", Toast.LENGTH_LONG).show(); return
        }
        val text = try { target.readText(Charsets.UTF_8) } catch (_: Exception) {
            Toast.makeText(this, "Could not read this file as UTF-8 text.", Toast.LENGTH_LONG).show(); return
        }
        val editor = EditText(this).apply {
            setText(text); setTextColor(Color.BLACK); textSize = 13f
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            minLines = 12; maxLines = 22; setSelection(0)
        }
        AlertDialog.Builder(this).setTitle(target.name).setView(editor)
            .setNegativeButton("CANCEL", null)
            .setNeutralButton("SAVE") { _, _ -> saveFile(target, editor.text.toString()) }
            .setPositiveButton("CLOSE", null).show()
    }

    private fun saveFile(target: File, updated: String) {
        val safe = safeFile(target) ?: return
        if (updated.toByteArray(Charsets.UTF_8).size > MAX_EDIT_BYTES) {
            Toast.makeText(this, "File exceeds the 512 KB edit limit.", Toast.LENGTH_LONG).show(); return
        }
        try {
            val temp = File(safe.parentFile, safe.name + ".star-tmp")
            temp.writeText(updated, Charsets.UTF_8)
            if (safe.exists() && !safe.delete()) throw IllegalStateException("Could not replace original file.")
            if (!temp.renameTo(safe)) { temp.delete(); throw IllegalStateException("Could not save file.") }
            Toast.makeText(this, "Saved " + safe.name, Toast.LENGTH_SHORT).show()
            renderDirectory()
        } catch (error: Exception) {
            Toast.makeText(this, error.message ?: "Save failed.", Toast.LENGTH_LONG).show()
        }
    }

    private fun createFileDialog() {
        val field = EditText(this).apply { hint = "example.py or src/Main.kt"; setTextColor(Color.BLACK) }
        AlertDialog.Builder(this).setTitle("Create text file").setView(field)
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("CREATE") { _, _ ->
                val relative = field.text.toString().trim()
                try {
                    require(relative.isNotBlank() && !relative.startsWith("/") && !relative.contains("\\"))
                    val destination = File(currentDirectory, relative).canonicalFile
                    require(destination.toPath().startsWith(repositoryRoot.toPath()))
                    require(destination.name.isNotBlank() && !destination.name.startsWith(".git"))
                    require(!destination.exists()) { "File already exists." }
                    require(destination.parentFile.mkdirs() || destination.parentFile.isDirectory) { "Could not create folder." }
                    destination.writeText("", Charsets.UTF_8)
                    renderDirectory(); openFile(destination)
                } catch (error: Exception) {
                    Toast.makeText(this, error.message ?: "Invalid file path.", Toast.LENGTH_LONG).show()
                }
            }.show()
    }

    private fun navigateUp() {
        if (currentDirectory == repositoryRoot) return
        val parent = currentDirectory.parentFile?.canonicalFile ?: return
        if (parent.toPath().startsWith(repositoryRoot.toPath())) { currentDirectory = parent; renderDirectory() }
    }

    private fun safeFile(file: File): File? = try {
        val target = file.canonicalFile
        if (!target.toPath().startsWith(repositoryRoot.toPath()) || !target.isFile) null else target
    } catch (_: Exception) { null }

    private fun formatBytes(size: Long): String = when {
        size < 1024 -> "$size B"
        size < 1024 * 1024 -> "${size / 1024} KB"
        else -> "${size / (1024 * 1024)} MB"
    }
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun lp(bottom: Int = 0, top: Int = 0) = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(bottom); topMargin = dp(top) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_FOLDER = "repository_folder"
        private const val MAX_EDIT_BYTES = 512 * 1024L
    }
}
