package vn.io.tannhatcms.smartkey.log

import android.content.Context
import android.util.Log
import java.io.File
import java.util.Date
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.concurrent.Executors

/**
 * Redacted diagnostic ring buffer, backed by bounded rotating files.
 * Restores previous-process entries before accepting new events.
 */
object AppLog {
    enum class Level { D, I, W, E }
    data class Entry(val time: Long, val level: Level, val tag: String, val msg: String)

    private const val MAX_MEMORY = 800
    private val entries = ArrayDeque<Entry>()
    private val writer = Executors.newSingleThreadExecutor { r ->
        Thread(r, "applog-writer").apply { isDaemon = true }
    }
    @Volatile
    private var disk: LogDiskStore? = null

    /** Call once from Application.onCreate; also installs the crash hook. */
    @Synchronized
    fun init(context: Context) {
        if (disk != null) return
        val app = context.applicationContext
        discardLegacyLogs(app)
        val target = LogDiskStore(File(app.noBackupFilesDir, "diagnostics"))
        synchronized(entries) {
            val previous = try {
                target.read(MAX_MEMORY)
            } catch (_: Exception) {
                emptyList()
            }
            val pending = entries.toList()
            entries.clear()
            for (entry in previous + pending) appendMemory(entry)
            disk = target
        }
        installCrashHandler()
    }

    private fun discardLegacyLogs(context: Context) {
        // The previous format may contain credentials. Never import/export it.
        val marker = File(context.noBackupFilesDir, "redacted-log-v1")
        if (marker.exists()) return
        try {
            val files = listOf(File(context.filesDir, "applog.txt"), File(context.filesDir, "applog.1.txt"))
            val exports = File(context.cacheDir, "logs").listFiles()
                ?.filter { it.isFile && (it.name.startsWith("smartkey-app-log-") || it.name.startsWith("smartkey-ble-log-")) }
                .orEmpty()
            val cleaned = (files + exports).map { !it.exists() || it.delete() }.all { it }
            if (cleaned) marker.createNewFile()
        } catch (_: Exception) {
            // Do not import the legacy format even if it could not be removed.
        }
    }

    fun d(tag: String, msg: String) = log(Level.D, tag, msg)
    fun i(tag: String, msg: String) = log(Level.I, tag, msg)
    fun w(tag: String, msg: String) = log(Level.W, tag, msg)
    fun e(tag: String, msg: String) = log(Level.E, tag, msg)
    fun e(tag: String, msg: String, tr: Throwable) =
        log(Level.E, tag, "$msg: ${LogPrivacy.safeStack(tr)}")

    private fun appendMemory(entry: Entry) {
        entries.addLast(entry)
        while (entries.size > MAX_MEMORY) entries.removeFirst()
    }

    private fun log(level: Level, tag: String, msg: String) {
        val entry = Entry(System.currentTimeMillis(), level, LogPrivacy.redact(tag, ""), LogPrivacy.redact(msg, tag))
        synchronized(entries) {
            appendMemory(entry)
            val target = disk
            if (target != null) writer.execute {
                try { target.append(entry) } catch (_: Exception) { Log.e("AppLog", "write failed") }
            }
            Unit
        }
        // Logcat, in-app display and exports receive the same sanitized message.
        when (level) {
            Level.D -> Log.d(entry.tag, entry.msg)
            Level.I -> Log.i(entry.tag, entry.msg)
            Level.W -> Log.w(entry.tag, entry.msg)
            Level.E -> Log.e(entry.tag, entry.msg)
        }
    }

    private fun formatLine(e: Entry) =
        "${SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(e.time))} ${e.level}/${e.tag}: ${e.msg}"

    fun snapshot(): List<Entry> = synchronized(entries) { entries.toList() }

    fun clear() {
        synchronized(entries) {
            entries.clear()
            val target = disk
            if (target != null) writer.execute {
                try { target.clear() } catch (_: Exception) { Log.e("AppLog", "clear failed") }
            }
            Unit
        }
    }

    /** All visible retained entries, including restored entries from the previous process. */
    fun exportText(): String = snapshot().joinToString("\n") { formatLine(it) }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val entry = Entry(
                    System.currentTimeMillis(), Level.E, "CRASH",
                    LogPrivacy.redact(LogPrivacy.safeStack(throwable), "CRASH")
                )
                synchronized(entries) { appendMemory(entry) }
                // Synchronous because the process will exit.
                disk?.append(entry)
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, throwable)
        }
    }
}
