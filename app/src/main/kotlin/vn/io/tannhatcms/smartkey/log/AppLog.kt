package vn.io.tannhatcms.smartkey.log

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Application-wide diagnostic log: an in-memory ring buffer for the on-device
 * viewer plus a rotating file so entries survive a process restart.
 *
 * File I/O runs on a single background thread; the crash path writes
 * synchronously because the process is about to die.
 */
object AppLog {

    enum class Level { D, I, W, E }

    data class Entry(val time: Long, val level: Level, val tag: String, val msg: String)

    private const val MAX_MEMORY = 800
    private const val MAX_FILE_BYTES = 512 * 1024L
    private const val FILE_NAME = "applog.txt"
    private const val BACKUP_NAME = "applog.1.txt"

    private val entries = ArrayDeque<Entry>()
    private val writer = Executors.newSingleThreadExecutor { r ->
        Thread(r, "applog-writer").apply { isDaemon = true }
    }
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    @Volatile
    private var dir: File? = null

    /** Call once from Application.onCreate; also installs the crash hook. */
    fun init(context: Context) {
        if (dir == null) {
            dir = context.applicationContext.filesDir
        }
        installCrashHandler()
    }

    fun d(tag: String, msg: String) = log(Level.D, tag, msg)
    fun i(tag: String, msg: String) = log(Level.I, tag, msg)
    fun w(tag: String, msg: String) = log(Level.W, tag, msg)
    fun e(tag: String, msg: String) = log(Level.E, tag, msg)

    fun e(tag: String, msg: String, tr: Throwable) {
        log(Level.E, tag, "$msg: ${Log.getStackTraceString(tr)}")
    }

    private fun log(level: Level, tag: String, msg: String) {
        val now = System.currentTimeMillis()
        val entry = Entry(now, level, tag, msg)
        synchronized(entries) {
            entries.addLast(entry)
            while (entries.size > MAX_MEMORY) entries.removeFirst()
        }
        // Keep logcat parity with the existing Log.e calls in the app.
        when (level) {
            Level.D -> Log.d(tag, msg)
            Level.I -> Log.i(tag, msg)
            Level.W -> Log.w(tag, msg)
            Level.E -> Log.e(tag, msg)
        }
        val line = formatLine(entry)
        val target = dir ?: return
        writer.execute { appendToFile(target, line) }
    }

    private fun formatLine(e: Entry) =
        "${fmt.format(Date(e.time))} ${e.level}/${e.tag}: ${e.msg}"

    private fun appendToFile(target: File, line: String) {
        try {
            val file = File(target, FILE_NAME)
            if (file.length() > MAX_FILE_BYTES) {
                val backup = File(target, BACKUP_NAME)
                if (backup.exists()) backup.delete()
                file.renameTo(backup)
            }
            file.appendText(line + "\n")
        } catch (t: Throwable) {
            Log.e("AppLog", "write failed", t)
        }
    }

    fun snapshot(): List<Entry> = synchronized(entries) { entries.toList() }

    fun clear() {
        synchronized(entries) { entries.clear() }
        val target = dir ?: return
        writer.execute {
            try {
                File(target, FILE_NAME).delete()
                File(target, BACKUP_NAME).delete()
            } catch (t: Throwable) {
                Log.e("AppLog", "clear failed", t)
            }
        }
    }

    /** Plain-text dump for sharing/exporting. */
    fun exportText(): String =
        snapshot().joinToString("\n") { formatLine(it) }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val entry = Entry(
                    System.currentTimeMillis(), Level.E, "CRASH",
                    "thread=${thread.name}: ${Log.getStackTraceString(throwable)}"
                )
                synchronized(entries) { entries.addLast(entry) }
                val target = dir
                if (target != null) {
                    // Synchronous: the process dies right after this returns.
                    appendToFile(target, formatLine(entry))
                }
            } catch (ignored: Throwable) {
            }
            previous?.uncaughtException(thread, throwable)
        }
    }
}
