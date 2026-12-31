package org.candyos.experience

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.Menu
import android.view.MenuItem
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * On-phone logs, for testers without a computer or adb: reads the system log
 * (logcat, READ_LOGS as a privileged platform app), shows it and saves it to
 * Downloads as a text file that can be shared from the action bar.
 *
 * Android 13+ asks once on screen before an app may read the whole device log;
 * that dialog is expected.
 */
class LogsActivity : Activity() {

    private lateinit var text: TextView
    private var filter: Filter = Filter.LOCK
    private var lastLog = ""

    private enum class Filter(val label: String, val pattern: Regex?) {
        LOCK("Screen lock", Regex("locksettings|gatekeeper|keymint|keystore|weaver|" +
                "syntheticpass|spblob|authsecret|credential", RegexOption.IGNORE_CASE)),
        CRASH("Crashes", Regex("FATAL EXCEPTION|AndroidRuntime|has died|ANR in|" +
                "\\bF DEBUG\\b|crash", RegexOption.IGNORE_CASE)),
        ALL("Everything", null),
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.setDisplayHomeAsUpEnabled(true)
        text = TextView(this).apply {
            setTextIsSelectable(true)
            textSize = 11f
            typeface = android.graphics.Typeface.MONOSPACE
            val pad = (8 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        setContentView(ScrollView(this).apply { addView(text) })
        BelowActionBar.apply(this)
        load()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        Filter.values().forEachIndexed { i, f -> menu.add(0, i, i, f.label) }
        menu.add(0, MENU_SAVE, 10, "Save to Downloads")
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        menu.add(0, MENU_SHARE, 11, "Share")
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> finish()
            MENU_SAVE -> save(share = false)
            MENU_SHARE -> save(share = true)
            in Filter.values().indices -> {
                filter = Filter.values()[item.itemId]
                load()
            }
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    private fun load() {
        title = "Logs: " + filter.label
        text.text = "Reading the log…"
        Thread {
            val log = readLog()
            runOnUiThread {
                lastLog = log
                text.text = log.ifBlank { "Nothing matched. Try \"Everything\"." }
            }
        }.start()
    }

    private fun readLog(): String = try {
        val process = ProcessBuilder("logcat", "-d", "-b", "all", "-v", "threadtime")
            .redirectErrorStream(true).start()
        val lines = process.inputStream.bufferedReader().readLines()
        process.waitFor()
        val pattern = filter.pattern
        val kept = if (pattern == null) lines else lines.filter { pattern.containsMatchIn(it) }
        kept.takeLast(MAX_LINES).joinToString("\n")
    } catch (e: Exception) {
        "Could not read the log: $e"
    }

    private fun save(share: Boolean) {
        if (lastLog.isBlank()) return
        val name = "candyos-log-" + filter.name.lowercase() + "-" +
            SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".txt"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        if (uri == null) {
            Toast.makeText(this, "Could not save the log", Toast.LENGTH_SHORT).show()
            return
        }
        contentResolver.openOutputStream(uri)?.use { it.write(lastLog.toByteArray()) }
        if (share) {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share log"))
        } else {
            Toast.makeText(this, "Saved to Downloads/$name", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        private const val MENU_SAVE = 100
        private const val MENU_SHARE = 101
        private const val MAX_LINES = 4000
    }
}
