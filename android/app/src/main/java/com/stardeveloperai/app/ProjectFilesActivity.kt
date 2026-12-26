package com.stardeveloperai.app

import android.app.Activity
import android.content.Intent
import android.app.AlertDialog
import android.app.ProgressDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.text.Editable
import android.text.TextWatcher
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

class ProjectFilesActivity : Activity() {
    private val bg = Color.rgb(7, 9, 22)
    private val panel = Color.rgb(19, 24, 45)
    private val accent = Color.rgb(126, 55, 255)
    private lateinit var listing: LinearLayout
    private lateinit var location: TextView
    private lateinit var currentDir: File
    private lateinit var rootDir: File
    private val selectedItems = linkedSetOf<File>()
    private lateinit var selectionAction: Button
    private lateinit var searchInput: EditText
    private lateinit var sortAction: Button
    private var sortMode = 0
    private val fileWorker = Executors.newSingleThreadExecutor()
    private var transferDialog: ProgressDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        rootDir = File(filesDir, "STARProjects").apply { mkdirs() }
        currentDir = rootDir
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setBackgroundColor(bg)
        }
        root.addView(TextView(this).apply {
            text = "✦  PROJECT FILES"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        location = TextView(this).apply {
            textSize = 11f
            setTextColor(Color.rgb(185, 198, 222))
            setPadding(dp(12), dp(11), dp(12), dp(11))
            background = rounded(Color.rgb(17, 23, 42), 12)
        }
        root.addView(location)
        val searchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        searchInput = EditText(this).apply {
            hint = "Search files and folders..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            textSize = 13f
            isSingleLine = true
            setPadding(dp(12), 0, dp(12), 0)
            background = rounded(panel, 11)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { refresh() }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        searchRow.addView(searchInput, LinearLayout.LayoutParams(0, dp(44), 1f))
        sortAction = Button(this).apply {
            text = "Sort: Name"
            isAllCaps = false
            textSize = 11f
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(55, 62, 91), 10)
            setOnClickListener {
                sortMode = (sortMode + 1) % 3
                text = when (sortMode) { 0 -> "Sort: Name"; 1 -> "Sort: Newest"; else -> "Sort: Size" }
                refresh()
            }
        }
        searchRow.addView(sortAction, LinearLayout.LayoutParams(dp(112), dp(44)).apply { leftMargin = dp(7) })
        root.addView(searchRow, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(8); bottomMargin = dp(5) })

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(action("New File") { createItem(false) }, LinearLayout.LayoutParams(0, dp(44), 1f))
        actions.addView(action("New Folder") { createItem(true) }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { leftMargin = dp(7) })
        root.addView(actions)
        selectionAction = action("Manage selected (0)") { showSelectionActions() }
        selectionAction.isEnabled = false
        root.addView(selectionAction, LinearLayout.LayoutParams(-1, dp(40)).apply { topMargin = dp(6) })
        root.addView(action("Open Terminal Here") {
            val relative = currentDir.relativeTo(rootDir).path
            startActivity(Intent(this, ProjectTerminalActivity::class.java).putExtra("project_relative_dir", relative))
        }, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(7) })

        val back = Button(this).apply {
            text = "↑  Parent folder"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(37, 46, 72), 11)
            setOnClickListener {
                if (currentDir != rootDir) {
                    currentDir = currentDir.parentFile ?: rootDir
                    refresh()
                }
            }
        }
        root.addView(back, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(8); bottomMargin = dp(8) })

        val scroll = ScrollView(this)
        listing = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(listing)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        root.addView(action("Back to Workspace") { finish() }, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(10) })
        setContentView(root)
        refresh()
    }

    private fun action(label: String, callback: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        setBackgroundColor(accent)
        setOnClickListener { callback() }
    }

    private fun refresh() {
        location.text = "Internal project storage / " + currentDir.relativeTo(rootDir).path.let { if (it == ".") "Projects" else it }
        listing.removeAllViews()
        selectedItems.removeAll { !it.exists() || it.parentFile?.canonicalFile != currentDir.canonicalFile }
        updateSelectionAction()
        val query = if (::searchInput.isInitialized) searchInput.text.toString().trim() else ""
        val allEntries = currentDir.listFiles()?.filter { isSafeChild(it) } ?: emptyList()
        val filtered = allEntries.filter { it.name.contains(query, ignoreCase = true) }
        val entries = when (sortMode) {
            1 -> filtered.sortedWith(compareBy<File>({ !it.isDirectory }, { -it.lastModified() }))
            2 -> filtered.sortedWith(compareBy<File>({ !it.isDirectory }, { -it.length() }, { it.name.lowercase() }))
            else -> filtered.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
        }
        if (entries.isEmpty()) {
            listing.addView(TextView(this).apply {
                text = if (query.isBlank()) "یہ فولڈر خالی ہے۔ New File یا New Folder دبائیں۔" else "کوئی matching فائل یا فولڈر نہیں ملا۔"
                setTextColor(Color.LTGRAY)
                textSize = 13f
                setPadding(dp(12), dp(18), dp(12), dp(18))
            })
        }
        entries.forEach { file ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(4), dp(6), dp(4))
                background = rounded(panel, 13)
            }
            val name = TextView(this).apply {
                text = (if (file.isDirectory) "📁  " else "📄  ") + file.name
                textSize = 14f
                setTextColor(Color.WHITE)
                setPadding(dp(4), dp(10), dp(4), dp(10))
                setOnClickListener { openEntry(file) }
                setOnLongClickListener { confirmDelete(file); true }
            }
            val check = CheckBox(this).apply {
                buttonTintList = android.content.res.ColorStateList.valueOf(Color.rgb(174, 151, 255))
                isChecked = selectedItems.contains(file)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selectedItems.add(file) else selectedItems.remove(file)
                    updateSelectionAction()
                }
            }
            row.addView(check)
            row.addView(name, LinearLayout.LayoutParams(0, -2, 1f))
            val more = Button(this).apply {
                text = "•••"
                textSize = 12f
                isAllCaps = false
                setTextColor(Color.WHITE)
                background = rounded(Color.rgb(55, 62, 91), 9)
                setOnClickListener { showItemActions(file) }
            }
            row.addView(more)
            listing.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        }
    }

    private fun updateSelectionAction() {
        if (::selectionAction.isInitialized) {
            selectionAction.text = "Manage selected (" + selectedItems.size + ")"
            selectionAction.isEnabled = selectedItems.isNotEmpty()
            selectionAction.alpha = if (selectedItems.isEmpty()) 0.55f else 1f
        }
    }

    private fun showItemActions(file: File) {
        val options = if (file.isFile) arrayOf("Edit file", "Rename", "Copy to folder", "Move to folder", "Delete") else arrayOf("Rename", "Copy to folder", "Move to folder", "Delete")
        AlertDialog.Builder(this).setTitle(file.name).setItems(options) { _, which ->
            if (file.isFile) {
                when (which) {
                    0 -> {
                        val relative = file.relativeTo(rootDir).path
                        startActivity(Intent(this@ProjectFilesActivity, CodeEditorActivity::class.java)
                            .putExtra("project_relative_path", relative))
                    }
                    1 -> renameItem(file)
                    2 -> chooseDestination(file, false)
                    3 -> chooseDestination(file, true)
                    4 -> confirmDelete(file)
                }
            } else {
                when (which) {
                    0 -> renameItem(file)
                    1 -> chooseDestination(file, false)
                    2 -> chooseDestination(file, true)
                    3 -> confirmDelete(file)
                }
            }
        }.show()
    }

    private fun showSelectionActions() {
        val options = arrayOf("Copy selected to folder", "Move selected to folder", "Delete selected")
        AlertDialog.Builder(this).setTitle("${selectedItems.size} selected")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> chooseBulkDestination(false)
                    1 -> chooseBulkDestination(true)
                    2 -> confirmBulkDelete()
                }
            }.show()
    }

    private fun renameItem(file: File) {
        val input = EditText(this).apply { setText(file.name); setTextColor(Color.WHITE); setPadding(dp(12), dp(8), dp(12), dp(8)) }
        AlertDialog.Builder(this).setTitle("Rename item").setView(input)
            .setNegativeButton("Cancel", null).setPositiveButton("Rename") { _, _ ->
                val name = input.text.toString().trim()
                if (!validName(name)) { toast("Invalid name."); return@setPositiveButton }
                val target = File(currentDir, name)
                if (target.exists()) { toast("Destination already exists."); return@setPositiveButton }
                if (isSafeChild(file) && isSafeChild(target) && file.renameTo(target)) {
                    selectedItems.remove(file); refresh(); toast("Renamed")
                } else toast("Rename failed.")
            }.show()
    }

    private fun chooseDestination(file: File, move: Boolean) {
        val folders = destinationFolders()
        val labels = folders.map { it.relativeTo(rootDir).path.ifBlank { "Projects (root)" } }.toTypedArray()
        AlertDialog.Builder(this).setTitle(if (move) "Move to folder" else "Copy to folder")
            .setItems(labels) { _, index ->
                val destination = folders[index]
                runTransfer(if (move) "Moving ${file.name}..." else "Copying ${file.name}...") {
                    if (transferItem(file, destination, move, false)) "Completed." else "Could not process ${file.name}."
                }
            }.show()
    }

    private fun chooseBulkDestination(move: Boolean) {
        val folders = destinationFolders()
        val labels = folders.map { it.relativeTo(rootDir).path.ifBlank { "Projects (root)" } }.toTypedArray()
        AlertDialog.Builder(this).setTitle(if (move) "Move selected to folder" else "Copy selected to folder")
            .setItems(labels) { _, index ->
                val destination = folders[index]
                val items = selectedItems.toList()
                runTransfer(if (move) "Moving selected items..." else "Copying selected items...", clearSelection = true) {
                    var completed = 0
                    items.forEachIndexed { position, item ->
                        if (transferItem(item, destination, move, false)) completed++
                        runOnUiThread {
                            if (!isFinishing && !isDestroyed) {
                                transferDialog?.setMessage("Processing ${position + 1} / ${items.size}...")
                            }
                        }
                    }
                    "$completed / ${items.size} items processed."
                }
            }.show()
    }

    private fun runTransfer(message: String, clearSelection: Boolean = false, operation: () -> String) {
        if (fileWorker.isShutdown) return
        transferDialog?.dismiss()
        transferDialog = ProgressDialog(this).apply {
            setProgressStyle(ProgressDialog.STYLE_SPINNER)
            setMessage(message)
            setCancelable(false)
            show()
        }
        try {
            fileWorker.execute {
                val result = try { operation() } catch (error: Exception) {
                    "Operation failed: ${error.message ?: "Unknown error"}"
                }
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        transferDialog?.dismiss()
                        transferDialog = null
                        if (clearSelection) selectedItems.clear()
                        refresh()
                        toast(result)
                    }
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            transferDialog?.dismiss()
            transferDialog = null
            if (!isFinishing && !isDestroyed) toast("Transfer could not be started. Reopen File Manager and try again.")
        }
    }

    private fun transferItem(source: File, folder: File, move: Boolean, notify: Boolean = true): Boolean {
        if (!isSafeChild(source) || !isWithinRoot(folder) || !folder.isDirectory) return false
        val target = File(folder, source.name).canonicalFile
        if (!isSafeChild(target) || target.exists() || target == source.canonicalFile) {
            if (notify) toast("Destination exists or is not allowed.")
            return false
        }
        if (source.isDirectory && isWithin(source, target)) return false
        return try {
            if (move) source.renameTo(target) else { copyTreeBounded(source, target); true }
        } catch (_: Exception) { target.deleteRecursively(); false }
    }

    private fun copyTreeBounded(source: File, target: File) {
        var count = 0
        var bytes = 0L
        fun copy(from: File, to: File, depth: Int) {
            check(!Thread.currentThread().isInterrupted) { "Transfer cancelled." }
            require(depth <= 12) { "Folder nesting limit exceeded." }
            require(isSafeChild(from)) { "Source contains an unsafe linked path." }
            require(isSafeChild(to)) { "Destination path is outside project storage." }
            if (from.isDirectory) {
                check(to.mkdir()) { "Cannot create folder." }
                (from.listFiles() ?: error("Cannot read folder.")).forEach { child ->
                    check(!Thread.currentThread().isInterrupted) { "Transfer cancelled." }
                    copy(child, File(to, child.name), depth + 1)
                }
            } else {
                count++; bytes += from.length()
                require(count <= 1000 && bytes <= 20L * 1024 * 1024) { "Copy limit: 1000 files / 20 MB." }
                from.inputStream().use { input ->
                    to.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            check(!Thread.currentThread().isInterrupted) { "Transfer cancelled." }
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                        }
                    }
                }
            }
        }
        copy(source, target, 0)
    }

    private fun confirmBulkDelete() {
        val items = selectedItems.toList()
        AlertDialog.Builder(this).setTitle("Delete ${items.size} items?")
            .setMessage("منتخب فائلیں اور فولڈرز مستقل حذف ہوں گے۔")
            .setNegativeButton("Cancel", null).setPositiveButton("Delete") { _, _ ->
                var deleted = 0
                items.forEach { if (isSafeChild(it) && it.parentFile?.canonicalFile == currentDir.canonicalFile && it.deleteRecursively()) deleted++ }
                selectedItems.clear(); refresh(); toast("$deleted / ${items.size} items deleted.")
            }.show()
    }

    private fun destinationFolders(): List<File> {
        val folders = linkedMapOf<String, File>()
        var parent: File? = currentDir
        while (parent != null && isWithinRoot(parent)) {
            folders[parent.canonicalPath] = parent
            if (parent.canonicalFile == rootDir.canonicalFile) break
            parent = parent.parentFile
        }
        (currentDir.listFiles()?.filter { it.isDirectory } ?: emptyList()).forEach {
            if (isWithinRoot(it)) folders[it.canonicalPath] = it
        }
        return folders.values.toList()
    }

    private fun isWithin(parent: File, child: File): Boolean {
        val rootPath = parent.canonicalPath
        val childPath = child.canonicalPath
        return childPath == rootPath || childPath.startsWith(rootPath + File.separator)
    }

    private fun isWithinRoot(file: File): Boolean = isWithin(rootDir, file)

    private fun isSafeChild(file: File): Boolean =
        file.canonicalFile != rootDir.canonicalFile && isWithinRoot(file)

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private fun openEntry(file: File) {
        if (!isSafeChild(file)) { toast("Unsafe project path."); return }
        if (file.isDirectory) {
            currentDir = file
            refresh()
            return
        }
        if (file.length() > 1024 * 1024) {
            Toast.makeText(this, "صرف 1 MB تک کی text فائل editor میں کھل سکتی ہے۔", Toast.LENGTH_LONG).show()
            return
        }
        val text = try { file.readText(StandardCharsets.UTF_8) } catch (_: Exception) {
            Toast.makeText(this, "فائل نہیں کھل سکی۔", Toast.LENGTH_SHORT).show()
            return
        }
        val input = EditText(this).apply {
            setText(text)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            textSize = 13f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.TOP or Gravity.START
            minLines = 12
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(panel)
        }
        val wrap = LinearLayout(this).apply {
            setPadding(dp(16), dp(6), dp(16), 0)
            addView(input, LinearLayout.LayoutParams(-1, dp(360)))
        }
        AlertDialog.Builder(this).setTitle(file.name).setView(wrap)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                try {
                    input.text.toString().let { file.writeText(it, StandardCharsets.UTF_8) }
                    Toast.makeText(this, "فائل محفوظ ہوگئی۔", Toast.LENGTH_SHORT).show()
                    refresh()
                } catch (e: Exception) {
                    Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }.show()
    }

    private fun createItem(folder: Boolean) {
        val input = EditText(this).apply {
            hint = if (folder) "Folder name" else "File name e.g. main.py"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(panel)
        }
        val wrap = LinearLayout(this).apply {
            setPadding(dp(20), dp(6), dp(20), 0)
            addView(input, LinearLayout.LayoutParams(-1, -2))
        }
        AlertDialog.Builder(this).setTitle(if (folder) "Create Folder" else "Create File")
            .setView(wrap).setNegativeButton("Cancel", null)
            .setPositiveButton("Create") { _, _ ->
                val name = input.text.toString().trim()
                if (!validName(name)) {
                    Toast.makeText(this, "نام درست درج کریں۔ / Enter a valid name.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val target = File(currentDir, name)
                try {
                    val made = if (folder) target.mkdirs() else target.createNewFile()
                    if (!made) Toast.makeText(this, "یہ نام پہلے سے موجود ہے۔", Toast.LENGTH_SHORT).show()
                    refresh()
                } catch (e: Exception) {
                    Toast.makeText(this, "Create failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }.show()
    }

    private fun validName(name: String): Boolean =
        name.isNotBlank() && name != "." && name != ".." &&
            !name.contains("/") && !name.contains("\\") && name.length <= 100

    private fun confirmDelete(file: File) {
        AlertDialog.Builder(this).setTitle("Delete ${file.name}?")
            .setMessage("یہ فائل یا فولڈر مستقل طور پر حذف ہوگا۔")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ ->
                if (file.parentFile?.canonicalFile == currentDir.canonicalFile && file.canonicalPath.startsWith(rootDir.canonicalPath + File.separator)) {
                    if (file.deleteRecursively()) {
                        Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show()
                        refresh()
                    } else Toast.makeText(this, "Delete نہیں ہو سکا۔", Toast.LENGTH_SHORT).show()
                }
            }.show()
    }

    private fun rounded(color: Int, radius: Int) = android.graphics.drawable.GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        transferDialog?.dismiss()
        transferDialog = null
        fileWorker.shutdownNow()
        super.onDestroy()
    }
}
