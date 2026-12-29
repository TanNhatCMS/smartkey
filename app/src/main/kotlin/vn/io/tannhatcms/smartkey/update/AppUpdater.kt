package vn.io.tannhatcms.smartkey.update

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.json.JSONObject
import vn.io.tannhatcms.smartkey.BuildConfig
import vn.io.tannhatcms.smartkey.R
import vn.io.tannhatcms.smartkey.log.AppLog
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * OTA update via GitHub Releases: compares the latest release tag with the
 * installed version, downloads the release APK and hands it to the installer.
 *
 * Release tag = versionName (e.g. "3.1.1"), asset = *.apk attached by the
 * apk.yml workflow.
 */
object AppUpdater {

    private const val REPO = "TanNhatCMS/smartkey"
    private const val API_URL = "https://api.github.com/repos/$REPO/releases/latest"
    private const val APK_MIME = "application/vnd.android.package-archive"
    private const val AUTHORITY_SUFFIX = ".fileprovider"

    private data class Release(val version: String, val notes: String, val apkUrl: String)

    private val io = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ota-io").apply { isDaemon = true }
    }
    private val ui = Handler(Looper.getMainLooper())

    /** Check GitHub for a newer release and prompt the user if there is one. */
    fun checkAndPrompt(activity: Activity) {
        AppLog.i("OTA", "checking latest release (installed ${BuildConfig.VERSION_NAME})")
        io.execute {
            try {
                val release = fetchLatest()
                ui.post {
                    if (activity.isFinishing) return@post
                    if (release == null) {
                        Toast.makeText(activity, R.string.update_check_failed, Toast.LENGTH_SHORT).show()
                        return@post
                    }
                    if (!isNewer(release.version, BuildConfig.VERSION_NAME)) {
                        Toast.makeText(
                            activity,
                            activity.getString(R.string.update_latest, BuildConfig.VERSION_NAME),
                            Toast.LENGTH_SHORT
                        ).show()
                        return@post
                    }
                    AppLog.i("OTA", "update available: ${release.version}")
                    promptUpdate(activity, release)
                }
            } catch (t: Throwable) {
                AppLog.e("OTA", "check failed", t)
                ui.post {
                    Toast.makeText(activity, R.string.update_check_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun fetchLatest(): Release? {
        val conn = (URL(API_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "SmartKey-Android")
        }
        try {
            if (conn.responseCode != 200) {
                AppLog.w("OTA", "GitHub API HTTP ${conn.responseCode}")
                return null
            }
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            if (json.optBoolean("draft") || json.optBoolean("prerelease")) return null
            val tag = json.optString("tag_name", "")
            val notes = json.optString("body", "")
            val assets = json.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val name = a.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    return Release(tag, notes, a.optString("browser_download_url", ""))
                }
            }
            return null
        } finally {
            conn.disconnect()
        }
    }

    /** Numeric version compare; ignores a leading "v" and non-numeric suffixes. */
    internal fun isNewer(remote: String, local: String): Boolean {
        val a = Regex("\\d+").findAll(remote).map { it.value.toInt() }.toList()
        val b = Regex("\\d+").findAll(local).map { it.value.toInt() }.toList()
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun promptUpdate(activity: Activity, release: Release) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(activity.getString(R.string.update_available_title, release.version))
            .setMessage(release.notes.ifBlank { activity.getString(R.string.update_no_notes) })
            .setPositiveButton(R.string.update_now) { _, _ -> downloadAndInstall(activity, release) }
            .setNegativeButton(R.string.button_cancle, null)
            .show()
    }

    private fun downloadAndInstall(activity: Activity, release: Release) {
        val progress = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.update_downloading)
            .setMessage("0%")
            .setCancelable(false)
            .show()
        AppLog.i("OTA", "downloading ${release.apkUrl}")
        io.execute {
            try {
                val dir = File(activity.filesDir, "update").apply { mkdirs() }
                val apk = File(dir, "app-update.apk")
                if (apk.exists()) apk.delete()

                val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "SmartKey-Android")
                }
                try {
                    if (conn.responseCode != 200) {
                        throw IllegalStateException("HTTP ${conn.responseCode}")
                    }
                    val total = conn.contentLengthLong
                    var done = 0L
                    var lastPct = -1
                    conn.inputStream.use { input ->
                        apk.outputStream().use { out ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                if (total > 0) {
                                    val pct = ((done * 100) / total).toInt()
                                    if (pct != lastPct) {
                                        lastPct = pct
                                        ui.post { if (!activity.isFinishing) progress.setMessage("$pct%") }
                                    }
                                }
                            }
                        }
                    }
                    AppLog.i("OTA", "downloaded ${apk.length()} bytes")
                    ui.post {
                        progress.dismiss()
                        if (!activity.isFinishing) install(activity, apk)
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (t: Throwable) {
                AppLog.e("OTA", "download failed", t)
                ui.post {
                    progress.dismiss()
                    if (!activity.isFinishing) {
                        Toast.makeText(activity, R.string.update_download_failed, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    private fun install(activity: Activity, apk: File) {
        if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(activity, R.string.update_install_permission, Toast.LENGTH_LONG).show()
            try {
                activity.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${activity.packageName}")
                    )
                )
            } catch (t: Throwable) {
                AppLog.e("OTA", "cannot open install-permission settings", t)
            }
            return
        }
        try {
            val uri = FileProvider.getUriForFile(activity, activity.packageName + AUTHORITY_SUFFIX, apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, APK_MIME)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(intent)
        } catch (t: Throwable) {
            AppLog.e("OTA", "install intent failed", t)
            Toast.makeText(activity, R.string.update_install_failed, Toast.LENGTH_LONG).show()
        }
    }
}
