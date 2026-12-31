package vn.io.tannhatcms.smartkey.log

import org.json.JSONObject
import java.io.File
import java.io.IOException

/** JSON lines preserve exact time, level and multiline messages without parsing display text. */
internal class LogDiskStore(
    private val directory: File,
    private val maxBytes: Long = 512 * 1024L
) {
    private val active get() = File(directory, "applog-v1.jsonl")
    private val backup get() = File(directory, "applog-v1.1.jsonl")

    @Synchronized
    fun append(entry: AppLog.Entry) {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("log directory unavailable")
        val line = JSONObject()
            .put("time", entry.time)
            .put("level", entry.level.name)
            .put("tag", entry.tag)
            .put("message", entry.msg)
            .toString() + "\n"
        val size = line.toByteArray(Charsets.UTF_8).size
        if (active.exists() && active.length() + size > maxBytes) {
            if (backup.exists() && !backup.delete()) throw IOException("log rotation failed")
            if (!active.renameTo(backup)) throw IOException("log rotation failed")
        }
        active.appendText(line, Charsets.UTF_8)
    }

    @Synchronized
    fun read(limit: Int): List<AppLog.Entry> {
        if (limit <= 0) return emptyList()
        val items = ArrayDeque<AppLog.Entry>()
        for (file in listOf(backup, active)) {
            if (!file.isFile) continue
            file.useLines(Charsets.UTF_8) { lines ->
                lines.forEach { line ->
                    val entry = try {
                        val obj = JSONObject(line)
                        AppLog.Entry(
                            obj.getLong("time"),
                            AppLog.Level.valueOf(obj.getString("level")),
                            LogPrivacy.redact(obj.getString("tag"), ""),
                            LogPrivacy.redact(obj.getString("message"), obj.getString("tag"))
                        )
                    } catch (_: Exception) { null }
                    if (entry != null) {
                        items.addLast(entry)
                        while (items.size > limit) items.removeFirst()
                    }
                }
            }
        }
        return items.toList()
    }

    @Synchronized
    fun clear() {
        if (active.exists() && !active.delete()) throw IOException("log clear failed")
        if (backup.exists() && !backup.delete()) throw IOException("log clear failed")
    }
}
