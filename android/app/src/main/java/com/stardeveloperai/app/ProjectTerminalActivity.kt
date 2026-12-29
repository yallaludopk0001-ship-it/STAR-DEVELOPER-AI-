package com.stardeveloperai.app

import android.app.Activity
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

class ProjectTerminalActivity : Activity() {
    private val bg = Color.rgb(7, 9, 22)
    private val panel = Color.rgb(14, 20, 36)
    private val green = Color.rgb(100, 230, 150)
    private lateinit var output: TextView
    private lateinit var command: EditText
    private lateinit var rootDir: File
    private var currentDir: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        rootDir = File(filesDir, "STARProjects").apply { if (!exists()) mkdirs() }
        currentDir = rootDir
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(12))
            setBackgroundColor(bg)
        }
        root.addView(TextView(this).apply {
            text = "✦  PROJECT TERMINAL"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        root.addView(TextView(this).apply {
            text = "محفوظ ٹرمینل • صرف STARProjects فولڈر"
            textSize = 11f
            setTextColor(Color.rgb(157, 169, 198))
            setPadding(0, dp(5), 0, dp(14))
        })
        val scroll = ScrollView(this).apply {
            setBackground(rounded(panel, 12))
            isFillViewport = true
            isVerticalScrollBarEnabled = true
            overScrollMode = ScrollView.OVER_SCROLL_IF_CONTENT_SCROLLS
            isSmoothScrollingEnabled = true
        }
        output = TextView(this).apply {
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setTextColor(green)
            setTextIsSelectable(true)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            text = "STAR TERMINAL  /  SAFE MODE\n────────────────────────\nWelcome to STAR Developer Studio.\nType help to see available commands.\n\n"
        }
        scroll.addView(output)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        command = EditText(this).apply {
            hint = "command لکھیں..."
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            typeface = Typeface.MONOSPACE
            setSingleLine(true)
            setBackground(rounded(panel, 12))
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        root.addView(command, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(Button(this).apply {
            text = "RUN"
            setTextColor(Color.WHITE)
            setBackground(rounded(Color.rgb(34, 111, 83), 11))
            setOnClickListener { runCommand() }
        }, LinearLayout.LayoutParams(0, dp(46), 1f))
        buttons.addView(Button(this).apply {
            text = "COPY OUTPUT"
            setTextColor(Color.WHITE)
            setBackground(rounded(Color.rgb(48, 91, 125), 11))
            setOnClickListener {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("STAR Terminal output", output.text))
                android.widget.Toast.makeText(this@ProjectTerminalActivity, "Terminal output copied", android.widget.Toast.LENGTH_SHORT).show()
            }
        }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { leftMargin = dp(8) })
        buttons.addView(Button(this).apply {
            text = "CLEAR"
            setTextColor(Color.WHITE)
            setBackground(rounded(Color.rgb(42, 51, 78), 11))
            setOnClickListener { output.text = ""; appendLine("Terminal cleared.") }
        }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { leftMargin = dp(8) })
        root.addView(buttons, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(8) })
        root.addView(Button(this).apply {
            text = "DEVELOPMENT ENVIRONMENT  ·  GITHUB WORKSPACE"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackground(rounded(Color.rgb(67, 53, 119), 11))
            setOnClickListener { startActivity(Intent(this@ProjectTerminalActivity, DevEnvironmentActivity::class.java)) }
        }, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(8) })
        setContentView(root)
        val relative = intent.getStringExtra("project_relative_dir")
        if (!relative.isNullOrBlank()) {
            try {
                val target = File(rootDir, relative).canonicalFile
                if (isWithin(rootDir, target) && target.isDirectory) currentDir = target
                else appendLine("Project folder not found or access denied; using STARProjects root.")
            } catch (_: Exception) { appendLine("Invalid project folder; using STARProjects root.") }
        }
        val workingDir = currentDir ?: rootDir
        val suffix = workingDir.relativeTo(rootDir).path.let { if (it == ".") "" else "/$it" }
        appendLine("Working directory: /STARProjects" + suffix)
    }

    private fun runCommand() {
        val raw = command.text.toString().trim()
        command.text.clear()
        if (raw.isBlank()) return
        appendLine("\n$ ${currentDir?.name ?: "STARProjects"} > $raw")
        try {
            val parts = tokenize(raw)
            if (parts.isEmpty()) return
            val args = parts.drop(1)
            when (parts[0].lowercase()) {
                "help" -> appendLine("help                 Show commands\npwd                  Show current folder\nls                   List files\ntree                 Show files and folders\ncd <folder|..>       Change folder\ncat <file>           Read text file\nedit <file>          Open file in Code Editor\nmkdir <folder>       Create folder\ntouch <file>         Create empty file\nrm <name>            Delete file or empty folder\nmv <src> <dest>      Move or rename item\ncp <src> <dest>      Copy file or folder\nclear                Clear screen\n\nOnly STARProjects is accessible; no system shell is executed.")
                "pwd" -> {
                    val relative = currentDir!!.relativeTo(rootDir).path
                    appendLine("/STARProjects" + if (relative.isBlank()) "" else "/$relative")
                }
                "ls" -> {
                    val files = currentDir!!.listFiles()?.filter { isInside(it) }?.sortedBy { it.name.lowercase() } ?: emptyList()
                    if (files.isEmpty()) appendLine("(empty)") else files.forEach {
                        appendLine((if (it.isDirectory) "[DIR] " else "[FILE] ") + it.name)
                    }
                }
                "tree" -> showTree(currentDir ?: rootDir, "")
                "cd" -> {
                    val target = args.firstOrNull() ?: ""
                    val next = if (target == "..") currentDir!!.parentFile ?: rootDir else resolve(target)
                    if (next.isDirectory && isInside(next)) {
                        currentDir = next
                        appendLine("Now in: /STARProjects/" + next.relativeTo(rootDir).path)
                    } else appendLine("Folder not found or access denied.")
                }
                "cat" -> {
                    val file = args.firstOrNull()?.let { resolve(it) }
                    if (file == null || !file.isFile || !isInside(file)) appendLine("File not found or access denied.")
                    else if (file.length() > 256 * 1024) appendLine("File too large (256 KB limit).")
                    else appendLine(file.readText().take(20000))
                }
                "edit", "open" -> {
                    val requested = args.joinToString(" ").trim()
                    val target = if (requested.isBlank()) null else resolve(requested)
                    if (target == null || !target.isFile || !isInside(target)) {
                        appendLine("File not found or access denied. Usage: edit <file>")
                    } else if (target.length() > 1024 * 1024) {
                        appendLine("File too large for editor (1 MB limit).")
                    } else {
                        val relative = target.relativeTo(rootDir).path
                        appendLine("Opening in Code Editor: " + relative)
                        startActivity(Intent(this, CodeEditorActivity::class.java)
                            .putExtra("project_relative_path", relative))
                    }
                }
                "mkdir" -> createEntry(args.firstOrNull(), true)
                "touch" -> createEntry(args.firstOrNull(), false)
                "rm" -> {
                    val target = args.firstOrNull()?.let { resolve(it) }
                    if (target == null || !isInside(target) || target == rootDir || !target.exists()) appendLine("Target not found or access denied.")
                    else if (target.isDirectory && target.listFiles()?.isNotEmpty() == true) appendLine("Folder is not empty.")
                    else if (target.delete()) appendLine("Deleted: " + target.name)
                    else appendLine("Delete failed: item could not be removed.")
                }
                "mv", "rename" -> {
                    if (args.size != 2) appendLine("Usage: mv <source> <destination>")
                    else {
                        val source = resolve(args[0])
                        val destination = resolve(args[1])
                        if (!source.exists() || source == rootDir || !isInside(source) || !isInside(destination)) {
                            appendLine("Source or destination is invalid / access denied.")
                        } else if (destination.exists()) {
                            appendLine("Destination already exists; nothing overwritten.")
                        } else if (isWithin(source, destination)) {
                            appendLine("Cannot move a folder inside itself.")
                        } else {
                            destination.parentFile?.let { if (!it.exists() && !it.mkdirs()) error("Destination folder could not be created.") }
                            if (source.renameTo(destination)) appendLine("Moved / renamed: " + destination.relativeTo(rootDir).path)
                            else appendLine("Move failed. Source and destination may be on incompatible storage.")
                        }
                    }
                }
                "cp", "copy" -> {
                    if (args.size != 2) appendLine("Usage: cp <source> <destination>")
                    else {
                        val source = resolve(args[0])
                        val destination = resolve(args[1])
                        if (!source.exists() || source == rootDir || !isInside(source) || !isInside(destination)) {
                            appendLine("Source or destination is invalid / access denied.")
                        } else if (destination.exists()) {
                            appendLine("Destination already exists; nothing overwritten.")
                        } else if (source.isDirectory && isWithin(source, destination)) {
                            appendLine("Cannot copy a folder inside itself.")
                        } else {
                            try {
                                destination.parentFile?.let { if (!it.exists() && !it.mkdirs()) error("Destination folder could not be created.") }
                                copyEntrySafely(source, destination)
                                appendLine("Copied: " + destination.relativeTo(rootDir).path)
                            } catch (e: Exception) {
                                destination.deleteRecursively()
                                appendLine("Copy failed: " + (e.message ?: "unknown error"))
                            }
                        }
                    }
                }
                "clear" -> output.text = ""
                else -> appendLine("Unknown command. Type help.")
            }
        } catch (e: Exception) {
            appendLine("Error: " + (e.message ?: "command failed"))
        }
    }

    private fun tokenize(input: String): List<String> {
        val result = mutableListOf<String>()
        val token = StringBuilder()
        var quote: Char? = null
        var escaping = false
        var started = false
        for (ch in input) {
            if (escaping) { token.append(ch); escaping = false; started = true; continue }
            if (ch == '\\' && quote != null) { escaping = true; continue }
            if (quote != null) {
                if (ch == quote) quote = null else token.append(ch)
                started = true
            } else if (ch == '\'' || ch == '"') {
                quote = ch
                started = true
            } else if (ch.isWhitespace()) {
                if (started) { result.add(token.toString()); token.setLength(0); started = false }
            } else { token.append(ch); started = true }
        }
        if (escaping) token.append('\\')
        if (quote != null) throw IllegalArgumentException("Quoted path مکمل نہیں ہے۔")
        if (started) result.add(token.toString())
        return result
    }

    private fun copyEntrySafely(source: File, destination: File) {
        var copiedFiles = 0
        var copiedBytes = 0L
        fun copyNode(from: File, to: File, depth: Int) {
            if (depth > 12) throw IllegalArgumentException("Folder nesting exceeds 12 levels.")
            if (!isInside(from) || !isInside(to)) throw SecurityException("Copy path escapes STARProjects.")
            if (from.isDirectory) {
                if (!to.mkdir()) throw IllegalStateException("Could not create folder: " + to.name)
                val children = from.listFiles() ?: throw IllegalStateException("Could not read folder: " + from.name)
                children.forEach { child ->
                    if (!isInside(child)) throw SecurityException("Folder contains an unsafe linked path.")
                    copyNode(child, File(to, child.name), depth + 1)
                }
            } else {
                copiedFiles++
                copiedBytes += from.length()
                if (copiedFiles > 1000 || copiedBytes > 20L * 1024 * 1024) throw IllegalArgumentException("Copy limit exceeded (1000 files / 20 MB).")
                from.inputStream().use { input ->
                    to.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                        }
                    }
                }
            }
        }
        copyNode(source, destination, 0)
    }

    private fun createEntry(name: String?, directory: Boolean) {
        if (name.isNullOrBlank()) {
            appendLine(if (directory) "Usage: mkdir <folder>" else "Usage: touch <file>")
            return
        }
        val target = resolve(name)
        if (!isInside(target) || target == rootDir) { appendLine("Access denied."); return }
        if (target.exists()) { appendLine("Already exists."); return }
        val ok = if (directory) target.mkdirs() else {
            target.parentFile?.mkdirs()
            target.createNewFile()
        }
        appendLine(if (ok) "Created: ${target.name}" else "Could not create item.")
    }

    private fun resolve(path: String): File {
        val base = currentDir ?: rootDir
        return File(if (path.startsWith("/")) rootDir else base, path.removePrefix("/")).canonicalFile
    }

    private fun isWithin(parent: File, child: File): Boolean =
        ProjectPathGuard.isWithin(parent, child)

    private fun isInside(file: File): Boolean = isWithin(rootDir, file)

    private fun showTree(dir: File, indent: String, depth: Int = 0, budget: IntArray = intArrayOf(0)) {
        if (depth >= 12 || budget[0] >= 1000) return
        dir.listFiles()?.filter { isInside(it) }?.sortedBy { it.name.lowercase() }?.forEach { item ->
            if (budget[0] >= 1000) return
            budget[0]++
            appendLine(indent + (if (item.isDirectory) "[+] " else " - ") + item.name)
            if (item.isDirectory) showTree(item, indent + "  ", depth + 1, budget)
        }
        if (depth == 0 && budget[0] >= 1000) appendLine("... tree output limited to 1000 items.")
    }

    private fun appendLine(value: String) {
        val scroll = output.parent as? ScrollView
        val wasAtBottom = scroll == null || scroll.scrollY + scroll.height >= output.height - dp(24)
        output.append(value + "\n")
        if (wasAtBottom) scroll?.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}