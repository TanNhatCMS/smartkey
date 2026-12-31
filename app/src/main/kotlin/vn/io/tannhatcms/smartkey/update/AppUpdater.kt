package vn.io.tannhatcms.smartkey.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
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
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors

/** OTA update via GitHub Releases; every artifact is verified before installer handoff. */
object AppUpdater {

    private const val REPO = "TanNhatCMS/smartkey"
    private const val API_URL = "https://api.github.com/repos/$REPO/releases/latest"
    private const val APK_MIME = "application/vnd.android.package-archive"
    private const val AUTHORITY_SUFFIX = ".fileprovider"
    private const val PENDING_PREFS = "ota_pending"
    private const val PENDING_KEY = "pending_update"

    private data class Release(
        val version: String,
        val notes: String,
        val apkUrl: String,
        val size: Long,
        val digest: String
    )

    internal data class PendingUpdate(
        val version: String,
        val fileName: String,
        val size: Long,
        val digest: String
    ) {
        fun file(dir: File): File? {
            if (AppUpdater.normalizedVersion(version) != version || size <= 0 || !AppUpdater.isDigest(digest)) return null
            val prefix = "smartkey-$version-"
            if (!fileName.startsWith(prefix) || !fileName.endsWith(".apk")) return null
            val id = fileName.removePrefix(prefix).removeSuffix(".apk")
            if (runCatching { UUID.fromString(id).toString() }.getOrNull() != id) return null
            return File(dir, fileName)
        }

        fun encode(): String = JSONObject()
            .put("version", version)
            .put("fileName", fileName)
            .put("size", size)
            .put("digest", digest)
            .toString()

        companion object {
            fun decode(value: String): PendingUpdate? = runCatching {
                val json = JSONObject(value)
                PendingUpdate(
                    json.getString("version"),
                    json.getString("fileName"),
                    json.getLong("size"),
                    json.getString("digest")
                )
            }.getOrNull()
        }
    }

    internal data class ApkIdentity(
        val packageName: String,
        val versionName: String?,
        val versionCode: Long,
        val signers: Set<String>
    )

    private val io = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ota-io").apply { isDaemon = true }
    }
    private val ui = Handler(Looper.getMainLooper())

    /** Check GitHub for a newer release and prompt the user if there is one. */
    fun checkAndPrompt(activity: Activity, requestPermission: (Intent) -> Unit) {
        AppLog.i("OTA", "checking latest release (installed ${BuildConfig.VERSION_NAME})")
        io.execute {
            try {
                val release = fetchLatest()
                ui.post {
                    if (!activity.isUsable()) return@post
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
                    promptUpdate(activity, release, requestPermission)
                }
            } catch (e: Exception) {
                AppLog.e("OTA", "check failed", e)
                ui.post {
                    if (activity.isUsable()) {
                        Toast.makeText(activity, R.string.update_check_failed, Toast.LENGTH_SHORT).show()
                    }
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
            val version = normalizedVersion(tag) ?: return null
            val notes = json.optString("body", "")
            val assets = json.optJSONArray("assets") ?: return null
            val expectedName = "smartkey-$version-release.apk"
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.optString("name") != expectedName) continue
                val url = asset.optString("browser_download_url")
                val size = asset.optLong("size", -1)
                val digest = asset.optString("digest").lowercase(Locale.ROOT)
                // Only the published release artifact, not an arbitrary APK/URL.
                if (url != "https://github.com/$REPO/releases/download/$tag/$expectedName" ||
                    size <= 0 || !isDigest(digest)
                ) return null
                return Release(version, notes, url, size, digest)
            }
            return null
        } finally {
            conn.disconnect()
        }
    }

    private fun normalizedVersion(value: String): String? {
        val version = if (value.startsWith("v", ignoreCase = true)) value.drop(1) else value
        if (version.length > 64) return null
        if (!version.matches(Regex("[0-9]+(\\.[0-9]+){1,3}"))) return null
        if (version.split('.').any { it.toLongOrNull() == null }) return null
        return version
    }

    /** Stable release tag comparison, with no numeric-suffix or integer-overflow ambiguity. */
    internal fun isNewer(remote: String, local: String): Boolean {
        val a = normalizedVersion(remote)?.split('.')?.map { it.toLong() } ?: return false
        val b = normalizedVersion(local)?.split('.')?.map { it.toLong() } ?: return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0L }
            val y = b.getOrElse(i) { 0L }
            if (x != y) return x > y
        }
        return false
    }

    private fun isDigest(value: String): Boolean = value.matches(Regex("sha256:[0-9a-f]{64}"))

    private fun promptUpdate(activity: Activity, release: Release, requestPermission: (Intent) -> Unit) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(activity.getString(R.string.update_available_title, release.version))
            .setMessage(release.notes.ifBlank { activity.getString(R.string.update_no_notes) })
            .setPositiveButton(R.string.update_now) { _, _ ->
                downloadAndInstall(activity, release, requestPermission)
            }
            .setNegativeButton(R.string.button_cancle, null)
            .show()
    }

    private fun downloadAndInstall(
        activity: Activity,
        release: Release,
        requestPermission: (Intent) -> Unit
    ) {
        val progress = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.update_downloading)
            .setMessage("0%")
            .setCancelable(false)
            .show()
        AppLog.i("OTA", "downloading release ${release.version}")
        io.execute {
            val dir = File(activity.filesDir, "update")
            val pending = PendingUpdate(
                release.version, "smartkey-${release.version}-${UUID.randomUUID()}.apk",
                release.size, release.digest
            )
            val apk = pending.file(dir)
            val part = apk?.let { File(dir, it.name + ".part") }
            try {
                check(dir.isDirectory || dir.mkdirs()) { "Cannot create update directory" }
                pruneOldUpdates(activity, dir)
                check(apk != null && part != null) { "Invalid update metadata" }
                val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "SmartKey-Android")
                }
                try {
                    if (conn.responseCode != 200 || conn.url.protocol != "https") {
                        throw IllegalStateException("Invalid download response")
                    }
                    val total = release.size
                    var done = 0L
                    var lastPct = -1
                    conn.inputStream.use { input ->
                        part.outputStream().use { out ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                if (n.toLong() > total - done) {
                                    throw IllegalStateException("Download exceeds expected size")
                                }
                                out.write(buf, 0, n)
                                done += n
                                val pct = (done.toDouble() / total * 100).toInt()
                                if (pct != lastPct) {
                                    lastPct = pct
                                    ui.post {
                                        if (activity.isUsable()) progress.setMessage("$pct%")
                                    }
                                }
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }

                // A partial file is never exposed to the installer.
                check(verifyFile(part, pending.size, pending.digest)) { "APK integrity check failed" }
                check(part.renameTo(apk)) { "Cannot stage verified APK" }
                check(validateArchive(activity, apk, pending)) { "APK identity check failed" }
                AppLog.i("OTA", "verified release ${pending.version} (${apk.length()} bytes)")
                ui.post {
                    if (!activity.isUsable()) {
                        apk.delete()
                        return@post
                    }
                    progress.dismiss()
                    installOrRequestPermission(activity, pending, apk, requestPermission)
                }
            } catch (e: Exception) {
                part?.delete()
                apk?.delete()
                AppLog.e("OTA", "download or validation failed", e)
                ui.post {
                    if (activity.isUsable()) {
                        progress.dismiss()
                        Toast.makeText(activity, R.string.update_download_failed, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    private fun pruneOldUpdates(context: Context, dir: File) {
        val pendingName = context.getSharedPreferences(PENDING_PREFS, Context.MODE_PRIVATE)
            .getString(PENDING_KEY, null)?.let { PendingUpdate.decode(it) }?.fileName
        val cutoff = System.currentTimeMillis() - 7 * 24 * 60 * 60 * 1000L
        dir.listFiles()?.forEach { file ->
            // Do not touch a pending artifact or anything outside the OTA directory.
            // Retain recently handed-off files so the installer is not interrupted.
            if (file.isFile && file.name != pendingName && file.lastModified() < cutoff &&
                (file.name == "app-update.apk" ||
                    (file.name.startsWith("smartkey-") &&
                        (file.name.endsWith(".apk") || file.name.endsWith(".apk.part"))))
            ) file.delete()
        }
    }

    internal fun verifyFile(file: File, size: Long, digest: String): Boolean {
        if (!file.isFile || size <= 0 || file.length() != size || !isDigest(digest)) return false
        return runCatching {
            val sha = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    sha.update(buffer, 0, count)
                }
            }
            val actual = "sha256:" + sha.digest().joinToString("") {
                String.format(Locale.ROOT, "%02x", it.toInt() and 0xff)
            }
            actual == digest
        }.getOrDefault(false)
    }

    internal fun isValidUpdate(candidate: ApkIdentity, installed: ApkIdentity, version: String): Boolean =
        candidate.packageName == installed.packageName &&
            candidate.versionName == version &&
            candidate.versionCode > installed.versionCode &&
            isNewer(version, installed.versionName.orEmpty()) &&
            candidate.signers.isNotEmpty() &&
            candidate.signers == installed.signers

    @Suppress("DEPRECATION")
    private fun PackageInfo.identity(): ApkIdentity {
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            signingInfo?.apkContentsSigners
        } else {
            this.signatures
        }
        return ApkIdentity(
            packageName,
            versionName,
            if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong(),
            signatures?.map { it.toCharsString() }?.toSet().orEmpty()
        )
    }

    @Suppress("DEPRECATION")
    private fun validateArchive(context: Context, apk: File, pending: PendingUpdate): Boolean {
        val flags = if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        return runCatching {
            val pm = context.packageManager
            val actual = pm.getPackageArchiveInfo(apk.absolutePath, flags)?.identity() ?: return@runCatching false
            val installed = pm.getPackageInfo(context.packageName, flags).identity()
            installed.packageName == context.packageName && isValidUpdate(actual, installed, pending.version)
        }.getOrDefault(false)
    }

    private fun installOrRequestPermission(
        activity: Activity,
        pending: PendingUpdate,
        apk: File,
        requestPermission: (Intent) -> Unit
    ) {
        if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
            // Persist only the verified, version-specific artifact reference. The Activity Result
            // callback consumes this once, including when Android recreates the app process.
            val prefs = activity.getSharedPreferences(PENDING_PREFS, Context.MODE_PRIVATE)
            if (!storePending(prefs, pending)) {
                apk.delete()
                Toast.makeText(activity, R.string.update_install_failed, Toast.LENGTH_LONG).show()
                return
            }
            Toast.makeText(activity, R.string.update_install_permission, Toast.LENGTH_LONG).show()
            try {
                requestPermission(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${activity.packageName}")
                    )
                )
            } catch (e: Exception) {
                takePending(prefs)
                apk.delete()
                AppLog.e("OTA", "cannot open install-permission settings", e)
                Toast.makeText(activity, R.string.update_install_failed, Toast.LENGTH_LONG).show()
            }
            return
        }
        openInstaller(activity, apk)
    }

    internal fun storePending(prefs: SharedPreferences, pending: PendingUpdate): Boolean =
        prefs.edit().putString(PENDING_KEY, pending.encode()).commit()

    internal fun takePending(prefs: SharedPreferences): PendingUpdate? {
        val value = prefs.getString(PENDING_KEY, null) ?: return null
        // Consume before continuing, so another activity result cannot trigger installation again.
        if (!prefs.edit().remove(PENDING_KEY).commit()) return null
        return PendingUpdate.decode(value)
    }

    /** Called only by the settings Activity Result, not on ordinary app launch or resume. */
    fun onInstallPermissionResult(activity: Activity) {
        val pending = takePending(activity.getSharedPreferences(PENDING_PREFS, Context.MODE_PRIVATE))
            ?: return
        val apk = pending.file(File(activity.filesDir, "update")) ?: return
        // Settings does not provide a reliable RESULT_OK; inspect the actual permission instead.
        if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
            apk.delete()
            return
        }
        io.execute {
            val verified = verifyFile(apk, pending.size, pending.digest) &&
                validateArchive(activity, apk, pending)
            if (!verified) apk.delete()
            ui.post {
                if (!activity.isUsable()) return@post
                if (verified) {
                    openInstaller(activity, apk)
                } else {
                    AppLog.w("OTA", "pending update failed verification")
                    Toast.makeText(activity, R.string.update_install_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun openInstaller(activity: Activity, apk: File) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
                Toast.makeText(activity, R.string.update_install_permission, Toast.LENGTH_LONG).show()
                return
            }
            val uri = FileProvider.getUriForFile(activity, activity.packageName + AUTHORITY_SUFFIX, apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, APK_MIME)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(intent)
        } catch (e: Exception) {
            AppLog.e("OTA", "install intent failed", e)
            Toast.makeText(activity, R.string.update_install_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun Activity.isUsable(): Boolean = !isFinishing && !isDestroyed
}
